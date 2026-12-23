#!/bin/sh
set -eu
umask 077
export PGHOST=postgres PGPORT=5432 PGUSER=crm_bootstrap PGDATABASE=nclean_crm
PGPASSWORD="$(cat /run/secrets/postgres_admin_password)"
export PGPASSWORD

fail() { echo "$*" >&2; exit 1; }

backup() {
    # mktemp reserves a unique name; incomplete files are never called .dump.
    temporary=$(mktemp /backups/nclean-$(date +%Y%m%d-%H%M%S)-XXXXXX.partial)
    trap 'rm -f "$temporary"' EXIT HUP INT TERM
    pg_dump --format=custom --no-owner --no-acl --file="$temporary"
    pg_restore --list "$temporary" >/dev/null
    name=$(basename "$temporary" .partial).dump
    cd /backups
    mv "$temporary" "$name"
    sha256sum "$name" > "$name.sha256"
    echo "Backup verified: $name (database, service photos and receipts)."
}

case "${1:-}" in
  backup) backup ;;
  restore-test|import-empty|rollback)
    case "${BACKUP_FILE:-}" in
      ''|*[!a-zA-Z0-9_.-]*|.*) fail 'Set BACKUP_FILE to a backup filename, without a path.' ;;
    esac
    cd /backups
    [ -f "$BACKUP_FILE" ] && [ -f "$BACKUP_FILE.sha256" ] || fail 'Backup or SHA-256 sidecar missing.'
    # Do not execute paths or options supplied in the sidecar.
    expected=$(cut -d ' ' -f1 "$BACKUP_FILE.sha256")
    [ "${#expected}" -eq 64 ] || fail 'Invalid checksum.'
    case "$expected" in *[!a-fA-F0-9]*) fail 'Invalid checksum.' ;; esac
    actual=$(sha256sum "$BACKUP_FILE" | cut -d ' ' -f1)
    [ "$expected" = "$actual" ] || fail 'Backup checksum mismatch; no database was changed.'
    pg_restore --list "$BACKUP_FILE" >/dev/null
    if [ "$1" = rollback ]; then
      # Orders entered since that backup stay in a fresh backup and in the renamed database.
      backup
      stamp=$(date +%Y%m%d_%H%M%S)
      target=nclean_restore_$stamp
      createdb --owner=crm_dev "$target"
      psql -q -d "$target" -v ON_ERROR_STOP=1 -c "REVOKE ALL ON DATABASE $target FROM PUBLIC; REVOKE CREATE ON SCHEMA public FROM PUBLIC; ALTER SCHEMA public OWNER TO crm_dev;"
    elif [ "$1" = restore-test ]; then
      target=${RESTORE_DATABASE:-}
      case "$target" in nclean_restore_?*) ;; *) fail 'Use a new nclean_restore_... database.' ;; esac
      case "$target" in *[!a-z0-9_]* ) fail 'Invalid database name.' ;; esac
      [ "${#target}" -le 63 ] || fail 'Database name is too long.'
      # Existing targets fail. Never --clean, DROP or restore over the live CRM.
      createdb --owner=crm_dev "$target"
    else
      target=nclean_crm
      count=$(psql -At -v ON_ERROR_STOP=1 -c "SELECT count(*) FROM information_schema.tables WHERE table_schema NOT IN ('pg_catalog','information_schema')")
      [ "$count" = 0 ] || fail 'Import refused: CRM database is not empty.'
    fi
    pg_restore --role=crm_dev --no-owner --no-acl --exit-on-error --single-transaction --dbname="$target" "$BACKUP_FILE"
    # A restored database has no statistics yet; without them the first screens take seconds.
    psql -q -d "$target" -v ON_ERROR_STOP=1 -c 'ANALYZE;'
    psql -d "$target" -v ON_ERROR_STOP=1 -c 'SELECT (SELECT count(*) FROM booking) AS orders, (SELECT count(*) FROM booking_photo) AS photos, (SELECT count(*) FROM fuel_receipt) AS receipts;'
    if [ "$1" = rollback ]; then
      # One transaction: either both names change or nothing does. Nothing is dropped.
      psql -q -d postgres -v ON_ERROR_STOP=1 -c "BEGIN; ALTER DATABASE nclean_crm RENAME TO nclean_before_rollback_$stamp; ALTER DATABASE $target RENAME TO nclean_crm; COMMIT;"
      echo "Data from $BACKUP_FILE is active again. The database used until now is kept as nclean_before_rollback_$stamp and in $name."
    else
      echo "Restore verified: $target. Check the data in the application before relying on this backup."
    fi
    ;;
  *) fail 'Use backup, restore-test, import-empty or rollback.' ;;
esac
