import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { authApi } from '../api/client';
import { AuthActionCard } from '../components/AuthActionCard';
import { Button } from '../components/Button';
import { Field } from '../components/Field';

export function ResetPasswordPage() {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const token = params.get('token') || '';
  const [error, setError] = useState(token ? '' : 'Liên kết đặt lại mật khẩu không có token.');
  const [submitting, setSubmitting] = useState(false);

  async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const fields = Object.fromEntries(new FormData(form));
    if (fields.password !== fields.confirmPassword) {
      setError('Hai mật khẩu chưa trùng nhau.');
      return;
    }
    setSubmitting(true);
    setError('');
    try {
      await authApi.resetPassword(token, fields.password);
      navigate('/dang-nhap', {
        replace: true,
        state: { message: 'Đặt lại mật khẩu thành công. Hãy đăng nhập lại.' },
      });
    } catch (caught) {
      setError(caught.message);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthActionCard
      title="Đặt lại mật khẩu"
      description="Mật khẩu mới phải có ít nhất 8 ký tự. Sau khi đổi thành công, liên kết này sẽ không còn hiệu lực."
    >
      <form className="space-y-4" onSubmit={submit}>
        <Field label="Mật khẩu mới" required>
          <input
            name="password"
            type="password"
            minLength="8"
            maxLength="72"
            autoComplete="new-password"
            required
            disabled={!token || submitting}
          />
        </Field>
        <Field label="Nhập lại mật khẩu mới" required>
          <input
            name="confirmPassword"
            type="password"
            minLength="8"
            maxLength="72"
            autoComplete="new-password"
            required
            disabled={!token || submitting}
          />
        </Field>
        {error && (
          <p
            className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800"
            role="alert"
          >
            {error}
          </p>
        )}
        <Button className="w-full" type="submit" disabled={!token || submitting}>
          {submitting ? 'Đang lưu…' : 'Đặt lại mật khẩu'}
        </Button>
      </form>
    </AuthActionCard>
  );
}
