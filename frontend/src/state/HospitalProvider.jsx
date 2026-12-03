import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  adminApi,
  appointmentApi,
  medicalRecordApi,
  authApi,
  paymentApi,
  profileApi,
  publicApi,
  setAccessToken,
} from '../api/client';
import { emptyData } from '../data/emptyData';
import { calculatePrice } from '../helpers/PricingHelpers';
import { ToastStack } from '../components/ToastStack';
import { HospitalContext } from './context';

function frontendUser(user) {
  return {
    id: user.id,
    name: user.fullName || user.email,
    email: user.email,
    avatarUrl: user.avatarUrl || '',
    provider: user.provider || 'local',
    emailVerified: Boolean(user.emailVerified),
    role:
      {
        PATIENT: 'patient',
        DOCTOR: 'doctor',
        STAFF: 'staff',
        BRANCH_ADMIN: 'branchAdmin',
        SUPER_ADMIN: 'superAdmin',
      }[String(user.role || 'PATIENT').toUpperCase()] || 'patient',
    phone: '',
    birthDate: '',
    address: '',
    active: true,
    source: 'backend',
  };
}

function catalogData(db, catalogs) {
  const branches = catalogs.branches.map((item) => ({
    ...item,
    image: item.image || '/images/hospital.jpg',
    active: true,
  }));
  const specialties = catalogs.specialties.map((item) => ({ ...item, active: true }));
  const departments = catalogs.departments.map((item) => ({ ...item, active: true }));
  const doctors = catalogs.doctors.map((item) => ({
    ...item,
    contactPhone: branches.find((branch) => branch.id === item.branchId)?.phone || '',
    expertise: item.bio || '',
    image: item.image || '/images/doctor-male.jpg',
    active: true,
  }));
  const packages = catalogs.packages.map((item) => ({
    ...item,
    branchIds: item.branchIds || [],
    active: true,
  }));
  const schedulePreviews = (catalogs.schedules || []).map((item) => ({
    ...item,
    times: item.times.map((time) => String(time).slice(0, 5)),
  }));
  return { ...db, branches, specialties, departments, doctors, packages, schedulePreviews };
}

function catalogState(catalogs) {
  return ['branches', 'specialties', 'doctors', 'packages'].every(
    (key) => catalogs[key].length === 0,
  )
    ? 'empty'
    : 'connected';
}

function sameData(left, right) {
  return JSON.stringify(left) === JSON.stringify(right);
}

function backendAppointment(item, user, db) {
  const doctor = db.doctors.find((row) => row.id === item.doctorId);
  const price = Number(item.quotedPrice || 0);
  const items = [
    {
      serviceId: 'consultation',
      name: item.serviceName,
      unitPrice: price,
      quantity: 1,
      discountable: true,
    },
  ];
  const insurance = { status: 'none' };
  return {
    id: item.id,
    patientId: item.patientId || user.id,
    patientName: item.patientName || user.name,
    phone: item.phone || user.phone || '',
    branchId: item.branchId,
    doctorId: item.doctorId || '',
    departmentId: item.departmentId || doctor?.departmentId || '',
    specialtyId: item.specialtyId,
    packageId: item.packageId || '',
    bookingMode: String(item.bookingMode || 'doctor').toLowerCase(),
    date: item.date,
    time: item.time ? String(item.time).slice(0, 5) : '',
    status: String(item.status || 'pending').toLowerCase(),
    serviceName: item.serviceName,
    price,
    paymentStatus: String(item.paymentStatus || 'legacy_unpaid'),
    prepaymentAmount: Number(item.prepaymentAmount || 0),
    paymentExpiresAt: item.slotHoldExpiresAt || '',
    duration: 30,
    reason: item.reason || '',
    createdAt: item.date,
    source: 'backend',
    billing: {
      items,
      insurance,
      promotion: null,
      estimate: calculatePrice(items, insurance),
      finalized: null,
      receivedAt: item.receivedAt || '',
      settledAt: '',
      settlementId: '',
      legacy: false,
    },
  };
}

