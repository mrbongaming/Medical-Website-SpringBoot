# Backend microservice - Bệnh viện An Tâm

Backend dùng Java 25, Spring Boot 4.1, Spring Cloud Gateway, Spring Security,
Spring Data JPA, Spring Email và MySQL/MariaDB của XAMPP.

## Kiến trúc

| Service | Cổng | Database | Trách nhiệm |
| --- | ---: | --- | --- |
| `api-gateway` | 8080 | Không | Điểm vào duy nhất, route API và xử lý CORS |
| `auth-service` | 8081 | `antam_auth` | Đăng ký, xác minh email, quên mật khẩu, đăng nhập, Google OAuth2, phát JWT |
| `core-service` | 8082 | `antam_core` | Cơ sở, chuyên khoa, bác sĩ, gói khám và lịch khám |
| `notification-service` | 8083 | `antam_notification` | Gửi email bằng Spring Email và lưu trạng thái gửi |

Mỗi service nghiệp vụ sở hữu schema riêng trên cùng MySQL XAMPP. JWT được ký tại
`auth-service` và xác minh tại `core-service`. `auth-service` ghi yêu cầu email vào
outbox trong cùng transaction với thao tác tài khoản; relay gửi event qua RabbitMQ
để `notification-service` xử lý.

Các luồng xác minh email, chào mừng và đặt lại mật khẩu được lưu cùng transaction
nghiệp vụ trong `antam_auth.notification_outbox`. Thông báo duyệt lịch và thanh toán
được lưu trong `antam_core.notification_outbox` cùng transaction của `core-service`.
Hai relay định kỳ gửi các event `PENDING` lên CloudAMQP; `notification-service` nhận queue
`antam.notification.email.v1` và gửi email. Cấu hình `RABBITMQ_URL` bằng AMQPS URL
của CloudAMQP trong `backend/.env`; nếu chưa cấu hình, để biến này trống trong
file `.env` (không giữ URL mẫu), các service vẫn chạy nhưng
relay/consumer không hoạt động.

## 1. Cấu hình `.env` cho XAMPP

Bật **MySQL** trong XAMPP Control Panel. Tất cả câu lệnh trong tài liệu này được
thực hiện bằng **Command Prompt (`cmd.exe`)**, không phải PowerShell. Mở Command
Prompt rồi chuyển đến thư mục `backend` trong repo đã clone:

```bat
copy .env.example .env
```

Với XAMPP mặc định (`root`, không có mật khẩu, cổng 3306), phần database trong
`.env` giữ nguyên như sau:

```dotenv
DB_USERNAME=root
DB_PASSWORD=
HIBERNATE_DIALECT=org.hibernate.dialect.MariaDBDialect
CORE_DB_URL=jdbc:mysql://localhost:3306/antam_core?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Ho_Chi_Minh
AUTH_DB_URL=jdbc:mysql://localhost:3306/antam_auth?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Ho_Chi_Minh
NOTIFICATION_DB_URL=jdbc:mysql://localhost:3306/antam_notification?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Ho_Chi_Minh
```

Mỗi dòng trong `.env` chỉ được viết tên biến **một lần**. Phần bên phải dấu `=`
phải bắt đầu trực tiếp bằng `jdbc:`. Ví dụ:

```dotenv
# Đúng
AUTH_DB_URL=jdbc:mysql://127.0.0.1:3306/antam_auth?createDatabaseIfNotExist=true

# Sai: tên biến bị lặp nên URL không còn bắt đầu bằng jdbc:
AUTH_DB_URL=AUTH_DB_URL=jdbc:mysql://127.0.0.1:3306/antam_auth
```

Lỗi cấu hình này làm Spring Boot báo `'url' must start with "jdbc"`.

XAMPP hiển thị nút **MySQL** nhưng các bản hiện nay thường chạy MariaDB. Vì vậy ví
dụ đặt `HIBERNATE_DIALECT=org.hibernate.dialect.MariaDBDialect`; điều này cũng xử lý
đúng các cột JSON mà MariaDB biểu diễn dưới dạng `LONGTEXT`. Nếu bạn tự cài MySQL 8
thật, đổi thành `org.hibernate.dialect.MySQLDialect`.

