const configuredBaseUrl = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';

export const API_BASE_URL = configuredBaseUrl.replace(/\/$/, '');

const TOKEN_KEY = 'antam_access_token';
let accessToken = null;
try {
  accessToken = localStorage.getItem(TOKEN_KEY);
} catch {
  // The browser may block local storage.
}
try {
  const previousToken = sessionStorage.getItem(TOKEN_KEY);
  if (!accessToken && previousToken) {
    accessToken = previousToken;
    try {
      localStorage.setItem(TOKEN_KEY, previousToken);
      sessionStorage.removeItem(TOKEN_KEY);
    } catch {
      // Keep the previous session token if local storage is unavailable.
    }
  } else {
    sessionStorage.removeItem(TOKEN_KEY);
  }
} catch {
  // The browser may also block session storage.
}

export function setAccessToken(token) {
  accessToken = token || null;
  let storedLocally = false;
  try {
    if (accessToken) localStorage.setItem(TOKEN_KEY, accessToken);
    else localStorage.removeItem(TOKEN_KEY);
    storedLocally = true;
  } catch {
    // Fall back to session storage when local storage is unavailable.
  }
  try {
    if (!storedLocally && accessToken) sessionStorage.setItem(TOKEN_KEY, accessToken);
    else sessionStorage.removeItem(TOKEN_KEY);
  } catch {
    // Continue with the in-memory token when storage is unavailable.
  }
}

async function request(path, options = {}) {
  const { skipAuth = false, ...fetchOptions } = options;
  let response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      credentials: 'include',
      ...fetchOptions,
      headers: {
        'ngrok-skip-browser-warning': 'true',
        ...(fetchOptions.body ? { 'Content-Type': 'application/json' } : {}),
        ...(!skipAuth && !path.startsWith('/api/public/') && accessToken
          ? { Authorization: `Bearer ${accessToken}` }
          : {}),
        ...fetchOptions.headers,
      },
    });
  } catch {
    throw new Error(
      'Không kết nối được backend. Hãy kiểm tra API Gateway đang chạy tại ' + API_BASE_URL + '.',
    );
  }

  if (!response.ok) {
    if (response.status === 401 && path === '/api/auth/me' && accessToken) {
      setAccessToken(null);
    }
    let message = '';
    let code = '';
    try {
      const body = await response.json();
      message = body.message || body.detail || body.error || '';
      code = body.code || '';
    } catch {
      // The gateway can return an empty error response when a service is unavailable.
    }
    if (response.status === 401 && (!message || message === 'Unauthorized')) {
      message = 'Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại.';
    }
    const error = new Error(message || `Yêu cầu thất bại (HTTP ${response.status}).`);
    error.status = response.status;
    error.code = code;
    throw error;
  }

  if (response.status === 204) return null;
  return response.json();
}

export const authApi = {
  login: (email, password) =>
    request('/api/auth/login', {
      skipAuth: true,
      method: 'POST',
      body: JSON.stringify({ email, password }),
    }),
  register: (fullName, email, password) =>
    request('/api/auth/register', {
      skipAuth: true,
      method: 'POST',
      body: JSON.stringify({ fullName, email, password }),
    }),
  verifyEmail: (code) =>
    request('/api/auth/email/verify', {
      method: 'POST',
      body: JSON.stringify({ code }),
    }),
  resendVerification: () =>
    request('/api/auth/email/resend', {
      method: 'POST',
    }),
  forgotPassword: (email) =>
    request('/api/auth/password/forgot', {
      skipAuth: true,
      method: 'POST',
      body: JSON.stringify({ email }),
    }),
  resetPassword: (token, password) =>
    request('/api/auth/password/reset', {
      skipAuth: true,
      method: 'POST',
      body: JSON.stringify({ token, password }),
    }),
  me: async () => {
    const hadToken = Boolean(accessToken);
    try {
      return await request('/api/auth/me');
    } catch (error) {
      // A stale saved token may mask a valid HttpOnly cookie after OAuth login.
      if (error.status === 401 && hadToken && !accessToken) return request('/api/auth/me');
      throw error;
    }
  },
  logout: () => request('/api/auth/logout', { method: 'POST', skipAuth: true }),
  oauthUrl: (provider) => `${API_BASE_URL}/oauth2/authorization/${provider}`,
};

