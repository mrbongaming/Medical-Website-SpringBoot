import { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { authApi } from '../api/client';
import { AuthActionCard } from '../components/AuthActionCard';
import { Button } from '../components/Button';
import { Field } from '../components/Field';
import { useHospital } from '../state/context';

export function EmailVerificationPage() {
  const { user, refreshUser } = useHospital();
  const location = useLocation();
  const navigate = useNavigate();
  const [code, setCode] = useState('');
  const [message, setMessage] = useState(location.state?.message || '');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function verify(event) {
    event.preventDefault();
    setSubmitting(true);
    setError('');
    try {
      const response = await authApi.verifyEmail(code);
      await refreshUser();
      setMessage(response.message);
      setCode('');
    } catch (caught) {
      setError(caught.message);
    } finally {
      setSubmitting(false);
    }
  }

  async function resend() {
    setSubmitting(true);
    setError('');
    setMessage('');
    try {
      const response = await authApi.resendVerification();
      setMessage(response.message);
      setCode('');
    } catch (caught) {
      setError(caught.message);
    } finally {
      setSubmitting(false);
    }
  }

  const verified = Boolean(user?.emailVerified);

  return (
    <AuthActionCard
      title="Xác minh địa chỉ email"
      description={
        verified
          ? 'Email của bạn đã được xác minh.'
          : `Nhập mã 6 chữ số đã gửi tới ${user?.email || 'email của bạn'}. Mã hết hạn sau 2 phút.`
      }
    >
      <div className="space-y-4">
        {message && (
          <p
            className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-900"
            role="status"
          >
            {message}
          </p>
        )}
        {error && (
          <p
            className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800"
            role="alert"
          >
            {error}
          </p>
        )}
        {!verified && (
          <form className="space-y-4" onSubmit={verify}>
            <Field label="Mã xác minh" hint="Mã gồm đúng 6 chữ số." required>
              <input
                name="code"
                value={code}
                onChange={(event) => setCode(event.target.value.replace(/\D/g, '').slice(0, 6))}
                inputMode="numeric"
                autoComplete="one-time-code"
                pattern="\d{6}"
                maxLength="6"
                className="text-center text-2xl font-bold tracking-[0.35em]"
                required
                autoFocus
              />
            </Field>
            <Button className="w-full" type="submit" disabled={code.length !== 6 || submitting}>
              {submitting ? 'Đang xác minh…' : 'Xác minh mã'}
            </Button>
            <Button
              className="w-full"
              type="button"
              variant="secondary"
              onClick={resend}
              disabled={submitting}
            >
              Gửi mã mới
            </Button>
          </form>
        )}
        {verified && (
          <Button className="w-full" type="button" onClick={() => navigate('/')}>
            Về trang chủ
          </Button>
        )}
      </div>
    </AuthActionCard>
  );
}
