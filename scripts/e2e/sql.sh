#!/usr/bin/env bash
# Tiny SQL helper for the live E2E probes.
#   LAP_MYSQL  mysql container name      (default lap-mysql)
#   LAP_DB     database name             (default learning_portal)
# Prints tab-separated rows with no header, which is what the probes parse.
set -euo pipefail
CONTAINER="${LAP_MYSQL:-lap-mysql}"
DB="${LAP_DB:-learning_and_assessment_portal}"
PW="$(docker exec "$CONTAINER" printenv MYSQL_ROOT_PASSWORD)"
docker exec -i "$CONTAINER" env MYSQL_PWD="$PW" mysql -uroot -N -B "$DB" -e "$1"
