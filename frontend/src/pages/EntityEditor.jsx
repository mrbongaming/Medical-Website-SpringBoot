import { useState } from 'react';
import { useHospital } from '../state/context';
import { inBranch } from '../data/domain';
import { Alert } from '../components/Alert';
import { Field } from '../components/Field';
import { Modal } from '../components/Modal';
import { Select } from '../components/Select';
import { titles } from '../helpers/ManagementHelpers';

export function EntityEditor({ entity, initial, close, saved }) {
  const { db, user, dispatch } = useHospital();
  const [row, setRow] = useState({
    ...initial,
    ...(entity === 'doctors' && !initial.id && user.role === 'branchAdmin'
      ? { price: 200000 }
      : {}),
    ...(entity === 'schedules'
      ? {
          weekdays: initial.weekdays || [1, 2, 3, 4, 5],
          startTime: initial.startTime || '07:30',
          endTime: initial.endTime || '11:30',
          slotMinutes: initial.slotMinutes || 30,
        }
      : {}),
    consultationLanguagesText: initial.consultationLanguages?.join(', ') || '',
    patientGroupsText: initial.patientGroups?.join(', ') || '',
    focusAreasText: initial.focusAreas?.join(', ') || '',
    certificationsText: initial.certifications?.join(', ') || '',
    membershipsText: initial.memberships?.join(', ') || '',
  });
  const [error, setError] = useState('');
  const placeholders = {
    name: 'Nhập tên hiển thị',
    phone: 'VD: 0901234567',
    price: 'VD: 200000',
    experience: 'VD: 8',
    qualification: 'VD: Bác sĩ chuyên khoa II',
    currentPosition: 'VD: Trưởng khoa',
    expertise: 'Nhập chuyên môn chính',
    contactPhone: 'VD: 0901234567',
    image: 'VD: /images/doctor-female.jpg',
  };
  const change = (key, value) =>
    setRow((r) => ({
      ...r,
      [key]: value,
      ...(key === 'branchId' ? { doctorId: '', departmentId: '' } : {}),
    }));
  function input(key, label, type = 'text', required = true, disabled = false) {
    return (
      <Field key={key} label={label} required={required} optional={!required}>
        <input
          type={type}
          value={row[key] ?? ''}
          onChange={(e) => change(key, e.target.value)}
          required={required}
          disabled={disabled}
          min={type === 'number' ? 0 : undefined}
          placeholder={placeholders[key] || `Nhập ${label.toLowerCase()}`}
        />
      </Field>
    );
  }
  async function submit(e) {
    e.preventDefault();
    const values = { ...row };
    delete values.consultationLanguagesText;
    delete values.patientGroupsText;
    delete values.focusAreasText;
    delete values.certificationsText;
    delete values.membershipsText;
    const list = (value) =>
      (value || '')
        .split(',')
        .map((item) => item.trim())
        .filter(Boolean);
    if (entity === 'doctors') {
      values.consultationLanguages = list(row.consultationLanguagesText);
      values.patientGroups = list(row.patientGroupsText);
      values.focusAreas = list(row.focusAreasText);
      values.certifications = list(row.certificationsText);
      values.memberships = list(row.membershipsText);
    }
    try {
      await dispatch('save', { entity, id: initial.id, values });
      saved();
    } catch (e) {
      setError(e.message);
    }
  }
  return (
    <Modal
      title={(initial.id ? 'Cập nhật ' : 'Thêm ') + titles[entity].toLowerCase()}
      close={close}
      wide={entity === 'doctors'}
    >
      <form onSubmit={submit}>
        <div className="grid gap-4 md:grid-cols-2">
          {entity !== 'schedules' && input('name', 'Tên')}
          {['departments', 'doctors', 'schedules', 'users'].includes(entity) && (
            <Select
              label="Cơ sở"
              value={row.branchId}
              onChange={(v) => change('branchId', v)}
              options={db.branches.filter((b) => b.active && inBranch(user, b.id))}
              required
              disabled={!!initial.id || user.role !== 'superAdmin'}
            />
          )}
          {['departments', 'packages'].includes(entity) && (
            <Select
              label="Chuyên khoa"
              value={row.specialtyId}
              onChange={(v) => change('specialtyId', v)}
              options={db.specialties.filter((s) => s.active)}
              required
            />
          )}
          {entity === 'doctors' && (
            <>
              <Select
                label="Khoa / phòng"
                value={row.departmentId}
                onChange={(v) => change('departmentId', v)}
                options={db.departments.filter((d) => d.active && d.branchId === row.branchId)}
                required
              />
              {input(
                'price',
                'Phí khám tham khảo (VND)',
                'number',
                true,
                user.role !== 'superAdmin',
              )}
              {input('experience', 'Năm kinh nghiệm', 'number', false)}
              {input('qualification', 'Học vị / chức danh', 'text', false)}
              {input('currentPosition', 'Chức vụ hiện tại', 'text', false)}
              {input('expertise', 'Chuyên môn', 'text', false)}
              {input('contactPhone', 'Số liên hệ đặt khám', 'tel', false)}
              {input('image', 'Đường dẫn ảnh minh họa', 'text', false)}
              <Field label="Giới thiệu" wide>
                <textarea value={row.bio || ''} onChange={(e) => change('bio', e.target.value)} />
              </Field>
              <Field label="Ngôn ngữ tư vấn (cách nhau bằng dấu phẩy)" wide>
                <input
                  value={row.consultationLanguagesText}
                  onChange={(e) => change('consultationLanguagesText', e.target.value)}
                />
              </Field>
              <Field label="Nhóm tuổi tiếp nhận (cách nhau bằng dấu phẩy)" wide>
                <input
                  value={row.patientGroupsText}
                  onChange={(e) => change('patientGroupsText', e.target.value)}
                />
              </Field>
              <Field label="Lĩnh vực khám chuyên sâu (cách nhau bằng dấu phẩy)" wide>
                <textarea
                  value={row.focusAreasText}
                  onChange={(e) => change('focusAreasText', e.target.value)}
                />
              </Field>
              <Field label="Chứng chỉ chuyên môn (cách nhau bằng dấu phẩy)" wide>
                <textarea
                  value={row.certificationsText}
                  onChange={(e) => change('certificationsText', e.target.value)}
                />
              </Field>
              <Field label="Hội viên chuyên ngành (cách nhau bằng dấu phẩy)" wide>
                <textarea
                  value={row.membershipsText}
                  onChange={(e) => change('membershipsText', e.target.value)}
                />
              </Field>
              <Field label="Đào tạo" wide>
                <textarea
                  value={row.education || ''}
                  onChange={(e) => change('education', e.target.value)}
                />
              </Field>
              <Field label="Quá trình công tác" wide>
                <textarea
                  value={row.career || ''}
                  onChange={(e) => change('career', e.target.value)}
                />
              </Field>
              <Field label="Thành tựu / hoạt động chuyên môn" wide>
                <textarea
                  value={row.achievements || ''}
                  onChange={(e) => change('achievements', e.target.value)}
                />
              </Field>
            </>
          )}
          {entity === 'users' && input('phone', 'Số điện thoại', 'tel')}
          {entity === 'users' && input('email', 'Email đăng nhập', 'email')}
          {entity === 'users' &&
            input(
              'password',
              initial.id ? 'Mật khẩu mới' : 'Mật khẩu ban đầu',
              'password',
              !initial.id,
            )}
          {entity === 'users' && user.role === 'superAdmin' && !initial.id && (
            <Select
              label="Vai trò"
              value={row.role}
              onChange={(value) => change('role', value)}
              options={[
                { id: 'branchAdmin', name: 'Admin cơ sở' },
                { id: 'staff', name: 'Nhân viên tiếp nhận' },
              ]}
              required
            />
          )}
          {entity === 'schedules' && (
            <>
              <Select
                label="Bác sĩ"
                value={row.doctorId}
                onChange={(v) => change('doctorId', v)}
                options={db.doctors.filter((d) => d.active && d.branchId === row.branchId)}
                required
              />
              <Field label="Các thứ áp dụng" wide required>
                <div className="flex flex-wrap gap-3">
                  {['Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'Chủ nhật'].map(
                    (label, index) => {
                      const day = index + 1;
                      return (
                        <label className="flex items-center gap-2" key={day}>
                          <input
                            type="checkbox"
                            checked={row.weekdays.includes(day)}
                            onChange={(event) =>
                              change(
                                'weekdays',
                                event.target.checked
                                  ? [...row.weekdays, day]
                                  : row.weekdays.filter((value) => value !== day),
                              )
                            }
                          />
                          {label}
                        </label>
                      );
                    },
                  )}
                </div>
              </Field>
              {input('startTime', 'Giờ bắt đầu', 'time')}
              {input('endTime', 'Giờ kết thúc', 'time')}
              <Field label="Thời lượng mỗi lượt" required>
                <select
                  value={row.slotMinutes}
                  onChange={(event) => change('slotMinutes', Number(event.target.value))}
                >
                  {[15, 20, 30, 45, 60].map((minutes) => (
                    <option key={minutes} value={minutes}>
                      {minutes} phút
                    </option>
                  ))}
                </select>
              </Field>
              {input('effectiveFrom', 'Áp dụng từ ngày', 'date', false)}
              {input('effectiveTo', 'Kết thúc vào ngày', 'date', false)}
            </>
          )}
          {entity === 'packages' && (
            <>
              {input('price', 'Giá gói (VND)', 'number')}
              <Field label="Nội dung gói">
                <textarea
                  value={row.contents || ''}
                  onChange={(e) => change('contents', e.target.value)}
                  required
                />
              </Field>
              <fieldset className="md:col-span-2">
                <legend>Cơ sở áp dụng</legend>
                {db.branches
                  .filter((b) => b.active)
                  .map((b) => (
                    <label className="flex items-start gap-3 text-sm text-slate-700" key={b.id}>
                      <input
                        type="checkbox"
                        checked={row.branchIds?.includes(b.id) || false}
                        onChange={(e) =>
                          change(
                            'branchIds',
                            e.target.checked
                              ? [...(row.branchIds || []), b.id]
                              : row.branchIds.filter((id) => id !== b.id),
                          )
                        }
                      />
                      {b.name}
                    </label>
                  ))}
              </fieldset>
            </>
          )}
          <label className="flex items-start gap-3 text-sm text-slate-700 md:col-span-2">
            <input
              type="checkbox"
              checked={row.active !== false}
              onChange={(e) => change('active', e.target.checked)}
            />
            Đang hoạt động
          </label>
        </div>
        <Alert error={error} />
        <div className="mt-6 flex flex-col-reverse gap-3 sm:flex-row sm:items-center">
          <button
            type="button"
            className="inline-flex min-h-11 w-full items-center justify-center rounded-lg border border-slate-300 bg-white px-5 py-2.5 font-semibold text-sky-800 hover:bg-sky-50 sm:w-auto"
            onClick={close}
          >
            Đóng
          </button>
          <button className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-xl bg-sky-600 px-5 py-2.5 font-semibold text-white shadow-sm transition hover:bg-sky-700 disabled:pointer-events-none disabled:opacity-50 sm:w-auto">
            Lưu dữ liệu
          </button>
        </div>
      </form>
    </Modal>
  );
}