export const publicApi = {
  loadSchedules: () => request('/api/public/schedules'),
  loadCatalogs: async () => {
    const [branches, specialties, departments, doctors, packages, schedules] = await Promise.all([
      request('/api/public/branches'),
      request('/api/public/specialties'),
      request('/api/public/departments'),
      request('/api/public/doctors'),
      request('/api/public/packages'),
      request('/api/public/schedules'),
    ]);
    return { branches, specialties, departments, doctors, packages, schedules };
  },
};

export const appointmentApi = {
  currentUser: () => request('/api/appointments'),
  createDemoExamination: () => request('/api/appointments/demo-examination', { method: 'POST' }),
  availableDates: (branchId, patientId) =>
    request(
      `/api/appointments/available-dates?${new URLSearchParams({
        branchId,
        ...(patientId ? { patientId } : {}),
      })}`,
    ),
  availableTimes: (id) => request(`/api/appointments/${encodeURIComponent(id)}/available-times`),
  lookupPatient: (phone) =>
    request(`/api/appointments/patients/lookup?phone=${encodeURIComponent(phone)}`),
  create: (payload) =>
    request('/api/appointments', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  review: (id, payload) =>
    request(`/api/appointments/${encodeURIComponent(id)}/review`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    }),
  receive: (id) =>
    request(`/api/appointments/${encodeURIComponent(id)}/receive`, { method: 'POST' }),
  cancel: (id, reason) =>
    request(`/api/appointments/${encodeURIComponent(id)}/cancel`, {
      method: 'PATCH',
      body: JSON.stringify({ reason }),
    }),
};

export const medicalRecordApi = {
  currentUser: () => request('/api/medical-records'),
  save: (appointmentId, payload) =>
    request(`/api/medical-records/appointment/${encodeURIComponent(appointmentId)}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),
};

export const chatApi = {
  send: (message, history = []) =>
    request('/api/chat', {
      method: 'POST',
      body: JSON.stringify({ message, history }),
    }),
};

export const profileApi = {
  get: () => request('/api/profile'),
  update: (profile) =>
    request('/api/profile', {
      method: 'PUT',
      body: JSON.stringify(profile),
    }),
};

export const paymentApi = {
  reportReceipts: () => request('/api/reports/payments'),
  createVnpay: (appointmentId) =>
    request('/api/payments/vnpay/create', {
      method: 'POST',
      body: JSON.stringify({ appointmentId }),
    }),
  getVnpayStatus: (txnRef) =>
    request(`/api/public/payments/vnpay/status?txnRef=${encodeURIComponent(txnRef)}`, {
      skipAuth: true,
    }),
};

export const adminApi = {
  catalog: () => request('/api/admin/catalog'),
  createCatalog: (entity, values) =>
    request(`/api/admin/catalog/${encodeURIComponent(entity)}`, {
      method: 'POST',
      body: JSON.stringify(values),
    }),
  updateCatalog: (entity, id, values) =>
    request(`/api/admin/catalog/${encodeURIComponent(entity)}/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: JSON.stringify(values),
    }),
  deleteCatalog: (entity, id) =>
    request(`/api/admin/catalog/${encodeURIComponent(entity)}/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    }),
  users: () => request('/api/admin/users'),
  audit: () => request('/api/admin/audit'),
  createUser: (values) =>
    request('/api/admin/users', {
      method: 'POST',
      body: JSON.stringify(values),
    }),
  updateUser: (id, values) =>
    request(`/api/admin/users/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: JSON.stringify(values),
    }),
  deactivateUser: (id) =>
    request(`/api/admin/users/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    }),
};
