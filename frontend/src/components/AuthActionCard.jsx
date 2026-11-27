import { Link } from 'react-router-dom';

export function AuthActionCard({ title, description, children }) {
  return (
    <div className="mx-auto flex min-h-[60vh] w-[calc(100%-2rem)] max-w-xl items-center py-10">
      <section className="w-full rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
        <p className="text-xs font-bold uppercase tracking-[0.16em] text-sky-700">
          Tài khoản An Tâm
        </p>
        <h1 className="mt-2 text-2xl font-bold text-slate-900">{title}</h1>
        <p className="mt-3 text-sm leading-6 text-slate-600">{description}</p>
        <div className="mt-6">{children}</div>
        <Link className="mt-6 inline-block text-sm font-semibold text-sky-700" to="/dang-nhap">
          Quay lại đăng nhập
        </Link>
      </section>
    </div>
  );
}
