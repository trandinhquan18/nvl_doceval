-- Tạo thêm database riêng cho môi trường lập trình (dev) nếu chưa tồn tại
SELECT 'CREATE DATABASE nq52_dev_db OWNER nq52_user'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'nq52_dev_db')\gexec
