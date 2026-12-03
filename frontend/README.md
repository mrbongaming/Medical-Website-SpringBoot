# Frontend An Tâm

Giao diện React 19/Vite 8 cho người bệnh, bác sĩ, nhân viên và quản trị. Frontend gọi backend qua API Gateway; xem [README gốc](../README.md) để cài đặt toàn hệ thống.

## Yêu cầu và khởi động

- Node.js `20.19+` hoặc `22.12+` và npm.
- API Gateway đang chạy tại `http://localhost:8080` (hoặc URL được cấu hình riêng).

Chạy trong **Command Prompt (`cmd.exe`)**, từ thư mục gốc repo:

```bat
cd frontend
copy .env.example .env
npm ci
npm run dev
```

Mở URL do Vite in ra, thường là <http://localhost:5173>. File `frontend/.env` mặc định chứa:

```dotenv
VITE_API_BASE_URL=http://localhost:8080
```

Sau khi sửa `.env`, khởi động lại Vite. Chỉ đặt URL gateway và các giá trị được phép công khai trong biến `VITE_*`; credential database, Google, email, Gemini và VNPay thuộc `backend/.env`.

## Các phần đã kết nối API

- Danh mục công khai: cơ sở, chuyên khoa, khoa/phòng, bác sĩ và gói khám.
- Đăng ký, đăng nhập, xác minh email, đặt lại mật khẩu và Google OAuth2 khi backend được cấu hình.
- Xem ngày/giờ khả dụng, đặt lịch, duyệt/tiếp nhận/hủy lịch theo vai trò.
- Xem và ghi hồ sơ khám theo quyền; cập nhật hồ sơ tài khoản.
- Bắt đầu thanh toán VNPay trong môi trường sandbox khi có merchant credential.
- Chatbot điều hướng, với Gemini là tùy chọn ở backend.

Các màn hình quản trị, kho, BHYT, báo cáo và một số thao tác vận hành còn dùng dữ liệu demo hoặc chưa có API ghi. Thao tác chưa được backend hỗ trợ sẽ báo lỗi. Giao diện hiển thị trạng thái kết nối API và không tự thay dữ liệu danh mục backend bằng dữ liệu giả khi API lỗi.

## Kiểm tra và build

Tại thư mục `frontend`:

```bat
npm run lint
npm run format:check
npm run build
```

`npm run preview` mở bản build trong `dist/` để kiểm tra cục bộ. Nếu triển khai frontend lên Vercel, đặt **Root Directory** là `frontend`; `vercel.json` xử lý tải lại các route của React Router. Cấu hình `VITE_API_BASE_URL` theo gateway công khai và cập nhật `CORS_ALLOWED_ORIGINS` ở backend cho đúng origin frontend.