export default function HospitalProvider({ children }) {
  const [db, setDb] = useState(emptyData);
  const [backendUser, setBackendUser] = useState(null);
  const [authReady, setAuthReady] = useState(false);
  const [apiState, setApiState] = useState('connecting');
  const [apiError, setApiError] = useState('');
  const [recordsState, setRecordsState] = useState('loading');
  const [recordsError, setRecordsError] = useState('');
  const [adminError, setAdminError] = useState('');
  const [toasts, setToasts] = useState([]);
  const toastId = useRef(0);
  const lastToast = useRef({ type: '', message: '', at: 0 });
  const toastTimers = useRef(new Map());
  const adminCatalogLoaded = useRef(false);

  const dismissToast = useCallback((id) => {
    clearTimeout(toastTimers.current.get(id));
    toastTimers.current.delete(id);
    setToasts((previous) => previous.filter((toast) => toast.id !== id));
  }, []);

  const notify = useCallback(
    (type, message) => {
      if (!message) return;
      const now = Date.now();
      if (
        lastToast.current.type === type &&
        lastToast.current.message === message &&
        now - lastToast.current.at < 500
      )
        return;
      lastToast.current = { type, message, at: now };
      const id = ++toastId.current;
      setToasts((previous) => [...previous.slice(-3), { id, type, message }]);
      toastTimers.current.set(
        id,
        setTimeout(() => dismissToast(id), type === 'error' ? 7000 : 5000),
      );
    },
    [dismissToast],
  );

  useEffect(() => {
    const timers = toastTimers.current;
    return () => {
      timers.forEach((timer) => clearTimeout(timer));
      timers.clear();
    };
  }, []);

  const user = backendUser;
  const visibleDb = useMemo(() => {
    if (!backendUser) return db;
    return { ...db, users: [...db.users.filter((row) => row.id !== backendUser.id), backendUser] };
  }, [db, backendUser]);

  const updateDb = useCallback((updater) => {
    setDb((previous) => {
      return typeof updater === 'function' ? updater(previous) : updater;
    });
  }, []);

  const refreshApi = useCallback(async () => {
    setApiState('connecting');
    try {
      const catalogs = await publicApi.loadCatalogs();
      updateDb((previous) =>
        adminCatalogLoaded.current ? previous : catalogData(previous, catalogs),
      );
      const state = catalogState(catalogs);
      setApiState(state);
      setApiError('');
      notify(
        state === 'empty' ? 'error' : 'success',
        state === 'empty'
          ? 'Kết nối thành công nhưng chưa có dữ liệu trong database.'
          : 'Đã kết nối và tải dữ liệu từ backend thành công.',
      );
      return state === 'connected';
    } catch (error) {
      setApiState('unavailable');
      setApiError(error.message);
      notify('error', 'Không kết nối được với backend hoặc database. Chưa có dữ liệu để hiển thị.');
      return false;
    }
  }, [notify, updateDb]);

  const loadBackendAppointments = useCallback(
    async (account) => {
      const admin = ['branchAdmin', 'superAdmin'].includes(account.role);
      const [rows, receipts] = await Promise.all([
        appointmentApi.currentUser(),
        admin ? paymentApi.reportReceipts() : Promise.resolve([]),
      ]);
      updateDb((previous) => {
        const appointments = rows.map((item) => backendAppointment(item, account, previous));
        const payments = receipts.map((item) => ({ ...item, amount: Number(item.amount) }));
        if (sameData(previous.appointments, appointments) && sameData(previous.payments, payments))
          return previous;
        return { ...previous, appointments, payments };
      });
    },
    [updateDb],
  );

  const loadBackendRecords = useCallback(
    async (account) => {
      if (!['patient', 'doctor'].includes(account.role)) return;
      try {
        const records = await medicalRecordApi.currentUser();
        updateDb((previous) =>
          sameData(previous.records, records) ? previous : { ...previous, records },
        );
        setRecordsError('');
        setRecordsState('ready');
      } catch (error) {
        setRecordsError(error.message);
        setRecordsState('error');
        throw error;
      }
    },
    [updateDb],
  );

  const loadAdminData = useCallback(
    async (account) => {
      if (!['branchAdmin', 'superAdmin'].includes(account.role)) return;
      try {
        const [users, auditLogs, catalog] = await Promise.all([
          adminApi.users(),
          adminApi.audit(),
          adminApi.catalog(),
        ]);
        updateDb((previous) => ({ ...previous, ...catalog, users, auditLogs }));
        adminCatalogLoaded.current = true;
        setAdminError('');
      } catch (error) {
        setAdminError(error.message);
        throw error;
      }
    },
    [updateDb],
  );

  useEffect(() => {
    if (!backendUser) return undefined;
    let active = true;
    const refresh = async () => {
      try {
        const [schedules] = await Promise.all([
          publicApi.loadSchedules(),
          loadBackendAppointments(backendUser),
          loadAdminData(backendUser),
        ]);
        if (active)
          updateDb((previous) => {
            const schedulePreviews = schedules.map((item) => ({
              ...item,
              times: item.times.map((time) => String(time).slice(0, 5)),
            }));
            return sameData(previous.schedulePreviews, schedulePreviews)
              ? previous
              : { ...previous, schedulePreviews };
          });
      } catch {
        // Keep the last loaded state until the next refresh.
      }
    };
    const timer = window.setInterval(refresh, 15000);
    return () => {
      active = false;
      window.clearInterval(timer);
    };
  }, [backendUser, loadBackendAppointments, loadAdminData, updateDb]);

  const activateBackendAccount = useCallback(
    async (userView) => {
      let account = frontendUser(userView);
      try {
        const profile = await profileApi.get();
        account = { ...account, ...profile, email: userView.email };
      } catch (error) {
        setApiError(error.message);
      }
      setBackendUser(account);
      setRecordsState('loading');
      setRecordsError('');
      updateDb((previous) => ({ ...previous, records: [] }));
      try {
        await Promise.all([
          loadBackendAppointments(account),
          loadBackendRecords(account),
          loadAdminData(account),
        ]);
      } catch (error) {
        setApiError(error.message);
      }
      return account;
    },
    [loadBackendAppointments, loadBackendRecords, loadAdminData, updateDb],
  );

  useEffect(() => {
    let cancelled = false;

    publicApi
      .loadCatalogs()
      .then((catalogs) => {
        if (cancelled) return;
        updateDb((previous) =>
          adminCatalogLoaded.current ? previous : catalogData(previous, catalogs),
        );
        const state = catalogState(catalogs);
        setApiState(state);
        setApiError('');
        if (state === 'empty') notify('error', 'Chưa có dữ liệu trong database.');
      })
      .catch((error) => {
        if (cancelled) return;
        setApiState('unavailable');
        setApiError(error.message);
        notify(
          'error',
          'Không kết nối được với backend hoặc database. Chưa có dữ liệu để hiển thị.',
        );
      });

    authApi
      .me()
      .then((account) => {
        if (!cancelled) return activateBackendAccount(account);
        return null;
      })
      .catch((error) => {
        if (!cancelled && error.status !== 401) setApiError(error.message);
      })
      .finally(() => {
        if (!cancelled) setAuthReady(true);
      });

    return () => {
      cancelled = true;
    };
  }, [activateBackendAccount, notify, updateDb]);

  async function dispatch(type, payload) {
    if (
      ['save', 'remove'].includes(type) &&
      ['branches', 'specialties', 'departments', 'doctors', 'packages', 'schedules'].includes(
        payload.entity,
      )
    ) {
      if (type === 'remove') {
        await adminApi.deleteCatalog(payload.entity, payload.id);
        await loadAdminData(backendUser);
        return;
      }
      const result = payload.id
        ? await adminApi.updateCatalog(payload.entity, payload.id, payload.values)
        : await adminApi.createCatalog(payload.entity, payload.values);
      await loadAdminData(backendUser);
      return result.id;
    }
    if (['save', 'remove'].includes(type) && payload.entity === 'users') {
      if (type === 'remove') {
        await adminApi.deactivateUser(payload.id);
        await loadAdminData(backendUser);
        return;
      }
      const result = payload.id
        ? await adminApi.updateUser(payload.id, payload.values)
        : await adminApi.createUser(payload.values);
      await loadAdminData(backendUser);
      return result.id;
    }
    if (type === 'profile') {
      const profile = await profileApi.update(payload);
      setBackendUser((current) => ({ ...current, ...profile }));
      return profile;
    }
    if (type === 'appointment' && ['confirmed', 'rejected'].includes(payload.status)) {
      await appointmentApi.review(payload.id, {
        status: payload.status,
        reason: payload.reason,
        time: payload.time,
        doctorId: payload.doctorId,
      });
      await loadBackendAppointments(backendUser);
      return;
    }
    if (type === 'receive') {
      await appointmentApi.receive(payload.id);
      await loadBackendAppointments(backendUser);
      return;
    }
    if (type === 'appointment' && payload.status === 'cancelled') {
      await appointmentApi.cancel(payload.id, payload.reason);
      try {
        await loadBackendAppointments(backendUser);
        return { refreshFailed: false };
      } catch (error) {
        setApiError(error.message);
        return { refreshFailed: true };
      }
    }
    if (type === 'record') {
      await medicalRecordApi.save(payload.appointmentId, {
        symptoms: payload.symptoms,
        diagnosis: payload.diagnosis,
        notes: payload.notes,
        followUp: payload.followUp || null,
        finalized: payload.finalized,
      });
      try {
        await Promise.all([loadBackendRecords(backendUser), loadBackendAppointments(backendUser)]);
        return { refreshFailed: false };
      } catch (error) {
        setApiError(error.message);
        return { refreshFailed: true };
      }
    }
    void type;
    void payload;
    throw new Error('Chức năng này chưa có API ghi dữ liệu ở backend.');
  }

  async function bookAppointment(payload) {
    const result = await appointmentApi.create(payload);
    try {
      const profile = await profileApi.get();
      const account = { ...backendUser, ...profile };
      setBackendUser(account);
      await loadBackendAppointments(account);
    } catch (error) {
      setApiError(error.message);
    }
    return result.id;
  }

  async function createDemoExamination() {
    if (backendUser?.role !== 'doctor') throw new Error('Chỉ bác sĩ được tạo ca khám mẫu.');
    const result = await appointmentApi.createDemoExamination();
    try {
      await Promise.all([loadBackendAppointments(backendUser), loadBackendRecords(backendUser)]);
      return { id: result.id, refreshFailed: false };
    } catch (error) {
      setApiError(error.message);
      return { id: result.id, refreshFailed: true };
    }
  }

  async function lookupPatient(phone) {
    return appointmentApi.lookupPatient(phone);
  }

  async function login({ email, password }) {
    const response = await authApi.login(email, password);
    setAccessToken(response.accessToken);
    setApiError('');
    const account = await activateBackendAccount(response.user);
    notify('success', 'Đăng nhập thành công.');
    return account;
  }

  async function register({ fullName, email, password }) {
    const response = await authApi.register(fullName, email, password);
    setApiError('');
    notify('success', response.message);
    return response;
  }

  async function refreshUser() {
    const userView = await authApi.me();
    const account = { ...backendUser, ...frontendUser(userView) };
    setBackendUser(account);
    return account;
  }

  async function logout() {
    if (backendUser) {
      try {
        await authApi.logout();
      } catch (error) {
        notify('error', `Không đăng xuất được khỏi backend: ${error.message}`);
        return;
      } finally {
        setAccessToken(null);
        setBackendUser(null);
        setAdminError('');
        adminCatalogLoaded.current = false;
        updateDb((previous) => ({
          ...previous,
          appointments: [],
          records: [],
          payments: [],
          auditLogs: [],
          users: [],
        }));
      }
    }
    notify('success', 'Đã đăng xuất.');
  }

  return (
    <HospitalContext.Provider
      value={{
        db: visibleDb,
        adminError,
        refreshAdmin: () => backendUser && loadAdminData(backendUser).catch(() => {}),
        recordsState,
        recordsError,
        refreshRecords: () => backendUser && loadBackendRecords(backendUser).catch(() => {}),
        createDemoExamination,
        user,
        dispatch,
        login,
        register,
        refreshUser,
        bookAppointment,
        lookupPatient,
        logout,
        authReady,
        apiState,
        apiError,
        refreshApi,
        notify,
      }}
    >
      {children}
      <ToastStack toasts={toasts} dismiss={dismissToast} />
    </HospitalContext.Provider>
  );
}
