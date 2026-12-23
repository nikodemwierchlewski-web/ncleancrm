#!/bin/sh
set -eu
umask 077
export PGHOST=postgres PGPORT=5432 PGUSER=crm_bootstrap PGDATABASE=nclean_crm
PGPASSWORD="$(cat /run/secrets/postgres_admin_password)"
export PGPASSWORD

fail() { echo "$*" >&2; exit 1; }

backup() {
    # mktemp reserves a unique name; incomplete files are never called .dump.
    temporary=$(mktemp "/backups/${1:-nclean}-$(date +%Y%m%d-%H%M%S)-XXXXXX.partial")
    trap 'rm -f "$temporary"' EXIT HUP INT TERM
    # Photos make most of the copy; this method is many times faster on them than the default one.
    pg_dump --format=custom --compress=zstd:1 --no-owner --no-acl --file="$temporary"
    pg_restore --list "$temporary" >/dev/null
    name=$(basename "$temporary" .partial).dump
    cd /backups
    mv "$temporary" "$name"
    sha256sum "$name" > "$name.sha256"
    echo "Backup verified: $name (database, service photos and receipts)."
}

# Only these names are ever removed; copies made by hand stay.
automatic() { ls /backups | grep -E '^auto-[0-9]{8}-[0-9]{6}-[A-Za-z0-9]{6}\.dump$' | sort -r; }
remove() { rm -f "/backups/$1" "/backups/$1.sha256"; }

rotate() {
    # The three newest and the last one from each of the four newest weeks.
    count=0 weeks=0 previous=
    for name in $(automatic); do
        day=${name#auto-}
        week=$(date -d "${day%%-*}" +%G%V)
        count=$((count + 1))
        keep=no
        [ "$count" -gt 3 ] || keep=yes
        if [ "$week" != "$previous" ]; then
            previous=$week
            weeks=$((weeks + 1))
            [ "$weeks" -gt 4 ] || keep=yes
        fi
        [ "$keep" = yes ] || remove "$name"
    done
}

fits() {
    # Zero is a folder that does not tell its free space.
    free=$(($(stat -f -c '%a * %S / 1024' /backups)))
    [ "$free" -eq 0 ] || [ "$free" -gt "$1" ]
}

auto() {
    # The first copy waits, so that an update can finish its migrations. A failure never stops the loop.
    rm -f /backups/auto-*.partial
    pause=${AUTO_FIRST:-300}
    while sleep "$pause"; do
        pause=${AUTO_PAUSE:-600}
        ls /backups | grep -q "^auto-$(date +%Y%m%d)-.*\.dump\.sha256$" || sh "$0" auto-once \
            || echo 'No automatic backup yet; the next attempt follows in a few minutes.' >&2
    done
}

case "${1:-}" in
  backup) backup ;;
  auto) auto ;;
  auto-once)
    size=$(psql -At -v ON_ERROR_STOP=1 -c "SELECT CASE WHEN to_regclass('public.booking') IS NULL THEN 0 ELSE pg_database_size(current_database())/1024 END")
    [ "$size" -gt 0 ] || exit 0
    # A full disk would also stop the live database, so older automatic copies make room first. Two always stay.
    until fits $((size * 3 / 2 + ${AUTO_RESERVE:-1048576})); do
      oldest=$(automatic | tail -n +3 | tail -n 1)
      [ -n "$oldest" ] || fail 'Automatic backup skipped: not enough free disk space.'
      remove "$oldest"
    done
    backup auto
    rotate
    ;;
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
    if [ "$1" != restore-test ]; then
      # An older copy could let a lost phone in again, so after a restore every device asks for the password once.
      psql -q -d "$target" -v ON_ERROR_STOP=1 -c "DO \$\$ BEGIN IF to_regclass('public.owner_device_secret') IS NOT NULL THEN UPDATE owner_device_secret SET secret=gen_random_uuid(); END IF; END \$\$;"
    fi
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
  *) fail 'Use backup, auto, restore-test, import-empty or rollback.' ;;
esac
