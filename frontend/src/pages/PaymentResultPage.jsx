import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { paymentApi } from '../api/client';

export function PaymentResultPage() {
  const txnRef = new URLSearchParams(window.location.search).get('vnp_TxnRef')?.trim() || '';
  const [status, setStatus] = useState(txnRef ? 'checking' : 'missing');
  const [checking, setChecking] = useState(Boolean(txnRef));
  const [error, setError] = useState('');
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    if (!txnRef) return undefined;

    let cancelled = false;
    let timeoutId;
    let checks = 0;

    async function checkStatus() {
      try {
        const result = await paymentApi.getVnpayStatus(txnRef);
        if (cancelled) return;

        setStatus(result.status);
        setError('');
        if (result.status !== 'pending' || checks >= 9) {
          setChecking(false);
          return;
        }

        checks += 1;
        timeoutId = window.setTimeout(checkStatus, 1500);
      } catch (requestError) {
        if (cancelled) return;

        if (requestError.code === 'payment_attempt_not_found') {
          setStatus('not_found');
          setError('');
        } else {
          setStatus('unavailable');
          setError(requestError.message);
        }
        setChecking(false);
      }
    }

    checkStatus();

    return () => {
      cancelled = true;
      window.clearTimeout(timeoutId);
    };
  }, [retry, txnRef]);

  const result = (() => {
    if (checking) {
      return {
        title: 'Đang xác nhận thanh toán',
        message:
          'Đang chờ VNPay xác nhận với hệ thống. Trạng thái chỉ được cập nhật sau khi backend xác minh IPN.',
      };
    }

    switch (status) {
      case 'paid':
        return {
          title: 'Thanh toán VNPay thành công',
          message:
            'Hệ thống đã nhận xác nhận từ VNPay. Lịch khám đã được xác nhận và khung giờ tiếp tục được giữ cho bạn.',
        };
      case 'refund_pending':
        return {
          title: 'Đã nhận tiền · chờ hoàn tiền',
          message:
            'VNPay xác nhận sau khi khung giờ hết hạn. Lịch đã hủy; khoản thanh toán được ghi nhận để nhân viên xử lý hoàn tiền.',
        };
      case 'failed':
        return {
          title: 'Thanh toán chưa thành công',
          message:
            'VNPay đã phản hồi giao dịch không thành công. Bạn có thể kiểm tra lại lịch hẹn trước khi thử lại.',
        };
      case 'expired':
        return {
          title: 'Giao dịch đã hết hạn',
          message: 'Đã quá 20 phút giữ chỗ. Lịch được tự hủy và khung giờ đã mở lại.',
        };
      case 'cancelled':
        return {
          title: 'Thanh toán đã bị hủy',
          message: 'Giao dịch này đã được hệ thống ghi nhận là đã hủy.',
        };
      case 'pending':
        return {
          title: 'Chưa nhận được xác nhận',
          message:
            'Giao dịch vẫn đang chờ VNPay gửi xác nhận. Bạn có thể kiểm tra lại sau ít phút.',
        };
      case 'missing':
        return {
          title: 'Thiếu thông tin giao dịch',
          message: 'Không tìm thấy mã giao dịch trong đường dẫn trả về từ VNPay.',
        };
      case 'not_found':
        return {
          title: 'Không tìm thấy giao dịch',
          message:
            'Mã giao dịch không khớp với payment attempt trong hệ thống. Vui lòng kiểm tra lịch hẹn hoặc liên hệ hỗ trợ.',
        };
      default:
        return {
          title: 'Không thể kiểm tra thanh toán',
          message: 'Hãy kiểm tra kết nối rồi thử tải trạng thái giao dịch lần nữa.',
        };
    }
  })();

  const isPaid = status === 'paid';
  const isError = [
    'failed',
    'expired',
    'cancelled',
    'missing',
    'not_found',
    'unavailable',
  ].includes(status);

  return (
    <div className="mx-auto min-h-[55vh] w-full max-w-3xl px-4 py-12 sm:px-6">
      <section
        className={`rounded-2xl border p-6 text-center shadow-sm ${
          isPaid
            ? 'border-emerald-200 bg-emerald-50'
            : isError
              ? 'border-red-200 bg-red-50'
              : 'border-amber-200 bg-amber-50'
        }`}
        aria-live="polite"
      >
        <div
          className={`mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-full text-2xl font-bold ${
            isPaid
              ? 'bg-emerald-100 text-emerald-700'
              : isError
                ? 'bg-red-100 text-red-700'
                : 'bg-amber-100 text-amber-700'
          }`}
          aria-hidden="true"
        >
          {isPaid ? '✓' : status === 'checking' || checking ? '…' : '!'}
        </div>
        <h1 className="text-2xl font-bold text-brand-900">{result.title}</h1>
        <p className="my-4 text-slate-700">{result.message}</p>
        {error && (
          <p role="alert" className="mb-4 rounded-lg bg-red-100 p-3 text-left text-red-800">
            {error}
          </p>
        )}
        {txnRef && (
          <p className="mb-5 break-all text-sm text-slate-600">
            Mã giao dịch: <span className="font-semibold">{txnRef}</span>
          </p>
        )}
        {['pending', 'unavailable'].includes(status) && !checking && (
          <button
            className="mb-3 inline-flex min-h-11 items-center rounded-xl border border-sky-600 px-5 font-semibold text-sky-700 hover:bg-sky-50"
            onClick={() => {
              setStatus('checking');
              setChecking(true);
              setError('');
              setRetry((current) => current + 1);
            }}
          >
            Kiểm tra lại
          </button>
        )}
        <div className="flex flex-wrap justify-center gap-3">
          <Link
            className="inline-flex min-h-11 items-center rounded-xl bg-sky-600 px-5 font-semibold text-white hover:bg-sky-700"
            to="/lich-hen"
          >
            Xem lịch hẹn
          </Link>
          <Link
            className="inline-flex min-h-11 items-center rounded-xl border border-slate-300 px-5 font-semibold text-slate-700 hover:bg-white"
            to="/"
          >
            Về trang chủ
          </Link>
        </div>
      </section>
    </div>
  );
}
