# NVL_DocEval — TypeScript + TypeORM + PostgreSQL

Module Node.js + TypeScript sử dụng **TypeORM** để quản lý schema, entities và migrations cho database PostgreSQL (`nq52_db`), giúp dễ dàng theo dõi cấu trúc bảng, thuộc tính và dữ liệu trên **pgAdmin 4**.

## 1. Khởi động PostgreSQL và pgAdmin 4

Từ thư mục gốc của repo (`/Users/trandinhquan/Desktop/nvl_doceval`):

```bash
docker compose up -d
```

- **PostgreSQL 16:** `localhost:5432` (DB: `nq52_db`, User: `nq52_user`, Pass: `StrongPassword!123`)
- **pgAdmin 4:** Mở trình duyệt tại `http://localhost:5050` (đã cấu hình sẵn server `NVL DocEval (nq52_db)`).

## 2. Cài đặt & chạy TypeORM

Từ thư mục `typeorm-db`:

```bash
npm install
npm run build
```

### Chạy migration (tạo toàn bộ bảng nếu DB trống)
```bash
npm run migration:run
```

### Kiểm tra kết nối & danh sách bảng/thuộc tính
```bash
npm run dev
```

### Tạo migration mới khi bạn sửa Entity trong `src/entities/`
```bash
npm run migration:generate -- src/migrations/UpdateSchema
npm run migration:run
```

### Xem sự khác biệt giữa Entity và PostgreSQL hiện tại
```bash
npm run schema:log
```

