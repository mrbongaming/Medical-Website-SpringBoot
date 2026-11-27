import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { authApi, setAccessToken } from '../api/client';
import { useHospital } from '../state/context';
import { Alert } from '../components/Alert';
import { Field } from '../components/Field';
import { Button } from '../components/Button';
import { roleWorkspacePath } from '../helpers/StaffHelpers';

export function AuthPage() {
  const { login, register, apiState } = useHospital();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [mode, setMode] = useState('login');
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [verificationEmail, setVerificationEmail] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [showPassword, setShowPassword] = useState(false);

  function destination(account) {
    const target = params.get('next');
    return target?.startsWith('/') && !target.startsWith('//')
      ? target
      : roleWorkspacePath(account?.role);
  }

  async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    setSubmitting(true);
    setError('');
    setSuccess('');
    try {
      const fields = Object.fromEntries(new FormData(form));
      if (mode === 'register') {
        const response = await register({
          fullName: fields.fullName,
          email: fields.email,
          password: fields.password,
        });
        form.reset();
        setVerificationEmail(fields.email);
        setSuccess(response.message);
      } else {
        const account = await login({ email: fields.email, password: fields.password });
        navigate(destination(account));
      }
    } catch (caught) {
      setError(caught.message);
    } finally {
      setSubmitting(false);
    }
  }

  function selectMode(next) {
    setMode(next);
    setError('');
    setSuccess('');
  }

  async function resendVerification() {
    setSubmitting(true);
    setError('');
    setSuccess('');
    try {
      const response = await authApi.resendVerification(verificationEmail);
      setSuccess(response.message);
    } catch (caught) {
      setError(caught.message);
    } finally {
      setSubmitting(false);
    }
  }

  function continueToLogin() {
    setVerificationEmail('');
    selectMode('login');
  }

  return (
    <div className="mx-auto my-8 grid min-h-[65vh] w-[calc(100%-2rem)] max-w-6xl overflow-hidden rounded-2xl border border-slate-200 bg-white lg:grid-cols-2">
      <div className="bg-slate-900 p-6 text-white sm:p-10 [&_h1]:text-3xl [&_h1]:font-bold sm:[&_h1]:text-4xl [&_p]:mt-4 [&_p]:text-slate-300">
        <span className="mb-2 inline-block text-xs font-bold uppercase tracking-[0.16em] text-sky-300">
          CHÀO MỪNG ĐẾN AN TÂM
        </span>
        <h1>
          Sức khỏe của bạn.
          <br />
          Sự tận tâm của chúng tôi.
        </h1>
        <p>Đăng nhập bằng tài khoản lưu trong MySQL qua backend Spring Boot.</p>
        <div className="mb-8 grid size-16 place-items-center rounded-2xl bg-white/15 text-4xl">
          ✚
        </div>
        <p>
          Trạng thái dữ liệu danh mục:{' '}
          <strong>
            {apiState === 'connected'
              ? 'đã kết nối'
              : apiState === 'empty'
                ? 'đã kết nối, chưa có dữ liệu'
                : apiState === 'connecting'
                  ? 'đang kiểm tra'
                  : 'chưa kết nối'}
          </strong>
        </p>
      </div>
      <section className="bg-white p-5 sm:p-8 [&>h2]:mb-4 [&>h2]:text-xl [&>h2]:font-bold [&>h2]:text-brand-900">
        <div className="flex gap-2 overflow-x-auto border-b border-slate-200 pb-px [&>button]:min-h-11 [&>button]:shrink-0 [&>button]:border-b-2 [&>button]:border-transparent [&>button]:px-4 [&>button]:font-semibold [&>button]:text-slate-500">
          {[
            ['login', 'Đăng nhập'],
            ['register', 'Đăng ký'],
          ].map(([value, label]) => (
            <button
              type="button"
              key={value}
              className={mode === value ? 'border-sky-600! text-sky-700!' : ''}
              onClick={() => selectMode(value)}
            >
              {label}
            </button>
          ))}
        </div>
        <h2>
          {mode === 'login'
            ? 'Đăng nhập bệnh nhân'
            : verificationEmail
              ? 'Xác minh email đăng ký'
              : 'Tạo tài khoản bệnh nhân'}
        </h2>
        {mode === 'register' && (
          <ol
            className="mb-5 grid grid-cols-2 gap-2 text-sm font-semibold"
            aria-label="Các bước đăng ký"
          >
            <li
              className={`rounded-lg px-3 py-2 ${verificationEmail ? 'bg-emerald-50 text-emerald-800' : 'bg-sky-50 text-sky-800'}`}
            >
              1. Thông tin tài khoản
            </li>
            <li
              className={`rounded-lg px-3 py-2 ${verificationEmail ? 'bg-sky-50 text-sky-800' : 'bg-slate-100 text-slate-500'}`}
            >
              2. Xác minh email
            </li>
          </ol>
        )}
        {mode === 'register' && verificationEmail ? (
          <div className="space-y-4">
            <div className="rounded-xl border border-sky-200 bg-sky-50 p-4 text-sm leading-6 text-sky-950">
              <p>Chúng tôi đã gửi liên kết xác minh đến:</p>
              <strong className="break-all">{verificationEmail}</strong>
              <p className="mt-2">
                Mở email và nhấn liên kết xác minh. Sau khi thành công, quay lại đây để đăng nhập.
              </p>
            </div>
            {success && (
              <p
                className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-900"
                role="status"
              >
                {success}
              </p>
            )}
            <Alert error={error} />
            <Button className="w-full" type="button" onClick={continueToLogin}>
              Tôi đã xác minh — đến đăng nhập
            </Button>
            <Button
              className="w-full"
              type="button"
              variant="secondary"
              onClick={resendVerification}
              disabled={submitting}
            >
              {submitting ? 'Đang gửi…' : 'Gửi lại email xác minh'}
            </Button>
            <button
              type="button"
              className="w-full text-sm font-semibold text-sky-700"
              onClick={() => {
                setVerificationEmail('');
                setSuccess('');
                setError('');
              }}
            >
              Đăng ký bằng email khác
            </button>
          </div>
        ) : (
          <form className="space-y-4" onSubmit={submit}>
            {mode === 'register' && (
              <Field label="Họ và tên" required>
                <input name="fullName" autoComplete="name" required />
              </Field>
            )}
            <Field label="Email (tên đăng nhập)" required>
              <input name="email" type="email" autoComplete="email" required />
            </Field>
            <Field label="Mật khẩu" hint="Ít nhất 8 ký tự." required>
              <div className="flex items-center gap-2">
                <input
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  minLength="8"
                  autoComplete={mode === 'register' ? 'new-password' : 'current-password'}
                  required
                />
                <button
                  type="button"
                  aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                  aria-pressed={showPassword}
                  onClick={() => setShowPassword((current) => !current)}
                  className="shrink-0 rounded-lg border border-slate-300 px-3 py-2 text-sm font-semibold text-sky-700"
                >
                  {showPassword ? 'Ẩn' : 'Hiện'}
                </button>
              </div>
            </Field>
            {mode === 'login' && (
              <div className="text-right text-sm font-semibold text-sky-700">
                <Link to="/quen-mat-khau">Quên mật khẩu?</Link>
              </div>
            )}
            {mode === 'register' && (
              <p className="text-sm text-slate-600">
                Đã đăng ký nhưng chưa nhận được email?{' '}
                <Link className="font-semibold text-sky-700" to="/gui-lai-xac-minh">
                  Gửi lại email xác minh
                </Link>
              </p>
            )}
            {success && (
              <p
                className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-900"
                role="status"
              >
                {success}
              </p>
            )}
            <Alert error={error} />
            <Button className="w-full" type="submit" disabled={submitting}>
              {submitting ? 'Đang xử lý…' : mode === 'register' ? 'Tạo tài khoản' : 'Đăng nhập'}
            </Button>
          </form>
        )}
        {!(mode === 'register' && verificationEmail) && (
          <div className="mt-5 border-t border-slate-200 pt-5">
            <Button
              as="a"
              variant="secondary"
              href={authApi.oauthUrl('google')}
              onClick={() => setAccessToken(null)}
              className="w-full"
            >
              Tiếp tục với Google
            </Button>
          </div>
        )}
        <p className="mt-5 text-sm text-slate-500">
          Tài khoản bệnh nhân được xác thực và lưu trong MySQL.
        </p>
      </section>
    </div>
  );
}