Ví dụ nếu MySQL dùng cổng `3307`, tài khoản `antam_user`, mật khẩu `123456`, hãy đổi:

```dotenv
DB_USERNAME=antam_user
DB_PASSWORD=123456
CORE_DB_URL=jdbc:mysql://localhost:3307/antam_core?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Ho_Chi_Minh
AUTH_DB_URL=jdbc:mysql://localhost:3307/antam_auth?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Ho_Chi_Minh
NOTIFICATION_DB_URL=jdbc:mysql://localhost:3307/antam_notification?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Ho_Chi_Minh
```

Chạy [`database/antam_mysql.sql`](database/antam_mysql.sql) trước khi
khởi động các service. Với XAMPP mặc định, chạy trong Command Prompt tại thư mục
`backend`:

```bat
D:\xampp\mysql\bin\mysql.exe -u root < database\antam_mysql.sql


File tạo ba schema `antam_core`, `antam_auth`, `antam_notification`, dữ liệu demo,
bác sĩ và quy tắc lịch làm việc nếu database còn trống.

Chính file này cũng nâng cấp database đã tồn tại: thêm trạng thái thanh toán
`not_due` và cập nhật khóa khung giờ cho cả lịch chọn bác sĩ lẫn lịch tại cơ sở.
Chỉ cần chạy một file SQL; các bước nâng cấp đã áp dụng sẽ được tự bỏ qua khi
chạy lại.
Với MySQL, cần phiên bản 5.7.8 trở lên vì schema sử dụng kiểu `JSON` và cột sinh;
MySQL 8.0.16 trở lên thực thi các ràng buộc `CHECK`.

Nếu database đã có dữ liệu, chạy lại chính file này để cập nhật cấu trúc hồ sơ và
bổ sung đăng nhập mẫu còn thiếu. Phần khởi tạo dữ liệu demo sẽ được bỏ qua;
tài khoản và mật khẩu hiện có được giữ nguyên. Nên sao lưu database trước khi nâng cấp.
Script cũng bổ sung các cột xác minh email và đặt lại mật khẩu trong `antam_auth.auth_users`.
Do `auth-service` dùng `ddl-auto=validate`, service sẽ không khởi động với database cũ cho đến
khi script nâng cấp này đã được chạy.
Nếu `notification-service` đã tạo `antam_notification.email_deliveries` bằng Flyway,
bảng đó cũng được giữ nguyên.

Nếu lần nhập trước dừng tại lỗi tạo `branch_stocks` hoặc lỗi Safe Updates 1175 ở
`medical_records`, chạy lại toàn bộ file sau khi cập nhật sẽ tiếp tục từ chỗ đó.
File chỉ tạm tắt Safe Updates cho lệnh chuyển đổi dữ liệu này rồi khôi phục thiết lập
của phiên kết nối. Với các kiểu gián đoạn khác, file báo
`antam_core is incomplete` thay vì bỏ qua các bảng còn thiếu. Khi đó, kiểm tra
và sao lưu dữ liệu trước; chỉ xóa schema tạo dở khi chắc chắn không chứa dữ liệu cần giữ.

Lịch bác sĩ không được seed thành từng ngày hoặc từng ô giờ trống. Bảng
`doctor_availability_rules` lưu ca làm định kỳ theo thứ, khoảng giờ, thời lượng
mỗi lượt và giai đoạn áp dụng. Bảng `doctor_schedule_exceptions` chỉ lưu ngày
nghỉ hoặc ca đặc biệt. API tính các khung giờ có thể đặt từ hai bảng này và trừ
các lịch hẹn đang giữ chỗ; một bản ghi `appointments` chỉ được tạo khi có người
thực sự đặt khám.

Lịch đặt tại cơ sở lấy ngày còn chỗ từ `branches.active`, `service_open`,
`service_close` và các lịch đã giữ chỗ. Có thể đóng cửa theo ngày hoặc thứ trong
tuần bằng JSON `branches.details`, ví dụ
`{"closedDates":["2026-12-05"],"closedWeekdays":[7]}` (`1` là thứ Hai,
`7` là Chủ nhật). Giữ các thuộc tính khác của `details` khi cập nhật JSON.
Danh sách ngày cho bệnh nhân và nhân viên đặt hộ dùng cùng dữ liệu với giờ tiếp
nhận lúc duyệt; backend kiểm tra lại ngay khi tạo yêu cầu.

File `.env` đã được `.gitignore`, không được commit credential thật.

### Tài khoản mẫu và cập nhật database cũ

File `database/antam_mysql.sql` tạo tài khoản đăng nhập cho mọi người dùng mẫu trong
`antam_core.user_accounts`. Tên đăng nhập là email `<id>@demo.antam.local`; tất cả
tài khoản test dùng mật khẩu chung `Demo@123456`:

| Quyền | Email test |
| --- | --- |
| Bệnh nhân (`PATIENT`) | `p1@demo.antam.local` |
| Bác sĩ (`DOCTOR`) | `u-dr1@demo.antam.local` |
| Nhân viên (`STAFF`) | `staff-b1@demo.antam.local` |
| Quản trị chi nhánh (`BRANCH_ADMIN`) | `admin1@demo.antam.local` |
| Quản trị hệ thống (`SUPER_ADMIN`) | `root@demo.antam.local` |

Thông tin đăng nhập và mã băm BCrypt chỉ nằm ở `antam_auth.auth_users`;
`antam_core.user_accounts` chỉ là hồ sơ nghiệp vụ có cùng `id` và không lưu mật khẩu.
Chỉ dùng các thông tin này trong môi trường thử nghiệm; đổi mật khẩu trước khi dùng dữ liệu mẫu ở nơi khác.

Với database đã import từ trước, chạy lại `database/antam_mysql.sql` trước khi khởi
động phiên bản mới. File xóa cột `antam_core.user_accounts.password_hash` cũ, cho
phép hồ sơ mới chưa có số điện thoại và bổ sung đăng nhập cho các tài khoản mẫu
còn thiếu. Mật khẩu thật trong `antam_auth.auth_users` được giữ nguyên.

## 2. `.env` backend không cấu hình frontend

Hai biến sau vẫn thuộc backend:

```dotenv
FRONTEND_URL=http://localhost:5173
CORS_ALLOWED_ORIGINS=http://localhost:5173,http://127.0.0.1:5173,http://localhost:8080
```

- `FRONTEND_URL` là nơi backend chuyển trình duyệt về sau khi OAuth thành công.
- `CORS_ALLOWED_ORIGINS` là danh sách origin được backend cho phép gọi API.

Chúng **không** đặt URL API cho mã frontend. Frontend phải gọi gateway tại
`http://localhost:8080`. Nếu frontend dùng Vite và được viết để đọc biến môi
trường, biến đó phải nằm trong file riêng của frontend, ví dụ:

