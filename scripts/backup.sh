#!/usr/bin/env bash
# =============================================================================
# Database + uploads backup for the Learning & Assessment Portal.
# =============================================================================
# Produces a timestamped, compressed backup of:
#   * the MySQL database  (all tables, data and schema)
#   * the uploads volume  (avatars, course images, evidence screenshots)
#
# Usage:
#   ./scripts/backup.sh                 # backup to ./backups
#   BACKUP_DIR=/mnt/backups ./scripts/backup.sh
#
# Retention: the last RETENTION_DAYS daily archives are kept (default 14).
#
# Restore (see document/OPERATIONS.md):
#   gunzip -c backups/<file>.sql.gz | docker exec -i lap-mysql \
#       env MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot learning_and_assessment_portal
#
# NOTE: the restore above assumes the schema is already migrated. The backup is
# a logical dump (mysqldump), so it contains the schema of the moment it was
# taken.
# =============================================================================
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/backups}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-lap-mysql}"
MYSQL_DATABASE="${MYSQL_DATABASE:-learning_and_assessment_portal}"
UPLOADS_CONTAINER="${UPLOADS_CONTAINER:-assessment-backend}"
UPLOADS_PATH="${UPLOADS_PATH:-/app/uploads}"

TIMESTAMP="$(date +%Y%m%d-%H%M%S)"
STAMP_DIR="${BACKUP_DIR}/${TIMESTAMP}"

log() { printf '[backup] %s\n' "$*"; }
die() { printf '[backup] ERROR: %s\n' "$*" >&2; exit 1; }

# ── Preflight ────────────────────────────────────────────────────────────────
command -v docker >/dev/null 2>&1 || die "docker is required"
docker inspect -f '{{.State.Running}}' "${MYSQL_CONTAINER}" 2>/dev/null | grep -q true \
  || die "mysql container '${MYSQL_CONTAINER}' is not running"

# The password is read from the running container's own environment so it never
# has to be written into this script or the shell history.
MYSQL_PASSWORD="$(docker exec "${MYSQL_CONTAINER}" printenv MYSQL_ROOT_PASSWORD 2>/dev/null || true)"
if [ -z "${MYSQL_PASSWORD}" ]; then
  # Fall back to the host .env if the container does not export it.
  ENV_FILE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/.env"
  if [ -f "${ENV_FILE}" ]; then
    MYSQL_PASSWORD="$(grep -E '^MYSQL_ROOT_PASSWORD=' "${ENV_FILE}" | head -1 | cut -d= -f2-)"
  fi
fi
[ -n "${MYSQL_PASSWORD}" ] || die "could not determine MYSQL_ROOT_PASSWORD"

mkdir -p "${STAMP_DIR}"
log "backup target: ${STAMP_DIR}"

# ── 1. Database dump ─────────────────────────────────────────────────────────
log "dumping database '${MYSQL_DATABASE}' …"
# --single-transaction keeps the dump consistent without locking InnoDB tables.
# --routines/--triggers/--events carry the stored-program surface.
docker exec -e MYSQL_PWD="${MYSQL_PASSWORD}" "${MYSQL_CONTAINER}" \
  mysqldump -uroot \
    --single-transaction \
    --quick \
    --routines --triggers --events \
    --set-gtid-purged=OFF \
    "${MYSQL_DATABASE}" \
  | gzip -9 > "${STAMP_DIR}/database.sql.gz"

DB_SIZE="$(du -h "${STAMP_DIR}/database.sql.gz" | cut -f1)"
log "database dump written (${DB_SIZE})"

# ── 2. Uploads volume ────────────────────────────────────────────────────────
if docker inspect "${UPLOADS_CONTAINER}" >/dev/null 2>&1; then
  log "archiving uploads from '${UPLOADS_CONTAINER}:${UPLOADS_PATH}' …"
  docker exec "${UPLOADS_CONTAINER}" tar -cf - -C "$(dirname "${UPLOADS_PATH}")" "$(basename "${UPLOADS_PATH}")" \
    2>/dev/null | gzip -9 > "${STAMP_DIR}/uploads.tar.gz" || {
      log "WARNING: uploads archive failed — the database dump is still valid"
      rm -f "${STAMP_DIR}/uploads.tar.gz"
    }
  [ -f "${STAMP_DIR}/uploads.tar.gz" ] && log "uploads archive written ($(du -h "${STAMP_DIR}/uploads.tar.gz" | cut -f1))"
else
  log "WARNING: uploads container '${UPLOADS_CONTAINER}' not found — skipping the uploads archive"
fi

# ── 3. Manifest ──────────────────────────────────────────────────────────────
cat > "${STAMP_DIR}/MANIFEST.txt" <<EOF
backup-timestamp: ${TIMESTAMP}
database:          ${MYSQL_DATABASE}
mysql-container:   ${MYSQL_CONTAINER}
uploads-container: ${UPLOADS_CONTAINER}
uploads-path:      ${UPLOADS_PATH}
database-dump:     database.sql.gz
uploads-archive:   uploads.tar.gz
EOF

# ── 4. Retention ─────────────────────────────────────────────────────────────
log "pruning archives older than ${RETENTION_DAYS} days …"
find "${BACKUP_DIR}" -mindepth 1 -maxdepth 1 -type d -mtime "+${RETENTION_DAYS}" -print -exec rm -rf {} + 2>/dev/null || true

log "backup complete: ${STAMP_DIR}"
