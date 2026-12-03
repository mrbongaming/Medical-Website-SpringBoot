import { useMemo, useState } from 'react';
import { NavLink } from 'react-router-dom';
import { FiDownload, FiTrendingUp } from 'react-icons/fi';
import { useHospital } from '../state/context';
import { statuses } from '../data/constants';
import { inBranch } from '../data/domain';
import { report } from '../data/reports';
import { dateKey, relativeDate, money } from '../helpers/FormatHelpers';
import { Empty } from '../components/Empty';
import { Field } from '../components/Field';
import { PageTitle } from '../components/PageTitle';
import { Select } from '../components/Select';
import { Stat } from '../components/Stat';
import TrendChart from '../components/TrendChart';
import { ReportTable } from './ReportTable';

function exportCsv(filename, headers, rows) {
  const cell = (value) => `"${String(value ?? '').replaceAll('"', '""')}"`;
  const csv = '\uFEFF' + [headers, ...rows].map((row) => row.map(cell).join(',')).join('\r\n');
  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

function revenueTrend(payments, adjustments, group) {
  const totals = new Map();
  for (const row of [...payments, ...adjustments]) {
    const date = String(row.date || '').slice(0, group === 'month' ? 7 : 10);
    if (!date) continue;
    const amount = Number(row.amount || 0) * (row.kind === 'refund' ? -1 : 1);
    totals.set(date, (totals.get(date) || 0) + amount);
  }
  return [...totals.entries()]
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([date, amount]) => ({ date, amount }));
}