```dotenv
VITE_API_BASE_URL=http://localhost:8080
```

Phiên đăng nhập dùng JWT có thời hạn mặc định 7 ngày (`JWT_EXPIRATION=PT168H`).
Frontend lưu token trong bộ nhớ trình duyệt để giữ phiên khi tải lại trang hoặc mở
lại trình duyệt; đăng xuất sẽ xóa token đó. Sau khi đổi `JWT_EXPIRATION`, cần khởi
động lại `auth-service` và đăng nhập lại để nhận token với thời hạn mới.

### Khóa JWT, khóa nội bộ và cấu hình cookie

Các giá trị `JWT_SECRET` và `INTERNAL_API_KEY` không được cấp bởi Google, Vercel
hay Cloudflare. Đây là hai khóa bí mật khác nhau do người triển khai tự tạo:

- `JWT_SECRET` dùng để `auth-service` ký JWT và `core-service` xác minh JWT. Khóa
  phải có ít nhất 32 byte; thay khóa sẽ làm mọi phiên đăng nhập cũ hết hiệu lực.
- `INTERNAL_API_KEY` xác thực các endpoint REST nội bộ còn được cung cấp bởi
  `notification-service`; luồng auth notification dùng RabbitMQ thay vì khóa này.
- `JWT_EXPIRATION` là thời hạn JWT theo định dạng ISO-8601 Duration: `PT30M` là
  30 phút, `PT8H` là 8 giờ, `PT24H` là 24 giờ và `P7D` là 7 ngày.
