import {
  FiActivity,
  FiAlertTriangle,
  FiBookOpen,
  FiCalendar,
  FiGrid,
  FiLayers,
  FiPackage,
  FiUsers,
  FiTrendingUp,
} from 'react-icons/fi';

export function roleWorkspacePath(role) {
  if (role === 'doctor') return '/bac-si-lam-viec';
  if (role === 'staff') return '/nhan-vien';
  if (role === 'superAdmin' || role === 'branchAdmin') return '/quan-tri';
  return '/lich-hen';
}

export function roleProfilePath(role) {
  if (role === 'doctor') return '/bac-si-lam-viec/tai-khoan';
  if (role === 'staff') return '/nhan-vien/tai-khoan';
  return '/tai-khoan';
}

export function getStaffNavigation(role) {
  const doctor = role === 'doctor';
  const receptionist = role === 'staff';
  const base = roleWorkspacePath(role);
  const links = doctor
    ? [
        ['', 'Lịch hẹn', FiCalendar],
        ['/lich-lam-viec', 'Lịch làm việc', FiGrid],
        ['/ho-so', 'Hồ sơ bệnh án', FiUsers],
        ['/tai-khoan', 'Hồ sơ cá nhân', FiActivity],
      ]
    : receptionist
      ? [
          ['', 'Duyệt & tiếp nhận', FiCalendar],
          ['/dat-lich', 'Đặt lịch hộ khách', FiCalendar],
          ['/cap-thuoc', 'Cấp thuốc', FiPackage],
          ['/tai-khoan', 'Hồ sơ cá nhân', FiActivity],
        ]
      : [
          ['', 'Thống kê lịch hẹn', FiGrid],
          ['/doanh-thu', 'Thống kê doanh thu', FiTrendingUp],
          ['/lich-hen', 'Lịch hẹn & khoản thu', FiCalendar],
          ['/khuyen-mai', 'Khuyến mãi', FiLayers],
          ['/bao-hiem', 'Bảo hiểm y tế', FiActivity],
          ['/kho-thuoc', 'Kho thuốc', FiPackage],
          ['/cap-thuoc', 'Cấp thuốc', FiPackage],
          ['/canh-bao', 'Cảnh báo', FiAlertTriangle],
          ['/nhat-ky', 'Nhật ký hoạt động', FiBookOpen],
          ['/noi-dung', 'Nội dung công khai', FiBookOpen],
          ['/nhan-vien', 'Nhân viên cơ sở', FiUsers],
          ['/co-so', 'Cơ sở', FiLayers],
          ['/khoa-phong', 'Khoa / phòng', FiLayers],
          ['/bac-si', 'Bác sĩ', FiUsers],
          ['/lich-lam-viec', 'Lịch làm việc', FiCalendar],
          ...(role === 'superAdmin'
            ? [
                ['/chuyen-khoa', 'Chuyên khoa', FiLayers],
                ['/goi-kham', 'Gói khám', FiLayers],
                ['/cau-hinh-gia', 'Cấu hình giá', FiActivity],
              ]
            : []),
        ];
  return { base, links };
}
