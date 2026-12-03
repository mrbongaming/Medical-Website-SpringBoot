import { ServiceEditor } from '../components/ServiceEditor';
import { useEffect, useRef, useState } from 'react';
import { Link, useBlocker, useNavigate } from 'react-router-dom';
import { FiArrowLeft } from 'react-icons/fi';
import { useHospital } from '../state/context';
import { accessibleRecords } from '../data/domain';
import { Alert } from '../components/Alert';
import { Badge } from '../components/Badge';
import { Field } from '../components/Field';
import { Modal } from '../components/Modal';
import { PageTitle } from '../components/PageTitle';
import { PrescriptionEditor } from '../components/PrescriptionEditor';
import { RecordSections } from './RecordSections';
import { formatDate, name } from '../helpers/ClinicalHelpers';

export function RecordEditor({ appointment }) {
  const { db, user, dispatch } = useHospital();
  const navigate = useNavigate();
  const record = db.records.find((r) => r.appointmentId === appointment.id);
  const [services, setServices] = useState(() =>
    (appointment.billing?.items || [])
      .filter((item) => item.serviceId !== 'consultation' && !item.packageServiceId)
      .map((i) => ({ serviceId: i.serviceId, quantity: i.quantity })),
  );
  const [serviceReason, setServiceReason] = useState(appointment.billing?.serviceReason || '');
  const [prescription, setPrescription] = useState(() =>
    (record?.prescription || []).map((item) => ({
      medicineId: item.medicineId,
      quantity: item.quantity,
      dosage: item.dosage,
      route: item.route,
      frequency: item.frequency,
      duration: item.duration,
      instructions: item.instructions || '',
    })),
  );
  const [purchaseChoice, setPurchaseChoice] = useState(record?.purchaseChoice || 'undecided');
  const [dirty, setDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [selectedHistory, setSelectedHistory] = useState(null);
  const allowNavigation = useRef(false);
  const submitting = useRef(false);
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      dirty &&
      !allowNavigation.current &&
      currentLocation.pathname + currentLocation.search !==
        nextLocation.pathname + nextLocation.search,
  );
  useEffect(() => {
    if (!dirty) return;
    const warn = (e) => {
      e.preventDefault();
      e.returnValue = '';
    };
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);
  const history = accessibleRecords(db, user)
    .filter((r) => r.patientId === appointment.patientId && r.id !== record?.id)
    .sort((a, b) => b.date.localeCompare(a.date));
  async function submit(e) {
    e.preventDefault();
    if (submitting.current) return;
    submitting.current = true;
    setSaving(true);
    try {
      const finalized = e.nativeEvent.submitter?.value === 'complete';
      allowNavigation.current = finalized;
      const result = await dispatch('record', {
        ...Object.fromEntries(new FormData(e.currentTarget)),
        appointmentId: appointment.id,
        finalized,
        services,
        serviceReason,
        prescription,
        purchaseChoice,
      });
      setDirty(false);
      setError('');
      setSuccess(
        result?.refreshFailed
          ? 'Đã lưu hồ sơ, nhưng chưa tải lại được dữ liệu. Hãy tải lại trang để xem cập nhật.'
          : finalized
            ? 'Đã hoàn tất hồ sơ.'
            : 'Đã lưu bản nháp.',
      );
      if (finalized && !result?.refreshFailed)
        navigate('/bac-si-lam-viec/ho-so?patientId=' + appointment.patientId);
    } catch (e) {
      allowNavigation.current = false;
      setError(e.message);
    } finally {
      submitting.current = false;
      setSaving(false);
    }
  }
  return (
    <>
      <Link
        data-testid="back-link"
        className="mb-5 inline-flex items-center gap-2 font-semibold text-sky-700"
        to="/bac-si-lam-viec"
      >
        <FiArrowLeft /> Lịch khám
      </Link>
      <PageTitle
        title={'Khám bệnh · ' + appointment.patientName}
        description={
          formatDate(appointment.date) + ' · ' + appointment.time + ' · ' + appointment.serviceName
        }
      />
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4 rounded-2xl bg-brand-900 p-5 text-white [&_small]:block [&_small]:text-sky-200">
        <span>
          <strong>{appointment.patientName}</strong>
          <small>{appointment.phone}</small>
        </span>
        <span>
          {name(db, 'branches', appointment.branchId)}
          <small>Mã lịch: {appointment.id}</small>
        </span>
        <Badge status="confirmed" />
      </div>
      <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_24rem]">
        <section className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6 [&>h2]:mb-4 [&>h2]:text-xl [&>h2]:font-bold [&>h2]:text-brand-900">
          <h2>Ghi kết quả khám</h2>
          <form
            onSubmit={submit}
            onChange={() => {
              setDirty(true);
              setSuccess('');
            }}
          >
            <Field label="Triệu chứng">
              <textarea name="symptoms" defaultValue={record?.symptoms} rows={3} />
            </Field>
            <Field label="Chẩn đoán">
              <textarea name="diagnosis" defaultValue={record?.diagnosis} rows={3} />
            </Field>
            <Field label="Ghi chú / hướng dẫn">
              <textarea name="notes" defaultValue={record?.notes} rows={4} />
            </Field>
            <Field label="Ngày tái khám (nếu có)">
              <input
                type="date"
                name="followUp"
                defaultValue={record?.followUp}
                min={appointment.date}
              />
            </Field>
            {appointment.source !== 'backend' && (
              <ServiceEditor
                savedItems={appointment.billing.items}
                catalog={db.serviceCatalog}
                value={services}
                onChange={setServices}
                reason={serviceReason}
                onReason={setServiceReason}
              />
            )}
            {appointment.source !== 'backend' && (
              <PrescriptionEditor
                db={db}
                branchId={appointment.branchId}
                value={prescription}
                onChange={(value) => {
                  setPrescription(value);
                  setDirty(true);
                  setSuccess('');
                }}
              />
            )}
            {appointment.source !== 'backend' && !!prescription.length && (
              <Field label="Nơi dự kiến mua thuốc">
                <select
                  value={purchaseChoice}
                  onChange={(event) => {
                    setPurchaseChoice(event.target.value);
                    setDirty(true);
                  }}
                >
                  <option value="undecided">Bệnh nhân quyết định sau</option>
                  <option value="hospital">Mua tại bệnh viện</option>
                  <option value="outside">Mua bên ngoài</option>
                </select>
              </Field>
            )}
            <p className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
              Hoàn tất sẽ chuyển kết quả sang chỉ đọc và hiển thị cho bệnh nhân.
            </p>
            {!appointment.billing.legacy && !appointment.billing.receivedAt && (
              <p className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
                Chờ nhân viên xác nhận tiếp nhận. Bạn có thể lưu nháp; chỉ hoàn tất khám sau khi
                bệnh nhân đã được tiếp nhận.
              </p>
            )}
            <Alert error={error} success={success} />
            <div className="mt-6 flex flex-wrap items-center gap-3">
              <button
                type="submit"
                className="inline-flex min-h-11 items-center justify-center rounded-lg border border-slate-300 bg-white px-5 py-2.5 font-semibold text-sky-800 hover:bg-sky-50"
                value="draft"
                disabled={saving}
              >
                {saving ? 'Đang lưu…' : 'Lưu nháp'}
              </button>
              <button
                type="submit"
                className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-sky-600 px-5 py-2.5 font-semibold text-white shadow-sm transition hover:bg-sky-700 disabled:pointer-events-none disabled:opacity-50"
                value="complete"
                disabled={saving}
              >
                {saving ? 'Đang lưu…' : 'Hoàn tất buổi khám'}
              </button>
              {dirty && <span className="text-slate-500">Có thay đổi chưa lưu</span>}
            </div>
          </form>
        </section>
        <aside className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6 [&>h2]:mb-4 [&>h2]:text-xl [&>h2]:font-bold [&>h2]:text-brand-900 space-y-4">
          <h2>Lịch sử liên quan</h2>
          <p>Các bệnh án đã hoàn tất trong toàn hệ thống của bệnh nhân được phân công.</p>
          {history.length ? (
            history.map((r) => (
              <button
                type="button"
                className="grid w-full gap-3 rounded-xl text-left hover:ring-2 hover:ring-sky-200 sm:grid-cols-2 [&>*]:rounded-xl [&>*]:bg-slate-50 [&>*]:p-3"
                key={r.id}
                onClick={() => setSelectedHistory(r)}
              >
                <small>{formatDate(r.date)}</small>
                <strong>{r.diagnosis || 'Bản nháp'}</strong>
                <span>{name(db, 'doctors', r.doctorId)}</span>
              </button>
            ))
          ) : (
            <p>Chưa có lần khám trước.</p>
          )}
        </aside>
      </div>
      {blocker.state === 'blocked' && (
        <Modal title="Bạn có thay đổi chưa lưu" close={() => blocker.reset()}>
          <p>Rời trang sẽ bỏ những thay đổi chưa được lưu vào bản nháp.</p>
          <div className="flex flex-wrap items-center gap-3">
            <button
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-sky-600 px-5 py-2.5 font-semibold text-white shadow-sm transition hover:bg-sky-700 disabled:pointer-events-none disabled:opacity-50 border border-sky-200 bg-white text-sky-700 shadow-none hover:border-sky-300 hover:bg-sky-50"
              onClick={() => blocker.reset()}
            >
              Tiếp tục chỉnh sửa
            </button>
            <button
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-sky-600 px-5 py-2.5 font-semibold text-white shadow-sm transition hover:bg-sky-700 disabled:pointer-events-none disabled:opacity-50 bg-red-600 text-white hover:bg-red-700"
              onClick={() => {
                setDirty(false);
                blocker.proceed();
              }}
            >
              Rời trang
            </button>
          </div>
        </Modal>
      )}
      {selectedHistory && (
        <Modal
          wide
          title={`Bệnh án ngày ${formatDate(selectedHistory.date)}`}
          close={() => setSelectedHistory(null)}
        >
          <RecordSections record={selectedHistory} />
        </Modal>
      )}
    </>
  );
}