- `JWT_COOKIE_SECURE` quyết định cookie chỉ được gửi qua HTTPS hay không.
- `JWT_COOKIE_SAME_SITE` điều khiển việc gửi cookie giữa các site khác nhau.

Mở **PowerShell** và chạy đoạn sau để tạo sẵn hai dòng cấu hình ngẫu nhiên độc lập:

```powershell
function New-AntamSecret {
    $bytes = New-Object byte[] 64
    $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $generator.GetBytes($bytes)
        [Convert]::ToBase64String($bytes)
    } finally {
        $generator.Dispose()
    }
}

"JWT_SECRET=$(New-AntamSecret)"
"INTERNAL_API_KEY=$(New-AntamSecret)"
```

Sao chép hai dòng kết quả vào `backend/.env`; không dùng chung một giá trị cho cả
hai khóa và không commit file `.env`. Ví dụ cấu hình local:

```dotenv
JWT_SECRET=<chuỗi ngẫu nhiên thứ nhất>
JWT_EXPIRATION=PT8H
JWT_COOKIE_SECURE=false
JWT_COOKIE_SAME_SITE=Lax
INTERNAL_API_KEY=<chuỗi ngẫu nhiên thứ hai>
```

Khi frontend ở Vercel và backend được công khai bằng HTTPS ngrok tunnel, dùng:

```dotenv
JWT_COOKIE_SECURE=true
JWT_COOKIE_SAME_SITE=None
```

Sau khi đổi `JWT_SECRET`, khởi động lại ít nhất `auth-service` và `core-service`.
Sau khi đổi `INTERNAL_API_KEY`, khởi động lại `notification-service`.

Frontend đã đọc biến này từ `frontend/.env`; file `.env` của backend không truyền
biến sang frontend. Từ thư mục `backend`, tạo file bằng Command Prompt:

```bat
cd ..\frontend
copy .env.example .env
```

## 3. Đăng nhập Google

### Client ID và Client Secret là gì, cần nhập gì?

`Client ID` và `Client Secret` không phải địa chỉ Gmail hoặc mật khẩu Gmail, và cũng
không phải giá trị tự nghĩ ra. Đây là hai mã do Google cấp sau khi bạn đăng ký ứng
dụng OAuth trong Google Cloud Console:

- `Client ID`: mã nhận diện ứng dụng.
- `Client Secret`: khóa bí mật của ứng dụng; chỉ lưu trong `backend/.env`, không đưa
  vào frontend và không commit lên Git.

#### Trường hợp 1: chỉ muốn chạy thử backend

Nếu chưa tạo ứng dụng trên Google Cloud, nhập tạm đúng như sau:

```dotenv
GOOGLE_CLIENT_ID=replace-me
GOOGLE_CLIENT_SECRET=replace-me
```

Backend vẫn khởi động và đăng nhập bằng email/mật khẩu vẫn dùng được, nhưng nút đăng
nhập Google sẽ chưa hoạt động.

#### Trường hợp 2: muốn đăng nhập Google hoạt động

Bạn phải tạo OAuth Application trên Google Cloud. Sau đó sao chép nguyên văn các mã
họ cấp vào `.env`. Ví dụ hình dạng của giá trị:

```dotenv
GOOGLE_CLIENT_ID=123456789-abcxyz.apps.googleusercontent.com
GOOGLE_CLIENT_SECRET=GOCSPX-xxxxxxxxxxxxxxxx
```

Các chuỗi trên chỉ là ví dụ minh họa và không đăng nhập được. Không nhập địa chỉ
Gmail hoặc mật khẩu Gmail vào hai biến này.

Callback URL local cần khai báo trong Google Cloud Console và `backend/.env`:

