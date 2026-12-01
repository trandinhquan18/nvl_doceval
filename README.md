# NVL_DocEval — Hệ thống Đánh giá Viên chức theo Nghị quyết 52

Website độc lập được tách từ nền tảng Trường THCS Nguyễn Văn Linh, chuyên phục vụ nghiệp vụ đánh giá, xếp loại viên chức hàng tháng (Mẫu 03 & Mẫu 01TKNV) và ký số điện tử (Remote Signing & USB Token).

## Khởi chạy nhanh (Local)

### 1. Khởi động PostgreSQL bằng Docker
```powershell
docker compose up -d postgres
```
Database `nq52_db` và user `nq52_user` sẽ được tạo tự động khi container khởi chạy lần đầu.

### 2. Chạy ứng dụng
```powershell
.\gradlew.bat bootRun
```
Truy cập: `http://localhost:8080/portal`

- Tài khoản Admin mặc định: `admin@school.edu.vn` / `Admin@123456`
- Chế độ ký số dev không cần cổng CA thật: đặt biến môi trường `$env:SIGNATURE_MODE="MOCK"` trước khi chạy `bootRun`.
