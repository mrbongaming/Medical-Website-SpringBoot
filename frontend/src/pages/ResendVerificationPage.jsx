import { useState } from 'react';
import { authApi } from '../api/client';
import { AuthActionCard } from '../components/AuthActionCard';
import { Button } from '../components/Button';
import { Field } from '../components/Field';

export function ResendVerificationPage() {
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function submit(event) {
    event.preventDefault();
    const email = new FormData(event.currentTarget).get('email');
    setSubmitting(true);
    setError('');
    try {
      const response = await authApi.resendVerification(email);
      setMessage(response.message);
    } catch (caught) {
      setError(caught.message);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthActionCard
      title="Gửi lại email xác minh"
      description="Dùng khi email xác minh trước đó đã hết hạn hoặc không còn trong hộp thư của bạn."
    >
      <form className="space-y-4" onSubmit={submit}>
        <Field label="Email" required>
          <input name="email" type="email" autoComplete="email" required />
        </Field>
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
        <Button className="w-full" type="submit" disabled={submitting}>
          {submitting ? 'Đang gửi…' : 'Gửi email xác minh'}
        </Button>
      </form>
    </AuthActionCard>
  );
}
