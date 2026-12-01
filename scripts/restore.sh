#!/usr/bin/env bash
set -euo pipefail

# Khôi phục PostgreSQL (nq52_db) từ file .dump hoặc .sql.gz
# Sử dụng:
#   ./scripts/restore.sh backups/manual/nq52_db_20261201_220000.dump
#   ./scripts/restore.sh backups/postgres/daily/nq52_db-20261201-020000.sql.gz --yes

if [ $# -lt 1 ]; then
  echo "Cách dùng: $0 <đường-dẫn-file-backup(.dump|.sql.gz|.sql)> [--yes]" >&2
  exit 1
fi

BACKUP_FILE="$1"
AUTO_YES="${2:-}"
CONTAINER_NAME="${POSTGRES_CONTAINER:-nvl-doceval-postgres}"
DB_NAME="${DB_NAME:-nq52_db}"
DB_USER="${DB_USERNAME:-nq52_user}"

if [ ! -f "$BACKUP_FILE" ]; then
  echo "Lỗi: Không tìm thấy file backup: $BACKUP_FILE" >&2
  exit 1
fi

if [ "$AUTO_YES" != "--yes" ]; then
  echo "CẢNH BÁO: Thao tác này sẽ ghi đè dữ liệu hiện tại trong database '$DB_NAME'."
  read -r -p "Bạn có chắc muốn khôi phục từ '$BACKUP_FILE'? (y/N): " CONFIRM
  if [[ ! "$CONFIRM" =~ ^[Yy]$ ]]; then
    echo "Đã hủy khôi phục."
    exit 0
  fi
fi

echo "Đang khôi phục '$DB_NAME' từ '$BACKUP_FILE'..."

case "$BACKUP_FILE" in
  *.dump)
    docker exec -i "$CONTAINER_NAME" pg_restore -U "$DB_USER" -d "$DB_NAME" --clean --if-exists --no-owner --no-acl < "$BACKUP_FILE"
    ;;
  *.sql.gz)
    gunzip -c "$BACKUP_FILE" | docker exec -i "$CONTAINER_NAME" psql -U "$DB_USER" -d "$DB_NAME" -v ON_ERROR_STOP=1
    ;;
  *.sql)
    docker exec -i "$CONTAINER_NAME" psql -U "$DB_USER" -d "$DB_NAME" -v ON_ERROR_STOP=1 < "$BACKUP_FILE"
    ;;
  *)
    echo "Lỗi: Định dạng file không hỗ trợ (chỉ hỗ trợ .dump, .sql.gz, .sql)." >&2
    exit 1
    ;;
esac

echo "Khôi phục database '$DB_NAME' thành công!"