export default function AdminDashboard({ kind }) {
  const { db, user } = useHospital();
  const finance = kind === 'revenue';
  const [filter, setFilter] = useState({
    from: relativeDate(-29),
    to: dateKey(),
    branchId: user.branchId || '',
    departmentId: '',
    doctorId: '',
    status: '',
    group: 'day',
  });
  const set = (key, value) =>
    setFilter((old) => ({
      ...old,
      [key]: value,
      ...(key === 'branchId' ? { departmentId: '', doctorId: '' } : {}),
      ...(key === 'departmentId' ? { doctorId: '' } : {}),
    }));
  const valid = !!filter.from && !!filter.to && filter.from <= filter.to;
  const data = useMemo(
    () => (valid ? report(db, user, { ...filter, status: finance ? '' : filter.status }) : null),
    [db, user, filter, finance, valid],
  );
  const name = (collection, id) =>
    db[collection].find((row) => row.id === id)?.name || id || 'Chưa phân công';
  const trend = useMemo(
    () => (data ? revenueTrend(data.payments, data.adjustments, filter.group) : []),
    [data, filter.group],
  );
  const branches = useMemo(() => {
    if (!data) return [];
    const rows = new Map();
    for (const payment of data.payments) {
      const item = rows.get(payment.branchId) || { id: payment.branchId, count: 0, amount: 0 };
      item.count += 1;
      item.amount += Number(payment.amount || 0);
      rows.set(payment.branchId, item);
    }
    for (const adjustment of data.adjustments) {
      const item = rows.get(adjustment.branchId) || {
        id: adjustment.branchId,
        count: 0,
        amount: 0,
      };
      item.amount += Number(adjustment.amount || 0) * (adjustment.kind === 'refund' ? -1 : 1);
      rows.set(adjustment.branchId, item);
    }
    return [...rows.values()].sort((a, b) => b.amount - a.amount);
  }, [data]);
  const receiptRows =
    data?.payments.map((p) => [
      p.date,
      p.id,
      name('branches', p.branchId),
      p.appointmentId,
      money(p.amount),
    ]) || [];
  const appointmentRows =
    data?.appointments.map((a) => [
      a.date,
      a.time || '—',
      a.id,
      a.patientName,
      name('branches', a.branchId),
      name('doctors', a.doctorId),
      statuses[a.status] || a.status,
    ]) || [];

  return (
    <div className="space-y-6">
      <PageTitle
        title={finance ? 'Thống kê doanh thu' : 'Thống kê lịch hẹn'}
        description={
          user.role === 'superAdmin'
            ? 'Góc nhìn toàn hệ thống, chi tiết theo từng cơ sở.'
            : name('branches', user.branchId)
        }
      />
      <nav
        className="grid grid-cols-2 gap-2 rounded-2xl border border-slate-200 bg-slate-100 p-1.5 sm:inline-grid sm:min-w-96"
        aria-label="Loại thống kê"
      >
        {[
          ['/quan-tri', 'Lịch hẹn'],
          ['/quan-tri/doanh-thu', 'Doanh thu'],
        ].map(([url, label]) => (
          <NavLink
            key={url}
            to={url}
            end
            className={({ isActive }) =>
              `flex min-h-11 items-center justify-center rounded-xl px-3 text-sm font-bold transition ${isActive ? 'bg-white text-sky-800 shadow-sm' : 'text-slate-600 hover:text-sky-700'}`
            }
          >
            {label}
          </NavLink>
        ))}
      </nav>
      <section
        className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6"
        aria-label="Bộ lọc thống kê"
      >
        <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="font-bold text-slate-900">Bộ lọc</h2>
            <p className="text-sm text-slate-500">
              {finance ? 'Tính theo ngày giao dịch thực tế.' : 'Tính theo ngày khám.'}
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            {[
              ['7 ngày', relativeDate(-6)],
              ['30 ngày', relativeDate(-29)],
              ['Tháng này', `${dateKey().slice(0, 8)}01`],
              ['12 tháng', relativeDate(-365)],
            ].map(([label, from]) => (
              <button
                key={label}
                type="button"
                onClick={() => setFilter((old) => ({ ...old, from, to: dateKey() }))}
                aria-pressed={filter.from === from && filter.to === dateKey()}
                className={`min-h-9 rounded-full border px-3 text-xs font-bold transition focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-600 ${
                  filter.from === from && filter.to === dateKey()
                    ? 'border-sky-600 bg-sky-50 text-sky-800'
                    : 'border-slate-200 bg-white text-slate-600 hover:border-sky-400 hover:bg-sky-50'
                }`}
              >
                {label}
              </button>
            ))}
          </div>
        </div>
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <Field label="Từ ngày">
            <input type="date" value={filter.from} onChange={(e) => set('from', e.target.value)} />
          </Field>
          <Field label="Đến ngày">
            <input type="date" value={filter.to} onChange={(e) => set('to', e.target.value)} />
          </Field>
          <Select
            label="Cơ sở"
            value={filter.branchId}
            onChange={(v) => set('branchId', v)}
            options={db.branches.filter((b) => inBranch(user, b.id))}
            disabled={user.role !== 'superAdmin'}
            placeholder="Toàn hệ thống"
          />
          <Select
            label="Khoa / phòng"
            value={filter.departmentId}
            onChange={(v) => set('departmentId', v)}
            options={db.departments.filter(
              (d) =>
                inBranch(user, d.branchId) && (!filter.branchId || d.branchId === filter.branchId),
            )}
            placeholder="Tất cả khoa/phòng"
          />
          <Select
            label="Bác sĩ"
            value={filter.doctorId}
            onChange={(v) => set('doctorId', v)}
            options={db.doctors.filter(
              (d) =>
                inBranch(user, d.branchId) &&
                (!filter.branchId || d.branchId === filter.branchId) &&
                (!filter.departmentId || d.departmentId === filter.departmentId),
            )}
            placeholder="Tất cả bác sĩ"
          />
          {!finance && (
            <Select
              label="Trạng thái"
              value={filter.status}
              onChange={(v) => set('status', v)}
              options={Object.entries(statuses).map(([id, label]) => ({ id, name: label }))}
              placeholder="Tất cả trạng thái"
            />
          )}
          <Select
            label="Nhóm biểu đồ"
            value={filter.group}
            onChange={(v) => set('group', v)}
            options={[
              { id: 'day', name: 'Theo ngày' },
              { id: 'month', name: 'Theo tháng' },
            ]}
            required
          />
        </div>
      </section>
      {!valid ? (
        <p className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.
        </p>
      ) : finance ? (
        <>
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <Stat
              label="Doanh thu đã ghi nhận"
              value={money(data.revenue)}
              note="Theo ngày giao dịch"
            />
            <Stat label="Số khoản thu" value={data.payments.length} note="Giao dịch trong kỳ" />
            <Stat
              label="Trung bình mỗi khoản"
              value={money(data.payments.length ? data.revenue / data.payments.length : 0)}
              note="Doanh thu / số khoản thu"
            />
            <Stat label="Cơ sở có khoản thu" value={branches.length} note="Trong phạm vi đã lọc" />
          </div>
          <section className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6">
            <h2 className="mb-1 flex items-center gap-2 text-xl font-bold text-slate-900">
              <FiTrendingUp className="text-emerald-600" /> Xu hướng doanh thu
            </h2>
            <p className="mb-5 text-sm text-slate-500">
              Chỉ cộng khoản thu đã ghi nhận, không lấy giá niêm yết của lịch hẹn.
            </p>
            {trend.length ? (
              <TrendChart
                rows={trend}
                type={filter.group === 'day' ? 'line' : 'bar'}
                valueKey="amount"
                label="Doanh thu"
                color="#059669"
                currency
              />
            ) : (
              <Empty />
            )}
            <details className="mt-4 text-sm">
              <summary className="cursor-pointer font-semibold">Xem số liệu biểu đồ</summary>
              <ReportTable
                title="Doanh thu theo kỳ"
                headers={['Kỳ', 'Doanh thu']}
                rows={trend.map((r) => [r.date, money(r.amount)])}
              />
            </details>
          </section>
          <div className="grid gap-6 2xl:grid-cols-2">
            <ReportTable
              title="Doanh thu theo cơ sở"
              headers={['Cơ sở', 'Khoản thu', 'Tổng thu']}
              rows={branches.map((r) => [name('branches', r.id), r.count, money(r.amount)])}
            />
            <ReportTable
              title="Bác sĩ và khoản thu liên quan"
              headers={['Bác sĩ', 'Cơ sở', 'Lịch', 'Đã thu']}
              rows={[...data.staff]
                .sort((a, b) => b.paid - a.paid)
                .map((r) => [r.name, name('branches', r.branchId), r.appointments, money(r.paid)])}
            />
          </div>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h2 className="text-xl font-bold">Chi tiết khoản thu</h2>
            <button
              type="button"
              disabled={!receiptRows.length}
              onClick={() =>
                exportCsv(
                  'doanh-thu.csv',
                  ['Ngày thu', 'Mã phiếu', 'Cơ sở', 'Mã lịch', 'Số tiền'],
                  receiptRows,
                )
              }
              className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 text-sm font-bold text-slate-800 transition hover:border-sky-400 hover:bg-sky-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-600 disabled:pointer-events-none disabled:opacity-50"
            >
              <FiDownload /> Xuất CSV
            </button>
          </div>
          <ReportTable
            title="Khoản thu theo ngày giao dịch"
            headers={['Ngày thu', 'Mã phiếu', 'Cơ sở', 'Mã lịch', 'Số tiền']}
            rows={receiptRows}
          />
        </>
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <Stat label="Tổng lịch hẹn" value={data.appointments.length} note="Theo ngày khám" />
            <Stat
              label="Bệnh nhân duy nhất"
              value={data.patients.length}
              note="Trong phạm vi đã lọc"
            />
            <Stat
              label="Đã xác nhận / hoàn tất"
              value={
                data.appointments.filter((a) => ['confirmed', 'completed'].includes(a.status))
                  .length
              }
              note="Lịch có thể phục vụ"
            />
            <Stat
              label="Chờ xử lý"
              value={data.breakdown.pending + data.breakdown.awaiting_payment}
              note="Chờ duyệt hoặc thanh toán"
            />
          </div>
          <section className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6">
            <h2 className="mb-1 text-xl font-bold">Xu hướng lịch hẹn</h2>
            <p className="mb-5 text-sm text-slate-500">
              Số lịch theo ngày khám trong phạm vi bộ lọc.
            </p>
            {data.trend.length ? (
              <TrendChart rows={data.trend} type={filter.group === 'day' ? 'line' : 'bar'} />
            ) : (
              <Empty />
            )}
          </section>
          <div className="grid gap-6 2xl:grid-cols-2">
            <ReportTable
              title="Trạng thái lịch hẹn"
              headers={['Trạng thái', 'Số lượng', 'Tỷ lệ']}
              rows={Object.entries(data.breakdown).map(([s, count]) => [
                statuses[s] || s,
                count,
                data.appointments.length
                  ? `${((count / data.appointments.length) * 100).toFixed(1)}%`
                  : '0%',
              ])}
            />
            <ReportTable
              title="Hoạt động bác sĩ"
              headers={['Bác sĩ', 'Cơ sở', 'Lịch', 'Hoàn tất', 'Từ chối']}
              rows={data.staff.map((r) => [
                r.name,
                name('branches', r.branchId),
                r.appointments,
                r.completed,
                r.rejected,
              ])}
            />
          </div>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h2 className="text-xl font-bold">Chi tiết lịch hẹn</h2>
            <button
              type="button"
              disabled={!appointmentRows.length}
              onClick={() =>
                exportCsv(
                  'lich-hen.csv',
                  ['Ngày', 'Giờ', 'Mã lịch', 'Bệnh nhân', 'Cơ sở', 'Bác sĩ', 'Trạng thái'],
                  appointmentRows,
                )
              }
              className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 text-sm font-bold text-slate-800 transition hover:border-sky-400 hover:bg-sky-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-600 disabled:pointer-events-none disabled:opacity-50"
            >
              <FiDownload /> Xuất CSV
            </button>
          </div>
          <ReportTable
            title="Lịch theo ngày khám"
            headers={['Ngày', 'Giờ', 'Mã lịch', 'Bệnh nhân', 'Cơ sở', 'Bác sĩ', 'Trạng thái']}
            rows={appointmentRows}
          />
        </>
      )}
    </div>
  );
}
