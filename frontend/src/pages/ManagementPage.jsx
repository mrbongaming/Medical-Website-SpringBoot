import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useHospital } from '../state/context';
import { inBranch, normalize } from '../data/domain';
import { money } from '../helpers/FormatHelpers';
import { Alert } from '../components/Alert';
import { Button } from '../components/Button';
import { Field } from '../components/Field';
import { Modal } from '../components/Modal';
import { PageTitle } from '../components/PageTitle';
import { Select } from '../components/Select';
import { Table } from '../components/Table';
import { titles } from '../helpers/ManagementHelpers';
import { EntityEditor } from './EntityEditor';
import { BranchEditor } from './BranchEditor';

export function ManagementPage({ entity }) {
  const { db, user, dispatch } = useHospital();
  const [params] = useSearchParams();
  const [query, setQuery] = useState('');
  const [branchId, setBranchId] = useState(() => params.get('branchId') || '');
  const [activeState, setActiveState] = useState('');
  const [editing, setEditing] = useState(null);
  const [deleting, setDeleting] = useState(null);
  const [removing, setRemoving] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [createdBranchId, setCreatedBranchId] = useState('');
  const rows = db[entity]
    .filter(
      (r) =>
        (entity !== 'users' ||
          (user.role === 'superAdmin'
            ? ['branchAdmin', 'staff'].includes(r.role)
            : r.role === 'staff')) &&
        (entity === 'branches'
          ? inBranch(user, r.id)
          : !r.branchId || inBranch(user, r.branchId)) &&
        (!branchId ||
          (entity === 'branches'
            ? r.id === branchId
            : r.branchId === branchId || r.branchIds?.includes(branchId))) &&
        (!activeState || (activeState === 'active' ? r.active !== false : r.active === false)) &&
        normalize(
          (r.name || db.doctors.find((d) => d.id === r.doctorId)?.name || '') +
            ' ' +
            (r.code || ''),
        ).includes(normalize(query)),
    )
    .sort((a, b) => (a.name || a.id).localeCompare(b.name || b.id));
  async function remove() {
    if (!deleting || removing) return;
    setRemoving(true);
    try {
      await dispatch('remove', { entity, id: deleting.id });
      setDeleting(null);
      setError('');
      setSuccess(
        entity === 'users' ? 'Đã ngừng hoạt động tài khoản.' : 'Đã xóa dữ liệu chưa có liên kết.',
      );
    } catch (e) {
      setError(e.message);
    } finally {
      setRemoving(false);
    }
  }
  return (
    <>
      <PageTitle
        title={titles[entity]}
        description="Thông tin thống nhất theo cơ sở và phạm vi quản lý."
      >
        {!(entity === 'branches' && user.role !== 'superAdmin') && (
          <Button
            onClick={() => {
              setSuccess('');
              setCreatedBranchId('');
              setEditing({
                ...(entity === 'branches'
                  ? {}
                  : {
                      branchId: user.branchId || branchId || db.branches.find((b) => b.active)?.id,
                    }),
                active: true,
                role:
                  entity === 'users'
                    ? user.role === 'superAdmin'
                      ? 'branchAdmin'
                      : 'staff'
                    : undefined,
              });
            }}
          >
            + Thêm mới
          </Button>
        )}
      </PageTitle>
      <div className="mb-5 grid gap-4 rounded-xl border border-slate-200 bg-white p-4 sm:grid-cols-2 lg:grid-cols-4">
        <Field label="Tìm kiếm">
          <input
            placeholder="Tên hoặc mã…"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
        </Field>
        {user.role === 'superAdmin' && entity !== 'specialties' && (
          <Select
            label="Cơ sở"
            value={branchId}
            onChange={setBranchId}
            options={db.branches}
            placeholder="Tất cả cơ sở"
          />
        )}
        <Select
          label="Trạng thái"
          value={activeState}
          onChange={setActiveState}
          options={[
            { id: 'active', name: 'Đang hoạt động' },
            { id: 'inactive', name: 'Ngừng hoạt động' },
          ]}
          placeholder="Tất cả trạng thái"
        />
        {(query || branchId || activeState) && (
          <Button
            variant="secondary"
            className="w-full lg:w-auto"
            onClick={() => {
              setQuery('');
              setBranchId('');
              setActiveState('');
            }}
          >
            Xóa bộ lọc
          </Button>
        )}
      </div>
      <Alert success={success} />
      {createdBranchId && (
        <section
          className="mb-5 rounded-xl border border-emerald-200 bg-emerald-50 p-4"
          aria-label="Bước cấu hình tiếp theo"
        >
          <h2 className="font-bold text-emerald-950">Tiếp tục cấu hình cơ sở vừa tạo</h2>
          <p className="mt-1 text-sm text-emerald-900">
            Thêm các dữ liệu cần thiết trước khi mở lịch đặt khám tại cơ sở này.
          </p>
          <div className="mt-3 flex flex-wrap gap-2 [&_a]:rounded-lg [&_a]:border [&_a]:border-emerald-300 [&_a]:bg-white [&_a]:px-3 [&_a]:py-2 [&_a]:text-sm [&_a]:font-semibold [&_a]:text-emerald-900 hover:[&_a]:bg-emerald-100">
            <Link to={`/quan-tri/khoa-phong?branchId=${createdBranchId}`}>Thêm khoa/phòng</Link>
            <Link to={`/quan-tri/nhan-vien?branchId=${createdBranchId}`}>Tạo admin cơ sở</Link>
            <Link to={`/quan-tri/bac-si?branchId=${createdBranchId}`}>Thêm bác sĩ</Link>
            <Link to={`/quan-tri/lich-lam-viec?branchId=${createdBranchId}`}>
              Tạo lịch làm việc
            </Link>
            <Link to={`/quan-tri/kho-thuoc?branchId=${createdBranchId}`}>Cấu hình kho thuốc</Link>
            <Link to={`/quan-tri/bao-hiem?branchId=${createdBranchId}`}>Cấu hình BHYT</Link>
          </div>
        </section>
      )}
      <Table
        headers={['Thông tin', 'Chi tiết', 'Trạng thái', 'Thao tác']}
        empty={!rows.length}
        paginationKey={`${query}|${branchId}|${activeState}`}
      >
        {rows.map((row) => (
          <tr key={row.id}>
            <td className="min-w-52">
              <strong className="block text-slate-950">
                {row.name || db.doctors.find((d) => d.id === row.doctorId)?.name}
              </strong>
              <small className="mt-1 block text-slate-500">{row.code || row.id}</small>
            </td>
            <td className="min-w-72">
              {row.branchId && (
                <span className="block font-medium text-slate-800">
                  {db.branches.find((b) => b.id === row.branchId)?.name}
                </span>
              )}
              {row.specialtyId && (
                <small className="mt-1 block text-slate-500">
                  {db.specialties.find((s) => s.id === row.specialtyId)?.name}
                </small>
              )}
              {entity === 'branches' && (
                <>
                  <span className="block leading-6">{row.address}</span>
                  <small className="mt-1 block text-slate-500">
                    {row.hours} · {row.phone}
                  </small>
                </>
              )}
              {row.price && <small className="mt-1 block text-slate-500">{money(row.price)}</small>}
              {entity === 'schedules' && (
                <small className="mt-1 block text-slate-500">
                  {row.weekdays.map((day) => (day === 7 ? 'CN' : `T${day + 1}`)).join(', ')} ·{' '}
                  {row.startTime}–{row.endTime} · {row.slotMinutes} phút/lượt
                </small>
              )}
              {entity === 'users' && (
                <small className="mt-1 block text-slate-500">
                  {row.email} · {row.phone}
                </small>
              )}
              {row.branchIds && (
                <small className="mt-1 block text-slate-500">
                  {db.branches
                    .filter((b) => row.branchIds.includes(b.id))
                    .map((b) => b.name)
                    .join(', ')}
                </small>
              )}
            </td>
            <td>
              <span
                className={`inline-flex items-center rounded-full px-2.5 py-1 text-xs font-bold ${row.active === false ? 'bg-slate-200 text-slate-700' : 'bg-emerald-100 text-emerald-800'}`}
              >
                {row.active === false ? 'Ngừng hoạt động' : 'Hoạt động'}
              </span>
            </td>
            <td className="min-w-64">
              <div className="flex flex-wrap items-center gap-2">
                <Button
                  size="sm"
                  variant="secondary"
                  className="whitespace-nowrap"
                  aria-label={`Sửa ${row.name || row.code || row.id}`}
                  onClick={() => {
                    setSuccess('');
                    setEditing(row);
                  }}
                >
                  Sửa
                </Button>
                {!(entity === 'branches' && user.role !== 'superAdmin') &&
                  !(entity === 'users' && row.active === false) && (
                    <Button
                      size="sm"
                      variant="outlineDanger"
                      className="whitespace-nowrap"
                      aria-label={`${entity === 'users' ? 'Ngừng hoạt động' : 'Xóa'} ${row.name || row.code || row.id}`}
                      onClick={() => {
                        setDeleting(row);
                        setError('');
                      }}
                    >
                      {entity === 'users' ? 'Ngừng hoạt động' : 'Xóa'}
                    </Button>
                  )}
              </div>
            </td>
          </tr>
        ))}
      </Table>
      {editing &&
        (entity === 'branches' ? (
          <BranchEditor
            initial={editing}
            close={() => setEditing(null)}
            saved={({ id, created, keepOpen }) => {
              if (!keepOpen) setEditing(null);
              setSuccess(created ? 'Đã thêm cơ sở mới.' : 'Đã lưu thay đổi.');
              setCreatedBranchId(created ? id : '');
            }}
          />
        ) : (
          <EntityEditor
            entity={entity}
            initial={editing}
            close={() => setEditing(null)}
            saved={() => {
              setEditing(null);
              setSuccess('Đã lưu thay đổi.');
            }}
          />
        ))}
      {deleting && (
        <Modal
          title={entity === 'users' ? 'Ngừng hoạt động tài khoản' : 'Xóa dữ liệu'}
          close={() => {
            if (!removing) setDeleting(null);
          }}
        >
          <p>
            {entity === 'users'
              ? `Ngừng hoạt động tài khoản ${deleting.name || deleting.id}? Người này sẽ không đăng nhập được nữa.`
              : `Xóa ${deleting.name || deleting.id}? Dữ liệu đã có liên kết sẽ không được xóa; hãy ngừng hoạt động trong biểu mẫu sửa.`}
          </p>
          <Alert error={error} />
          <Button variant="danger" disabled={removing} onClick={remove}>
            {removing ? 'Đang xử lý…' : entity === 'users' ? 'Xác nhận ngừng' : 'Xác nhận xóa'}
          </Button>
        </Modal>
      )}
    </>
  );
}