```dotenv
GOOGLE_REDIRECT_URI=http://localhost:8081/login/oauth2/code/google
```

Khi frontend chạy trên Vercel và backend qua ngrok tunnel, thay bằng URL HTTPS
đang hoạt động rồi đăng ký chính xác cùng URI trong Google Cloud Console:

```dotenv
GOOGLE_REDIRECT_URI=https://<your-ngrok-domain>.ngrok-free.app/login/oauth2/code/google
```

Frontend bắt đầu đăng nhập Google bằng URL:

- `http://localhost:8080/oauth2/authorization/google`

Đăng nhập thành công sẽ đặt cookie JWT `ANTAM_TOKEN` dạng `HttpOnly` và chuyển về
`http://localhost:5173/oauth/callback`. Khi triển khai bằng HTTPS, đặt
`JWT_COOKIE_SECURE=true`.

## 4. Gửi email Gmail

Bật xác minh hai bước cho tài khoản Google và tạo **App Password**. Sau đó thay ví
dụ trong `.env` bằng tài khoản thật; không dùng mật khẩu đăng nhập Gmail thông thường:

```dotenv
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=your-account@gmail.com
MAIL_PASSWORD=your-16-character-app-password
MAIL_FROM=your-account@gmail.com
PASSWORD_RESET_EXPIRATION=PT30M
```

Mỗi lần gửi được ghi vào bảng `email_deliveries` với trạng thái `PENDING`, `SENT`
hoặc `FAILED`. Event xác minh, chào mừng và đặt lại mật khẩu được lưu tại
`antam_auth.notification_outbox`; lịch khám và thanh toán dùng
`antam_core.notification_outbox`. Mỗi relay chỉ đánh dấu event `PUBLISHED` sau khi
RabbitMQ xác nhận đã nhận. Payload được xóa khỏi outbox sau khi publish thành công.
Đặt `RABBITMQ_URL` thành AMQPS URL của CloudAMQP trong `backend/.env`; tùy chọn
`NOTIFICATION_OUTBOX_POLL_INTERVAL` điều chỉnh chu kỳ relay theo mili giây.

Khi đăng ký, hệ thống sinh mã OTP 6 chữ số bằng `SecureRandom`, lưu bản băm
BCrypt cùng thời điểm hết hạn trong `antam_auth.auth_users`, rồi gửi mã qua email. Mã hết hạn
sau đúng 2 phút, chỉ dùng được một lần; gửi lại sẽ thay thế và vô hiệu mã trước đó.

Frontend tự đăng nhập sau khi đăng ký rồi chuyển tới màn hình nhập mã. Hai endpoint xác minh
và gửi lại đều yêu cầu JWT/cookie đăng nhập; backend lấy ID người dùng từ JWT, không nhận email
hay ID tài khoản từ request. Tài khoản chưa xác minh được chuyển về màn hình OTP khi mở các
route cần đăng nhập.

## 5. Build, test và chạy

Mở **Command Prompt** tại thư mục `backend`, chạy test và kiểm tra JaCoCo cho toàn bộ reactor:

```bat
mvnw.cmd verify
```

JaCoCo tạo báo cáo tại `<module>/target/site/jacoco/index.html` và yêu cầu mỗi module
đạt ít nhất 50% line coverage. Lệnh `test` chỉ chạy test, không tạo báo cáo hoặc
kiểm tra ngưỡng coverage.

Mở bốn cửa sổ **Command Prompt** tại thư mục `backend`, chạy một lệnh trong mỗi
cửa sổ:

```bat
mvnw.cmd -pl notification-service spring-boot:run
mvnw.cmd -pl auth-service spring-boot:run
mvnw.cmd -pl core-service spring-boot:run
mvnw.cmd -pl api-gateway spring-boot:run
```

### Mở API Gateway bằng ngrok

Khi frontend cần gọi backend qua Internet, giữ `api-gateway` chạy ở cổng `8080`,
sau đó mở thêm một cửa sổ Command Prompt và chạy:

```bat
ngrok http 8080
```

