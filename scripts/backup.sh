#!/usr/bin/env bash
set -euo pipefail

# Backup thủ công PostgreSQL (nq52_db) + thư mục uploads
# Sử dụng: ./scripts/backup.sh

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$ROOT_DIR/backups/manual}"
CONTAINER_NAME="${POSTGRES_CONTAINER:-nvl-doceval-postgres}"
DB_NAME="${DB_NAME:-nq52_db}"
DB_USER="${DB_USERNAME:-nq52_user}"
UPLOADS_DIR="${UPLOADS_DIR:-$ROOT_DIR/uploads}"
RETENTION_COUNT="${RETENTION_COUNT:-14}"
TIMESTAMP="$(date +%Y%m%d_%H%M%S)"

mkdir -p "$BACKUP_DIR"

DB_DUMP_FILE="$BACKUP_DIR/${DB_NAME}_${TIMESTAMP}.dump"
echo "[1/3] Đang backup PostgreSQL ($DB_NAME) -> $DB_DUMP_FILE ..."
docker exec "$CONTAINER_NAME" pg_dump -U "$DB_USER" -Fc --no-owner --no-acl "$DB_NAME" > "$DB_DUMP_FILE"

if [ ! -s "$DB_DUMP_FILE" ]; then
  echo "Lỗi: File backup DB rỗng!" >&2
  rm -f "$DB_DUMP_FILE"
  exit 1
fi
echo "      Hoàn tất DB backup ($(du -h "$DB_DUMP_FILE" | cut -f1))."

if [ -d "$UPLOADS_DIR" ] && [ -n "$(ls -A "$UPLOADS_DIR" 2>/dev/null)" ]; then
  UPLOADS_ARCHIVE="$BACKUP_DIR/uploads_${TIMESTAMP}.tar.gz"
  echo "[2/3] Đang nén thư mục uploads -> $UPLOADS_ARCHIVE ..."
  tar -czf "$UPLOADS_ARCHIVE" -C "$(dirname "$UPLOADS_DIR")" "$(basename "$UPLOADS_DIR")"
  echo "      Hoàn tất uploads backup ($(du -h "$UPLOADS_ARCHIVE" | cut -f1))."
else
  echo "[2/3] Bỏ qua uploads (thư mục trống hoặc chưa tồn tại)."
fi

echo "[3/3] Dọn dẹp các bản backup cũ hơn $RETENTION_COUNT bản gần nhất..."
ls -1t "$BACKUP_DIR"/${DB_NAME}_*.dump 2>/dev/null | tail -n +$((RETENTION_COUNT + 1)) | while IFS= read -r old_file; do
  rm -f "$old_file"
done || true
ls -1t "$BACKUP_DIR"/uploads_*.tar.gz 2>/dev/null | tail -n +$((RETENTION_COUNT + 1)) | while IFS= read -r old_file; do
  rm -f "$old_file"
done || true

echo "Backup hoàn tất tại: $BACKUP_DIR"
