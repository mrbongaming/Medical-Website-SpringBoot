import { useState } from 'react';
import { authApi } from '../api/client';
import { AuthActionCard } from '../components/AuthActionCard';
import { Button } from '../components/Button';
import { Field } from '../components/Field';

export function ForgotPasswordPage() {
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function submit(event) {
    event.preventDefault();
    const email = new FormData(event.currentTarget).get('email');
    setSubmitting(true);
    setError('');
    try {
      const response = await authApi.forgotPassword(email);
      setMessage(response.message);
    } catch (caught) {
      setError(caught.message);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthActionCard
      title="Quên mật khẩu"
      description="Nhập email đã đăng ký. Nếu tài khoản hợp lệ, chúng tôi sẽ gửi một liên kết đặt lại mật khẩu có hiệu lực trong 30 phút."
    >
      <form className="space-y-4" onSubmit={submit}>
        <Field label="Email" required>
          <input name="email" type="email" autoComplete="email" required />
        </Field>
        {message && <Status type="success">{message}</Status>}
        {error && <Status type="error">{error}</Status>}
        <Button className="w-full" type="submit" disabled={submitting}>
          {submitting ? 'Đang gửi…' : 'Gửi liên kết đặt lại mật khẩu'}
        </Button>
      </form>
    </AuthActionCard>
  );
}

function Status({ type, children }) {
  const colors =
    type === 'error'
      ? 'border-red-200 bg-red-50 text-red-800'
      : 'border-emerald-200 bg-emerald-50 text-emerald-900';
  return (
    <p
      className={`rounded-xl border p-3 text-sm ${colors}`}
      role={type === 'error' ? 'alert' : 'status'}
    >
      {children}
    </p>
  );
}
