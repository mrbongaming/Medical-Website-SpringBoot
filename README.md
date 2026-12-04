# An Tâm — Hệ thống quản lý và đặt lịch khám

Ứng dụng web mô phỏng hoạt động của một cơ sở y tế: tra cứu bác sĩ và gói khám, đặt lịch, quản lý hồ sơ khám và các màn hình vận hành cho nhân viên. Dự án gồm giao diện React và backend Spring Boot theo mô hình bốn service.

> **Phạm vi sử dụng:** dữ liệu bệnh viện và tài khoản mẫu phục vụ học tập, trình diễn. Một số nghiệp vụ quản trị vẫn chạy với dữ liệu demo trong trình duyệt; không sử dụng dự án này để lưu hồ sơ bệnh nhân thật hoặc vận hành thanh toán production khi chưa hoàn thiện kiểm thử và bảo mật.

## Mục lục

- [Chức năng](#chức-năng)
- [Kiến trúc và công nghệ](#kiến-trúc-và-công-nghệ)
- [Yêu cầu trước khi chạy](#yêu-cầu-trước-khi-chạy)
- [Cài đặt và chạy local](#cài-đặt-và-chạy-local)
- [Cấu hình môi trường](#cấu-hình-môi-trường)
- [Tài khoản mẫu](#tài-khoản-mẫu)
- [API tiêu biểu](#api-tiêu-biểu)
- [Kiểm tra dự án](#kiểm-tra-dự-án)
- [Cấu trúc thư mục và tài liệu](#cấu-trúc-thư-mục-và-tài-liệu)

## Chức năng

| Khu vực              | Nội dung                                                                                    | Nguồn dữ liệu                                                       |
| -------------------- | ------------------------------------------------------------------------------------------- | ------------------------------------------------------------------- |
| Trang công khai      | Danh sách cơ sở, chuyên khoa, bác sĩ, khoa/phòng và gói khám                                | API của `core-service`                                              |
| Tài khoản            | Đăng ký, đăng nhập, xác minh email, khôi phục mật khẩu, Google OAuth2 khi có credential     | `auth-service`                                                      |
| Đặt lịch             | Xem ngày/giờ khả dụng, tạo và theo dõi lịch; nhân viên duyệt, tiếp nhận hoặc hủy theo quyền | API của `core-service`                                              |
| Khám bệnh            | Bác sĩ ghi hồ sơ khám cho lịch được phân công; bệnh nhân xem hồ sơ của mình                 | API của `core-service`                                              |
| Thanh toán           | Tạo yêu cầu VNPay và nhận IPN trong môi trường sandbox khi đã cấu hình merchant             | API của `core-service`                                              |
| Chatbot              | Hỗ trợ điều hướng trong hệ thống; có thể dùng Gemini nếu cung cấp API key                   | API của `core-service`                                              |
| Quản trị và vận hành | Các màn hình kho, báo cáo, BHYT, khuyến mãi, nội dung, cảnh báo                             | Có phần mô phỏng ở frontend; không phải mọi thao tác đều có API ghi |

Giao diện có các vai trò bệnh nhân, bác sĩ, nhân viên, quản trị chi nhánh và quản trị hệ thống. Những thao tác chưa được backend hỗ trợ sẽ báo lỗi thay vì giả vờ lưu lên server. VNPay ở đây là tích hợp **sandbox**; các thao tác thu phí demo trong trình duyệt không tạo giao dịch ngân hàng.

## Kiến trúc và công nghệ

```mermaid
flowchart LR
    UI[React / Vite<br/>:5173] --> GW[API Gateway<br/>:8080]
    GW --> AUTH[Auth Service<br/>:8081]
    GW --> CORE[Core Service<br/>:8082]
    AUTH --> DBA[(antam_auth)]
    CORE --> DBC[(antam_core)]
    AUTH -. email event .-> MQ[(RabbitMQ)]
    CORE -. email event .-> MQ[(RabbitMQ)]
    MQ -.-> NOTI[Notification Service<br/>:8083]
    NOTI --> DBN[(antam_notification)]
    NOTI --> SMTP[SMTP]
```

| Thành phần        | Công nghệ chính                                                                |
| ----------------- | ------------------------------------------------------------------------------ |
| Frontend          | React 19, React Router 7, Vite 8, Tailwind CSS 4, Chart.js                     |
| Backend           | Java 25, Spring Boot 4.1, Spring Cloud Gateway, Spring Security, JPA/Hibernate |
| Dữ liệu           | MySQL hoặc MariaDB; ba schema riêng cho auth, core và notification             |
| Tích hợp tùy chọn | RabbitMQ/CloudAMQP, SMTP, Google OAuth2, Gemini, VNPay sandbox                 |

Frontend chỉ gọi API Gateway ở cổng `8080`. Gateway chuyển `/api/auth/**` và OAuth tới Auth Service; các tuyến `/api/**` còn lại tới Core Service. Notification Service dùng RabbitMQ để xử lý email; nếu chưa có broker, có thể chạy ứng dụng với `RABBITMQ_URL` để trống nhưng email theo luồng event sẽ chưa được gửi.

## Yêu cầu trước khi chạy

- **JDK 25**.
- **Node.js 20.19+ hoặc 22.12+** và npm (theo yêu cầu của Vite trong lockfile).
- **MySQL/MariaDB** đang chạy ở cổng 3306, hoặc cập nhật JDBC URL tương ứng. Có thể dùng XAMPP trên Windows.
- Có thể dùng Maven Wrapper trong `backend/`, không cần cài Maven riêng.
- Tài khoản/credential của Google, SMTP, Gemini, VNPay và RabbitMQ chỉ cần khi thử các tích hợp tương ứng.

Các lệnh dưới đây dành cho **Command Prompt (`cmd.exe`) trên Windows** và bắt đầu tại thư mục gốc sau khi clone repo. Nếu dùng PowerShell hoặc hệ điều hành khác, thay lệnh `copy`, `cd /d`, `mvnw.cmd` và cú pháp import SQL cho phù hợp.

## Cài đặt và chạy local

### 1. Lấy mã nguồn và tạo file cấu hình

```bat
git clone https://github.com/mrbongaming/website-Build-solo.git
cd website-Build-solo
copy backend\.env.example backend\.env
copy frontend\.env.example frontend\.env
```

Mở `backend\.env`, kiểm tra `DB_USERNAME`, `DB_PASSWORD` và ba `*_DB_URL` theo MySQL/MariaDB trên máy. Mẫu dùng `root` không mật khẩu và cổng `3306`. Để chạy trước khi cấu hình email, sửa `RABBITMQ_URL=` thành giá trị rỗng; chuỗi mẫu trong `.env.example` chỉ là placeholder. Giữ `frontend\.env` với `VITE_API_BASE_URL=http://localhost:8080` khi chạy local.

### 2. Khởi tạo database

Bật MySQL/MariaDB, rồi chạy tại thư mục gốc repo:

```bat
cd backend
mysql -u root < database\antam_mysql.sql
```

Nếu `mysql` chưa nằm trong `PATH`, dùng đường dẫn tới `mysql.exe` (ví dụ `C:\xampp\mysql\bin\mysql.exe`). Thêm `-p` nếu tài khoản database có mật khẩu. Script tạo ba schema và dữ liệu mẫu; **sao lưu database** trước khi chạy lại trên dữ liệu đã có. Chi tiết về nâng cấp schema nằm trong [hướng dẫn backend](backend/README.md).

### 3. Khởi động backend

Mở **bốn cửa sổ terminal**, mỗi cửa sổ ở thư mục `backend`, và chạy một lệnh:

```bat
mvnw.cmd -pl notification-service spring-boot:run
mvnw.cmd -pl auth-service spring-boot:run
mvnw.cmd -pl core-service spring-boot:run
mvnw.cmd -pl api-gateway spring-boot:run
```

Đợi các service khởi động xong trước khi mở frontend. Không chạy `spring-boot:run` trên POM gốc vì đó là Maven reactor, không phải một ứng dụng Spring Boot.

### 4. Khởi động frontend

Trong cửa sổ terminal thứ năm, từ thư mục gốc repo:

```bat
cd frontend
npm ci
npm run dev
```

Mở địa chỉ Vite in trong terminal, thông thường là <http://localhost:5173>. Có thể thử API công khai qua gateway tại <http://localhost:8080/api/public/branches>.

## Cấu hình môi trường

Các file mẫu là [`backend/.env.example`](backend/.env.example) và [`frontend/.env.example`](frontend/.env.example). File `.env` thật đã được `.gitignore`; không commit mật khẩu, token hoặc API key.

| Biến                                                                              | Ý nghĩa                                                                                                      |
| --------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------ |
| `DB_USERNAME`, `DB_PASSWORD`, `CORE_DB_URL`, `AUTH_DB_URL`, `NOTIFICATION_DB_URL` | Kết nối ba schema MySQL/MariaDB                                                                              |
| `JWT_SECRET`                                                                      | Khóa dùng chung để Auth ký và Core xác minh JWT; đổi thành chuỗi ngẫu nhiên tối thiểu 32 byte khi triển khai |
| `INTERNAL_API_KEY`                                                                | Khóa cho API nội bộ của Notification Service                                                                 |
| `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS`                                            | URL frontend sau OAuth và danh sách origin được phép gọi API                                                 |
| `VITE_API_BASE_URL`                                                               | URL gateway mà frontend sử dụng; đặt trong `frontend/.env`                                                   |
| `RABBITMQ_URL`, `MAIL_*`                                                          | Broker và SMTP cho email xác minh/chào mừng/đặt lại mật khẩu                                                 |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI`                 | Đăng nhập Google OAuth2                                                                                      |
| `GEMINI_API_KEY`, `GEMINI_MODEL`                                                  | Chatbot AI; thiếu key vẫn có điều hướng cơ bản                                                               |
| `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_RETURN_URL`, `VNPAY_IPN_URL`        | Thanh toán VNPay sandbox                                                                                     |

Các URL callback OAuth và VNPay phải khớp với cấu hình của nhà cung cấp. Để thử IPN VNPay từ Internet, cần URL HTTPS công khai trỏ về gateway. Xem [cấu hình chi tiết và ví dụ triển khai backend](backend/README.md).

## Tài khoản mẫu

Sau khi import SQL mẫu, các tài khoản dưới đây dùng chung mật khẩu **`Demo@123456`**:

| Vai trò            | Email                       |
| ------------------ | --------------------------- |
| Bệnh nhân          | `p1@demo.antam.local`       |
| Bác sĩ             | `u-dr1@demo.antam.local`    |
| Nhân viên          | `staff-b1@demo.antam.local` |
| Quản trị chi nhánh | `admin1@demo.antam.local`   |
| Quản trị hệ thống  | `root@demo.antam.local`     |

Chỉ dùng tài khoản mẫu trong môi trường phát triển. Nếu không cấu hình RabbitMQ và SMTP, các luồng phụ thuộc email xác minh/đặt lại mật khẩu sẽ không hoàn tất.

## API tiêu biểu

Tất cả URL bên dưới đi qua gateway `http://localhost:8080`:

| Phương thức   | Endpoint                     | Công dụng                        |
| ------------- | ---------------------------- | -------------------------------- |
| `GET`         | `/api/public/branches`       | Danh sách cơ sở                  |
| `GET`         | `/api/public/doctors`        | Danh sách bác sĩ                 |
| `GET`         | `/api/public/packages`       | Danh sách gói khám               |
| `POST`        | `/api/auth/login`            | Đăng nhập bằng email/mật khẩu    |
| `GET`         | `/api/auth/me`               | Xem tài khoản hiện tại           |
| `GET`, `POST` | `/api/appointments`          | Xem/tạo lịch hẹn theo quyền      |
| `GET`         | `/api/medical-records`       | Xem hồ sơ khám theo quyền        |
| `POST`        | `/api/payments/vnpay/create` | Tạo yêu cầu thanh toán sandbox   |
| `POST`        | `/api/chat`                  | Chatbot điều hướng; cần xác thực |

Các API yêu cầu đăng nhập nhận JWT qua cookie hoặc header `Authorization: Bearer <token>` tùy client. Danh sách API và lưu ý về quyền xem tại [backend/README.md](backend/README.md).

## Kiểm tra dự án

```bat
cd backend
mvnw.cmd verify
```

Lệnh trên chạy test và kiểm tra ngưỡng JaCoCo đã cấu hình trong Maven. Với frontend:

```bat
cd frontend
npm ci
npm run lint
npm run build
npm run format:check
```

## Cấu trúc thư mục và tài liệu

```text
.
├── backend/
│   ├── api-gateway/          # Route API và CORS
│   ├── auth-service/         # Tài khoản, OAuth2, JWT
│   ├── core-service/         # Danh mục và nghiệp vụ khám
│   ├── notification-service/ # Xử lý email
│   ├── database/             # Script SQL khởi tạo/nâng cấp
│   └── README.md             # Cấu hình backend chi tiết
├── frontend/
│   ├── src/                  # Trang, component, state và API client
│   └── README.md             # Hướng dẫn frontend
└── README.md                 # Tổng quan và cách chạy toàn hệ thống
```

Xem thêm [hướng dẫn frontend](frontend/README.md) và [hướng dẫn backend](backend/README.md) khi thay đổi môi trường hoặc thử các tích hợp ngoài.
