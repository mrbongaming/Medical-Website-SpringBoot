import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { authApi } from '../api/client';
import { AuthActionCard } from '../components/AuthActionCard';
import { Button } from '../components/Button';

export function EmailVerificationPage() {
  const [params] = useSearchParams();
  const token = params.get('token') || '';
  const [message, setMessage] = useState('');
  const [error, setError] = useState(token ? '' : 'Liên kết xác minh không có token.');
  const [submitting, setSubmitting] = useState(false);

  async function verify() {
    setSubmitting(true);
    setError('');
    try {
      const response = await authApi.verifyEmail(token);
      setMessage(response.message);
    } catch (caught) {
      setError(caught.message);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthActionCard
      title="Xác minh địa chỉ email"
      description="Nhấn nút bên dưới để hoàn tất đăng ký. Liên kết chỉ dùng được một lần."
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
        {!message && (
          <Button className="w-full" type="button" onClick={verify} disabled={!token || submitting}>
            {submitting ? 'Đang xác minh…' : 'Xác minh email'}
          </Button>
        )}
      </div>
    </AuthActionCard>
  );
}