Giữ cửa sổ này mở trong suốt thời gian sử dụng. ngrok sẽ in ra HTTPS forwarding URL.
Sao chép URL đó vào `frontend/.env`:

```dotenv
VITE_API_BASE_URL=https://<your-ngrok-domain>.ngrok-free.app
```

Sau khi sửa `frontend/.env`, khởi động lại Vite. Nếu URL ngrok thay đổi khi mở lại tunnel,
cập nhật `VITE_API_BASE_URL` và origin được phép trong cấu hình CORS của gateway.
Để VNPay sandbox gọi IPN qua gateway, đặt trong `backend/.env`:

```dotenv
VNPAY_IPN_URL=https://<your-ngrok-domain>.ngrok-free.app/api/public/payments/vnpay/ipn
VNPAY_RETURN_URL=https://<your-frontend-domain>/thanh-toan/vnpay/ket-qua
```

Khởi động lại `core-service` sau khi đổi các URL này. Khai báo chính xác return URL
với cấu hình VNPay sandbox nếu tài khoản sandbox yêu cầu.

Không chạy `mvnw.cmd spring-boot:run` trực tiếp trên POM gốc vì POM gốc chỉ là
reactor (`packaging=pom`), không có class `main`. Frontend chỉ gọi gateway cổng 8080.

## API chính

### Xác thực

- `POST /api/auth/register`
- `POST /api/auth/login`
- `POST /api/auth/logout`
- `GET /api/auth/me`
- `POST /api/auth/email/verify` - xác minh bằng body `{ "code": "123456" }`, yêu cầu đăng nhập
- `POST /api/auth/email/resend` - sinh và gửi OTP mới, yêu cầu đăng nhập
- `POST /api/auth/password/forgot` - gửi link đặt lại mật khẩu (phản hồi chung)
- `POST /api/auth/password/reset` - đặt mật khẩu mới bằng token một lần
- `GET /oauth2/authorization/google`
- `POST /api/chat` - chatbot điều hướng An Tâm, yêu cầu JWT; không chẩn đoán hoặc kê đơn

Body đăng nhập mẫu:

```json

{ "email": "p1@demo.antam.local", "password": "Demo@123456" }
```

### Nghiệp vụ

- `GET /api/public/branches`
- `GET /api/public/specialties`
- `GET /api/public/departments`
- `GET /api/public/doctors`
- `GET /api/public/packages`
- `GET /api/appointments` - yêu cầu JWT
- `POST /api/appointments` - tạo lịch giữ chỗ cho bệnh nhân (bác sĩ hoặc gói khám)
- `GET /api/profile` - tạo hồ sơ nghiệp vụ nếu tài khoản mới chưa có
- `PUT /api/profile` - cập nhật số điện thoại, ngày sinh và địa chỉ

Client ngoài trình duyệt có thể gửi JWT qua `Authorization: Bearer <token>`. Trình
duyệt dùng cookie `HttpOnly` và cần đặt `credentials: "include"` khi gọi khác origin.

### Cấu hình chatbot AI

Đặt khóa API ở `backend/.env`, không đặt trong frontend hoặc biến `VITE_*`:

```dotenv
GEMINI_API_KEY=...
GEMINI_MODEL=gemini-3.1-flash-lite
GEMINI_BASE_URL=https://generativelanguage.googleapis.com
```

Khởi động lại `core-service` sau khi đổi cấu hình. Nếu chưa có khóa, chatbot vẫn
điều hướng cơ bản dựa trên danh mục trong database. System rules, bộ chặn yêu cầu
chẩn đoán/kê đơn và cảnh báo pháp lý đều được áp dụng ở backend.

## Lưu ý bảo mật

- Đổi `JWT_SECRET` thành chuỗi ngẫu nhiên ít nhất 32 byte khi triển khai thật và giữ
  cùng giá trị giữa `auth-service` và `core-service`.
- Đổi `INTERNAL_API_KEY`; không công khai cổng `notification-service` ra Internet.
- Không đưa `.env`, OAuth secret hay Gmail App Password vào Git.
