import { BillingPanel } from '../components/BillingPanel';
import { appointmentPrice, financialBalance } from '../helpers/PricingHelpers';
import { insuranceStatuses } from '../helpers/InsuranceHelpers';
import { useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { FiCalendar, FiInfo, FiMapPin } from 'react-icons/fi';
import { useHospital } from '../state/context';
import { facilityAvailableTimes, isAdmin, future } from '../data/domain';
import { statuses } from '../data/constants';
import { dateKey, money } from '../helpers/FormatHelpers';
import { Alert } from '../components/Alert';
import { Badge } from '../components/Badge';
import { Empty } from '../components/Empty';
import { Field } from '../components/Field';
import { FilterPanel } from '../components/FilterPanel';
import { Modal } from '../components/Modal';
import { PageTitle } from '../components/PageTitle';
import { Select } from '../components/Select';
import { Table } from '../components/Table';
import { Pagination } from '../components/Pagination';
import { PriceBreakdown } from '../components/PriceBreakdown';
import { usePagination } from '../hooks/usePagination';
import { formatDate, name, recordBase } from '../helpers/ClinicalHelpers';
import { getFilteredAppointments } from '../helpers/AppointmentHelpers';
import { appointmentApi, paymentApi } from '../api/client';

function AppointmentAmount({ db, appointment }) {
  const price = appointmentPrice(appointment).patientDue;
  const remaining = financialBalance(db, appointment).patientDue;
  return (
    <div className="grid gap-0.5 text-sm">
      <span className="text-xs font-medium text-slate-500">Giá đặt khám</span>
      <strong className="text-base text-brand-900">
        {price === null ? 'Chờ xác minh BHYT' : money(price)}
      </strong>
      {appointment.status === 'awaiting_payment' && appointment.paymentExpiresAt ? (
        <span className="text-xs font-medium text-amber-700">
          Giữ chỗ đến{' '}
          {new Date(appointment.paymentExpiresAt).toLocaleTimeString('vi-VN', {
            hour: '2-digit',
            minute: '2-digit',
            timeZone: 'Asia/Ho_Chi_Minh',
          })}{' '}
          · thanh toán trong 20 phút
        </span>
      ) : appointment.source === 'backend' && appointment.paymentStatus === 'paid' ? (
        <span className="text-xs font-semibold text-emerald-700">Đã thanh toán VNPay</span>
      ) : remaining !== null && price !== null && remaining < price ? (
        <span className="text-xs text-slate-600">Còn phải trả {money(remaining)}</span>
      ) : null}
    </div>
  );
}

export function AppointmentsPage() {
  const { db, user, dispatch, createDemoExamination } = useHospital();
  const patient = user.role === 'patient';
  const doctor = user.role === 'doctor';
  const receptionist = user.role === 'staff' || isAdmin(user);
  const [period, setPeriod] = useState('upcoming');
  const [status, setStatus] = useState(user.role === 'staff' ? 'pending' : '');
  const [date, setDate] = useState(doctor ? dateKey() : '');
  const [branchId, setBranchId] = useState('');
  const [query, setQuery] = useState('');
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [action, setAction] = useState(null);
  const [availableTimes, setAvailableTimes] = useState([]);
  const [loadingTimes, setLoadingTimes] = useState(false);
  const [timesLoadFailed, setTimesLoadFailed] = useState(false);
  const [selectedTime, setSelectedTime] = useState('');
  const [selectedDoctorId, setSelectedDoctorId] = useState('');
  const timesRequest = useRef(0);
  const submittingRef = useRef(false);
  const [submitting, setSubmitting] = useState(false);
  const [creatingDemo, setCreatingDemo] = useState(false);
  const [demoId, setDemoId] = useState('');
  const [billingId, setBillingId] = useState('');
  const [pricingId, setPricingId] = useState('');
  const [payingId, setPayingId] = useState('');
  const [receivingId, setReceivingId] = useState('');
  const pricingAppointment = db.appointments.find((row) => row.id === pricingId);
  const rows = getFilteredAppointments(db, user, { period, status, date, branchId, query }).filter(
    (a) =>
      user.role !== 'staff' ||
      (['pending', 'awaiting_payment', 'confirmed'].includes(a.status) &&
        (future(a.date, a.time) || (a.status === 'confirmed' && a.date === dateKey()))),
  );
  const reviewCount =
    user.role === 'staff'
      ? db.appointments.filter(
          (a) => a.branchId === user.branchId && a.status === 'pending' && future(a.date, a.time),
        ).length
      : 0;
  const cards = usePagination(rows, 8);
  function open(row, type) {
    setAction({ row, type });
    setError('');
    setSuccess('');
    setSelectedTime('');
    setSelectedDoctorId('');
    setAvailableTimes([]);
    setTimesLoadFailed(false);
    timesRequest.current += 1;
    if (type === 'confirmed' && row.bookingMode === 'facility') loadAvailableTimes(row);
  }
  function closeAction() {
    timesRequest.current += 1;
    setAction(null);
  }
  async function loadAvailableTimes(row) {
    const requestId = ++timesRequest.current;
    setLoadingTimes(true);
    setTimesLoadFailed(false);
    try {
      const times =
        row.source === 'backend'
          ? await appointmentApi.availableTimes(row.id)
          : facilityAvailableTimes(db, row);
      if (requestId !== timesRequest.current) return;
      const options = times.map((time) => String(time).slice(0, 5));
      setAvailableTimes(options);
      setSelectedTime((current) => (options.includes(current) ? current : ''));
    } catch (e) {
      if (requestId !== timesRequest.current) return;
      setAvailableTimes([]);
      setSelectedTime('');
      setTimesLoadFailed(true);
      setError(e.message);
    } finally {
      if (requestId === timesRequest.current) setLoadingTimes(false);
    }
  }
  async function startVnpay(row) {
    setPayingId(row.id);
    setError('');
    setSuccess('');
    try {
      if (row.source !== 'backend') {
        throw new Error(
          'Lịch này đang dùng dữ liệu demo trên trình duyệt. Hãy đăng nhập tài khoản backend để thanh toán VNPay thật.',
        );
      }
      const result = await paymentApi.createVnpay(row.id);
      if (!result?.paymentUrl)
        throw new Error(result?.message || 'VNPay chưa trả về liên kết thanh toán.');
      window.location.assign(result.paymentUrl);
    } catch (e) {
      setError(e.message);
      setPayingId('');
    }
  }
  async function receiveAppointment(row) {
    setReceivingId(row.id);
    setError('');
    setSuccess('');
    try {
      await dispatch('receive', { id: row.id });
      setSuccess('Đã tiếp nhận bệnh nhân. Bác sĩ có thể bắt đầu khám.');
    } catch (e) {
      setError(e.message);
    } finally {
      setReceivingId('');
    }
  }
  async function createDemo() {
    if (creatingDemo) return;
    setCreatingDemo(true);
    setError('');
    setSuccess('');
    setDemoId('');
    try {
      const result = await createDemoExamination();
      setDate(dateKey());
      setStatus('');
      setQuery('');
      setDemoId(result.id);
      setSuccess(
        result.refreshFailed
          ? 'Đã tạo ca khám mẫu. Danh sách chưa tải lại được; vui lòng thử lại sau.'
          : 'Đã tạo ca khám mẫu hôm nay. Bạn có thể mở để thực hành khám.',
      );
    } catch (caught) {
      setError(caught.message);
    } finally {
      setCreatingDemo(false);
    }
  }
  async function submit(e) {
    e.preventDefault();
    if (submittingRef.current) return;
    submittingRef.current = true;
    setSubmitting(true);
    try {
      const result = await dispatch(action.type === 'pay' ? 'pay' : 'appointment', {
        id: action.row.id,
        status: action.type,
        ...Object.fromEntries(new FormData(e.currentTarget)),
      });
      setSuccess(
        action.type === 'cancelled' && result?.refreshFailed
          ? 'Lịch đã được hủy. Danh sách chưa tải lại được; vui lòng kiểm tra lại sau.'
          : action.type === 'cancelled' && action.row.paymentStatus === 'paid'
            ? 'Lịch đã được hủy. Khoản đã thanh toán đang chờ xử lý hoàn tiền.'
            : action.type === 'cancelled'
              ? 'Lịch đã được hủy.'
              : action.type === 'pay'
                ? 'Đã ghi nhận thu tiền mô phỏng.'
                : 'Đã cập nhật lịch hẹn.',
      );
      setError('');
      closeAction();
    } catch (e) {
      setError(e.message);
      if (action.type === 'confirmed' && action.row.bookingMode === 'facility')
        await loadAvailableTimes(action.row);
    } finally {
      submittingRef.current = false;
      setSubmitting(false);
    }
  }
  const doctorsForSelectedTime =
    action?.type === 'confirmed' && action.row.bookingMode === 'facility'
      ? db.doctors.filter(
          (doctor) =>
            doctor.active !== false &&
            doctor.branchId === action.row.branchId &&
            doctor.specialtyId === action.row.specialtyId &&
            db.schedulePreviews.some(
              (day) =>
                day.doctorId === doctor.id &&
                day.date === action.row.date &&
                day.times.includes(selectedTime),
            ),
        )
      : [];
  const staffFilterClass = (selected) =>
    `min-h-28 rounded-2xl border-2 p-4 text-left transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-600 ${
      selected
        ? 'border-sky-600 bg-sky-50 shadow-sm'
        : 'border-slate-200 bg-white hover:border-sky-300 hover:bg-sky-50'
    }`;
  function actions(a) {
    const record = db.records.find((r) => r.appointmentId === a.id && r.finalized);
    const today = dateKey();
    const slotAvailable =
      a.paymentStatus === 'paid' ||
      !a.doctorId ||
      db.schedulePreviews.some(
        (day) => day.doctorId === a.doctorId && day.date === a.date && day.times.includes(a.time),
      );
    const actionBase =
      'inline-flex min-h-11 w-full items-center justify-center rounded-xl px-4 py-2.5 text-center text-sm font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-600 sm:w-auto';
    const primaryAction = `${actionBase} border border-sky-700 bg-sky-700 text-white shadow-sm hover:bg-sky-800 disabled:cursor-not-allowed disabled:border-slate-200 disabled:bg-slate-100 disabled:text-slate-500 disabled:shadow-none`;
    const secondaryAction = `${actionBase} border border-slate-300 bg-white text-slate-800 hover:border-sky-500 hover:bg-sky-50`;
    const dangerAction = `${actionBase} border border-red-200 bg-white text-red-700 hover:border-red-400 hover:bg-red-50`;
    const mutedAction = `${actionBase} cursor-not-allowed border border-slate-200 bg-slate-100 text-slate-500`;
    let guidance = null;
    if (user.role === 'staff') {
      if (a.status === 'pending') {
        guidance = slotAvailable
          ? ['amber', 'Lịch đang chờ duyệt. Kiểm tra thông tin rồi chấp nhận hoặc từ chối.']
          : ['amber', 'Khung giờ đã được giữ cho lịch khác. Hãy từ chối và ghi rõ lý do.'];
      } else if (a.status === 'awaiting_payment') {
        guidance = ['amber', 'Đã duyệt lịch. Cần bệnh nhân thanh toán trước khi tiếp nhận.'];
      } else if (a.status === 'confirmed' && a.billing.receivedAt) {
        guidance = ['green', 'Đã tiếp nhận. Bác sĩ có thể bắt đầu khám.'];
      } else if (a.status === 'confirmed' && a.date === today) {
        guidance = ['blue', 'Khi bệnh nhân đến quầy, xác nhận tiếp nhận để bác sĩ có thể khám.'];
      } else if (a.status === 'confirmed' && a.date > today) {
        guidance = [
          'slate',
          `Có thể tiếp nhận vào ngày khám (${formatDate(a.date)}) khi bệnh nhân đến.`,
        ];
      } else if (a.status === 'confirmed') {
        guidance = ['amber', 'Đã qua ngày khám và lịch này chưa được tiếp nhận.'];
      }
    } else if (doctor && a.status === 'confirmed' && !a.billing.receivedAt) {
      guidance = ['amber', 'Nhân viên cần xác nhận bệnh nhân đã đến trước khi bắt đầu khám.'];
    } else if (patient && a.status === 'confirmed') {
      guidance = a.billing.receivedAt
        ? ['green', 'Cơ sở đã tiếp nhận bạn. Vui lòng chờ đến lượt khám.']
        : ['blue', `Lịch đã xác nhận. Đến quầy tiếp nhận vào ngày ${formatDate(a.date)}.`];
    }
    const guidanceTone = {
      amber: 'border-amber-200 bg-amber-50 text-amber-900',
      blue: 'border-sky-200 bg-sky-50 text-sky-900',
      green: 'border-emerald-200 bg-emerald-50 text-emerald-900',
      slate: 'border-slate-200 bg-slate-50 text-slate-700',
    };
    return (
      <div className="min-w-0 space-y-3">
        {guidance && (
          <p
            className={`flex items-start gap-2 rounded-xl border px-3 py-2.5 text-sm leading-5 ${guidanceTone[guidance[0]]}`}
          >
            <FiInfo className="mt-0.5 shrink-0" aria-hidden="true" />
            <span>{guidance[1]}</span>
          </p>
        )}
        <div className="flex flex-col gap-2 sm:flex-row sm:flex-wrap sm:items-center">
          {patient && a.status === 'awaiting_payment' && a.paymentStatus === 'pending' && (
            <button
              type="button"
              className={primaryAction}
              disabled={payingId === a.id}
              onClick={() => startVnpay(a)}
            >
              {payingId === a.id ? 'Đang mở VNPay…' : 'Thanh toán VNPay'}
            </button>
          )}
          {receptionist && a.status === 'pending' && (
            <>
              {slotAvailable ? (
                <button
                  type="button"
                  className={primaryAction}
                  onClick={() => open(a, 'confirmed')}
                >
                  Duyệt lịch
                </button>
              ) : (
                <button type="button" className={mutedAction} disabled>
                  Chưa thể duyệt
                </button>
              )}
              <button type="button" className={dangerAction} onClick={() => open(a, 'rejected')}>
                Từ chối
              </button>
            </>
          )}
          {receptionist && a.status === 'awaiting_payment' && (
            <button type="button" className={mutedAction} disabled>
              Chờ thanh toán
            </button>
          )}
          {receptionist &&
            a.bookingMode === 'facility' &&
            a.source !== 'backend' &&
            a.status === 'confirmed' &&
            a.billing.receivedAt &&
            !future(a.date, a.time) && (
              <button type="button" className={primaryAction} onClick={() => open(a, 'completed')}>
                Đánh dấu đã khám
              </button>
            )}
          {doctor && a.status === 'confirmed' && a.billing.receivedAt && (
            <Link className={primaryAction} to={'/bac-si-lam-viec/kham/' + a.id}>
              Bắt đầu khám
            </Link>
          )}
          {doctor && a.status === 'confirmed' && !a.billing.receivedAt && (
            <button type="button" className={mutedAction} disabled>
              Chờ tiếp nhận
            </button>
          )}
          {receptionist &&
            a.source === 'backend' &&
            a.status === 'confirmed' &&
            !a.billing.receivedAt && (
              <button
                type="button"
                className={a.date === today ? primaryAction : mutedAction}
                disabled={a.date !== today || receivingId === a.id}
                onClick={() => receiveAppointment(a)}
              >
                {receivingId === a.id
                  ? 'Đang tiếp nhận…'
                  : a.date === today
                    ? 'Xác nhận tiếp nhận'
                    : 'Tiếp nhận vào ngày khám'}
              </button>
            )}
          {['awaiting_payment', 'pending', 'confirmed'].includes(a.status) &&
            !a.billing.receivedAt &&
            (isAdmin(user) || patient) &&
            future(a.date, a.time) && (
              <button type="button" className={dangerAction} onClick={() => open(a, 'cancelled')}>
                Hủy lịch
              </button>
            )}
          {isAdmin(user) &&
            a.source !== 'backend' &&
            a.status === 'confirmed' &&
            !a.billing.receivedAt &&
            !future(a.date, a.time) && (
              <button type="button" className={dangerAction} onClick={() => open(a, 'absent')}>
                Đánh dấu vắng mặt
              </button>
            )}
          {(patient || receptionist) && a.source !== 'backend' && (
            <button type="button" className={secondaryAction} onClick={() => setBillingId(a.id)}>
              Chi phí & BHYT
            </button>
          )}
          {(patient || receptionist) && a.source === 'backend' && (
            <button type="button" className={secondaryAction} onClick={() => setPricingId(a.id)}>
              Xem bảng giá & BHYT
            </button>
          )}
          {a.source === 'backend' && a.paymentStatus === 'refund_pending' && (
            <span className="rounded-full bg-amber-50 px-2.5 py-1 text-xs font-semibold text-amber-800">
              Chờ xử lý hoàn tiền
            </span>
          )}
          {isAdmin(user) && a.status === 'completed' && (
            <span className="inline-flex items-center rounded-full bg-slate-100 px-2.5 py-1 text-xs font-bold text-slate-700">
              {financialBalance(db, a).settled ? 'Đã thanh toán' : 'Chưa thanh toán'}
            </span>
          )}
          {(patient || doctor) && record && (
            <Link className={secondaryAction} to={recordBase(user) + '/' + record.id}>
              Xem kết quả →
            </Link>
          )}
          {doctor && (
            <Link
              className={secondaryAction}
              to={'/bac-si-lam-viec/ho-so?patientId=' + a.patientId}
            >
              Xem hồ sơ bệnh án
            </Link>
          )}
        </div>
      </div>
    );
  }
  return (
    <div
      className={
        patient ? 'mx-auto min-h-[55vh] w-full max-w-7xl px-4 py-10 sm:px-6 sm:py-14 lg:px-8' : ''
      }
    >
      <PageTitle
        title={
          patient
            ? 'Lịch hẹn của tôi'
            : doctor
              ? 'Lịch khám được phân công'
              : user.role === 'staff'
                ? 'Duyệt hồ sơ & tiếp nhận'
                : 'Lịch hẹn & khoản thu'
        }
        description={
          doctor
            ? 'Khám bệnh nhân đã được nhân viên duyệt và tiếp nhận; mở hồ sơ để xem lịch sử toàn hệ thống.'
            : user.role === 'staff'
              ? 'Duyệt lịch và sắp xếp giờ khám. Khi bệnh nhân đến, mở mục Đã thanh toán để xác nhận tiếp nhận.'
              : 'Thông tin lịch khám, trạng thái và các bước tiếp theo.'
        }
      >
        {user.role === 'staff' && (
          <Link
            className="inline-flex min-h-11 items-center justify-center rounded-xl bg-sky-700 px-5 py-2.5 font-semibold text-white hover:bg-sky-800"
            to="/nhan-vien/dat-lich"
          >
            + Đặt lịch hộ khách
          </Link>
        )}
        {patient && (
          <Link
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-sky-600 px-5 py-2.5 font-semibold text-white shadow-sm transition hover:bg-sky-700 disabled:pointer-events-none disabled:opacity-50"
            to="/dat-lich"
          >
            + Đặt lịch mới
          </Link>
        )}
      </PageTitle>
      {doctor && (
        <div className="mb-5 flex flex-wrap items-center gap-3">
          <button
            type="button"
            onClick={createDemo}
            disabled={creatingDemo}
            className="inline-flex min-h-10 items-center rounded-lg border border-emerald-300 bg-emerald-50 px-4 py-2 text-sm font-semibold text-emerald-800 transition-colors hover:border-emerald-500 hover:bg-emerald-100 hover:text-emerald-950 disabled:opacity-50"
          >
            {creatingDemo ? 'Đang tạo ca mẫu…' : '+ Tạo ca khám mẫu hôm nay'}
          </button>
          {demoId && (
            <Link
              className="font-semibold text-sky-700 hover:text-sky-900"
              to={'/bac-si-lam-viec/kham/' + demoId}
            >
              Mở ca khám mẫu →
            </Link>
          )}
        </div>
      )}
      {patient && (
        <div className="flex gap-2 overflow-x-auto border-b border-slate-200 pb-px [&>button]:min-h-11 [&>button]:shrink-0 [&>button]:border-b-2 [&>button]:border-transparent [&>button]:px-4 [&>button]:font-semibold [&>button]:text-slate-500">
          <button
            className={period === 'upcoming' ? 'border-sky-600! text-sky-700!' : ''}
            onClick={() => setPeriod('upcoming')}
          >
            Sắp tới
          </button>
          <button
            className={period === 'past' ? 'border-sky-600! text-sky-700!' : ''}
            onClick={() => setPeriod('past')}
          >
            Đã qua
          </button>
        </div>
      )}
      {doctor && (
        <div className="flex flex-wrap items-center gap-2">
          <button
            aria-pressed={date === dateKey() && status === ''}
            className={`inline-flex min-h-9 items-center justify-center rounded-lg border px-4 py-2 text-sm font-semibold transition-colors hover:border-sky-500 hover:bg-sky-600 hover:text-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-600 ${date === dateKey() && status === '' ? 'border-sky-600 bg-sky-100 text-sky-800' : 'border-slate-300 bg-white text-slate-700'}`}
            onClick={() => {
              setDate(dateKey());
              setStatus('');
              setQuery('');
            }}
          >
            Hôm nay
          </button>
          <button
            aria-pressed={date === '' && status === 'pending'}
            className={`inline-flex min-h-9 items-center justify-center rounded-lg border px-4 py-2 text-sm font-semibold transition-colors hover:border-sky-500 hover:bg-sky-600 hover:text-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-600 ${date === '' && status === 'pending' ? 'border-sky-600 bg-sky-100 text-sky-800' : 'border-slate-300 bg-white text-slate-700'}`}
            onClick={() => {
              setDate('');
              setStatus('pending');
              setQuery('');
            }}
          >
            Yêu cầu chờ duyệt
          </button>
          <button
            aria-pressed={date === '' && status === ''}
            className={`inline-flex min-h-9 items-center justify-center rounded-lg border px-4 py-2 text-sm font-semibold transition-colors hover:border-sky-500 hover:bg-sky-600 hover:text-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-600 ${date === '' && status === '' ? 'border-sky-600 bg-sky-100 text-sky-800' : 'border-slate-300 bg-white text-slate-700'}`}
            onClick={() => {
              setDate('');
              setStatus('');
              setQuery('');
            }}
          >
            Tất cả lịch
          </button>
        </div>
      )}
      {user.role === 'staff' && (
        <div className="mb-5 grid gap-3 sm:grid-cols-3">
          <button
            type="button"
            onClick={() => setStatus('pending')}
            aria-pressed={status === 'pending'}
            className={staffFilterClass(status === 'pending')}
          >
            <span className="block text-sm font-semibold text-slate-600">Cần duyệt</span>
            <strong className="mt-1 block text-2xl text-brand-900">{reviewCount}</strong>
            <span className="text-xs text-slate-500">Yêu cầu mới · tại cơ sở của bạn</span>
          </button>
          <button
            type="button"
            onClick={() => setStatus('awaiting_payment')}
            aria-pressed={status === 'awaiting_payment'}
            className={staffFilterClass(status === 'awaiting_payment')}
          >
            <span className="block text-sm font-semibold text-slate-600">Chờ thanh toán</span>
            <strong className="mt-1 block text-2xl text-brand-900">
              {
                db.appointments.filter(
                  (a) =>
                    a.branchId === user.branchId &&
                    a.status === 'awaiting_payment' &&
                    future(a.date, a.time),
                ).length
              }
            </strong>
            <span className="text-xs text-slate-500">Khung giờ đang được giữ 20 phút</span>
          </button>
          <button
            type="button"
            onClick={() => setStatus('confirmed')}
            aria-pressed={status === 'confirmed'}
            className={staffFilterClass(status === 'confirmed')}
          >
            <span className="block text-sm font-semibold text-slate-600">Đã thanh toán</span>
            <strong className="mt-1 block text-2xl text-brand-900">
              {
                db.appointments.filter(
                  (a) =>
                    a.branchId === user.branchId &&
                    a.status === 'confirmed' &&
                    a.paymentStatus === 'paid' &&
                    a.date >= dateKey(),
                ).length
              }
            </strong>
            <span className="text-xs text-slate-500">Tiếp nhận vào đúng ngày khám</span>
          </button>
        </div>
      )}
      <FilterPanel>
        <Field label={patient ? 'Tìm lịch khám' : 'Tìm bệnh nhân / mã lịch'}>
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Nhập tên hoặc mã lịch…"
          />
        </Field>
        {user.role !== 'staff' && (
          <Select
            label="Trạng thái"
            value={status}
            onChange={setStatus}
            options={Object.entries(statuses)
              .slice(0, 6)
              .map(([id, name]) => ({ id, name }))}
            placeholder="Tất cả trạng thái"
          />
        )}
        <Field label="Ngày khám">
          <input type="date" value={date} onChange={(e) => setDate(e.target.value)} />
        </Field>
        {(patient || user.role === 'superAdmin') && (
          <Select
            label="Cơ sở"
            value={branchId}
            onChange={setBranchId}
            options={db.branches}
            placeholder="Tất cả cơ sở"
          />
        )}
      </FilterPanel>
      <Alert error={!action && error} success={success} />
      {isAdmin(user) ? (
        <Table
          headers={['Lịch khám', 'Người khám', 'Cơ sở / bác sĩ', 'Trạng thái', 'Thao tác']}
          empty={!rows.length}
        >
          {rows.map((a) => (
            <tr key={a.id} data-appointment-id={a.id}>
              <td>
                <strong>
                  {formatDate(a.date)} · {a.time}
                </strong>
                <small className="break-all font-mono text-xs text-slate-600">{a.id}</small>
                <span>{a.serviceName}</span>
                <AppointmentAmount db={db} appointment={a} />
              </td>
              <td>
                {a.patientName}
                <small>{a.phone}</small>
              </td>
              <td>
                {name(db, 'branches', a.branchId)}
                <small>{a.doctorId ? name(db, 'doctors', a.doctorId) : 'Không chọn bác sĩ'}</small>
              </td>
              <td>
                <Badge status={a.status} />
                <small>{insuranceStatuses[a.billing.insurance.status]}</small>
                {a.reason && <small>{a.reason}</small>}
              </td>
              <td>{actions(a)}</td>
            </tr>
          ))}
        </Table>
      ) : (
        <div className="overflow-hidden rounded-lg border border-slate-200 bg-white">
          <div className="space-y-4 p-4 sm:p-5">
            {cards.pageItems.map((a) => (
              <article
                className="grid gap-5 rounded-lg border border-slate-200 bg-white p-5 md:grid-cols-[8rem_minmax(0,1fr)]"
                key={a.id}
                data-appointment-id={a.id}
              >
                <div className="flex items-center gap-3 rounded-xl bg-sky-50 p-4 text-sky-800 md:flex-col md:justify-center md:text-center [&_strong]:text-xl">
                  <FiCalendar />
                  <strong>{a.time || 'Chờ giờ'}</strong>
                  <span>{formatDate(a.date)}</span>
                </div>
                <div className="min-w-0">
                  <div className="mb-3 flex flex-wrap items-start justify-between gap-3 [&_h2]:text-xl [&_h2]:font-bold [&_h2]:text-brand-900">
                    <h2>{doctor ? a.patientName : a.serviceName}</h2>
                    <Badge status={a.status} />
                  </div>
                  <p>
                    {doctor
                      ? a.serviceName + ' · ' + a.phone
                      : a.doctorId
                        ? name(db, 'doctors', a.doctorId)
                        : 'Không chọn bác sĩ · nhân viên cơ sở xử lý'}
                  </p>
                  <p>
                    <FiMapPin /> {name(db, 'branches', a.branchId)} ·{' '}
                    {name(db, 'departments', a.departmentId)}
                  </p>
                  <small className="break-all font-mono text-xs text-slate-600">
                    Mã lịch: {a.id}
                  </small>
                  {a.reason && (
                    <p className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
                      {a.reason}
                    </p>
                  )}
                  <div className="mt-5 grid gap-4 border-t border-slate-200 pt-4 lg:grid-cols-[minmax(10rem,12rem)_minmax(0,1fr)] lg:gap-6">
                    <AppointmentAmount db={db} appointment={a} />
                    {actions(a)}
                  </div>
                </div>
              </article>
            ))}
            {!rows.length && (
              <Empty
                text={
                  user.role === 'staff'
                    ? 'Không có lịch cần xử lý trong bộ lọc này.'
                    : 'Không có lịch hẹn phù hợp.'
                }
              />
            )}
          </div>
          <Pagination
            page={cards.page}
            pageCount={cards.pageCount}
            total={rows.length}
            onPage={cards.setPage}
          />
        </div>
      )}
      {billingId && (
        <Modal wide title="Chi phí, BHYT & thanh toán" close={() => setBillingId('')}>
          <BillingPanel appointmentId={billingId} />
        </Modal>
      )}
      {pricingAppointment && (
        <Modal title="Bảng tính giá & BHYT" close={() => setPricingId('')}>
          <div className="space-y-4">
            <p className="text-sm text-slate-600">
              Lịch {pricingAppointment.id} · Giá đặt khám được lưu khi tạo lịch.
            </p>
            <PriceBreakdown
              price={appointmentPrice(pricingAppointment)}
              title="Chi tiết giá dịch vụ"
            />
            <p className="rounded-xl bg-sky-50 p-3 text-sm text-sky-900">
              BHYT chưa được áp dụng trong thanh toán trực tuyến. Mức BHYT ở bảng này là 0đ.
            </p>
          </div>
        </Modal>
      )}
      {action && (
        <Modal
          title={
            action.type === 'pay'
              ? 'Xác nhận thu tiền mô phỏng'
              : action.type === 'confirmed'
                ? action.row.bookingMode === 'facility'
                  ? 'Duyệt hồ sơ, chọn giờ và bác sĩ'
                  : 'Duyệt hồ sơ & xác nhận lịch'
                : 'Cập nhật lịch hẹn'
          }
          close={closeAction}
        >
          <form onSubmit={submit} className="space-y-4">
            <p className="text-sm text-slate-700">
              <strong>{action.row.patientName}</strong> · {formatDate(action.row.date)}
              {action.row.time ? ` · ${action.row.time}` : ''}
            </p>
            <p className="text-sm text-slate-600">
              {action.type === 'pay'
                ? money(action.row.price)
                : action.type === 'confirmed' && action.row.paymentStatus !== 'paid'
                  ? 'Sau khi duyệt, giờ khám được giữ 20 phút để khách thanh toán.'
                  : statuses[action.type]}
            </p>
            {action.type === 'cancelled' && action.row.paymentStatus === 'paid' && (
              <p className="rounded-lg bg-amber-50 p-3 text-sm text-amber-900">
                Lịch đã thanh toán VNPay. Sau khi hủy, khoản tiền sẽ chờ nhân viên xử lý hoàn tiền.
              </p>
            )}
            {action.type === 'confirmed' && action.row.bookingMode === 'facility' && (
              <fieldset className="space-y-3">
                <legend className="text-sm font-semibold text-slate-800">
                  Giờ tiếp nhận còn trống
                </legend>
                <p className="text-xs text-slate-500">
                  Theo giờ hoạt động của cơ sở và các lịch đã giữ chỗ. Mỗi lượt cách nhau 30 phút.
                </p>
                {loadingTimes ? (
                  <p className="rounded-xl bg-slate-50 p-4 text-sm text-slate-600" role="status">
                    Đang kiểm tra khung giờ…
                  </p>
                ) : availableTimes.length ? (
                  <div className="grid max-h-56 grid-cols-2 gap-2 overflow-y-auto pr-1 sm:grid-cols-4">
                    {availableTimes.map((time) => (
                      <label key={time} className="cursor-pointer">
                        <input
                          className="peer sr-only"
                          type="radio"
                          name="time"
                          value={time}
                          checked={selectedTime === time}
                          onChange={() => {
                            setSelectedTime(time);
                            setSelectedDoctorId('');
                          }}
                          required
                        />
                        <span className="flex min-h-11 items-center justify-center rounded-xl border border-slate-200 bg-white px-3 py-2 font-semibold text-slate-700 transition hover:border-sky-400 peer-checked:border-sky-600 peer-checked:bg-sky-50 peer-checked:text-sky-800 peer-focus-visible:outline peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-sky-600">
                          {time}
                        </span>
                      </label>
                    ))}
                  </div>
                ) : timesLoadFailed ? (
                  <p className="rounded-xl bg-rose-50 p-4 text-sm text-rose-800" role="status">
                    Không tải được giờ tiếp nhận. Vui lòng kiểm tra lại.
                  </p>
                ) : (
                  <p className="rounded-xl bg-amber-50 p-4 text-sm text-amber-900" role="status">
                    Ngày này không còn giờ tiếp nhận phù hợp. Hãy từ chối yêu cầu và ghi rõ lý do để
                    khách đặt ngày khác.
                  </p>
                )}
                <button
                  type="button"
                  className="text-sm font-semibold text-sky-700 hover:text-sky-900"
                  onClick={() => {
                    setError('');
                    loadAvailableTimes(action.row);
                  }}
                  disabled={loadingTimes}
                >
                  Kiểm tra lại giờ trống
                </button>
              </fieldset>
            )}
            {action.type === 'confirmed' &&
              action.row.bookingMode === 'facility' &&
              selectedTime && (
                <Select
                  label="Bác sĩ còn trống vào giờ đã chọn"
                  name="doctorId"
                  value={selectedDoctorId}
                  onChange={setSelectedDoctorId}
                  options={doctorsForSelectedTime}
                  placeholder={
                    doctorsForSelectedTime.length ? 'Chọn bác sĩ' : 'Chưa có bác sĩ còn trống'
                  }
                  required
                />
              )}
            {['rejected', 'cancelled'].includes(action.type) && (
              <Field label="Lý do">
                <textarea name="reason" required={action.type === 'rejected' || isAdmin(user)} />
              </Field>
            )}
            <Alert error={error} />
            <button
              disabled={
                submitting ||
                (action.type === 'confirmed' &&
                  action.row.bookingMode === 'facility' &&
                  (loadingTimes ||
                    !selectedTime ||
                    !selectedDoctorId ||
                    !doctorsForSelectedTime.some((doctor) => doctor.id === selectedDoctorId)))
              }
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-sky-600 px-5 py-2.5 font-semibold text-white shadow-sm transition hover:bg-sky-700 disabled:pointer-events-none disabled:opacity-50"
            >
              Xác nhận
            </button>
          </form>
        </Modal>
      )}
    </div>
  );
}
