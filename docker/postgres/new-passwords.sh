#!/bin/sh
set -eu

# The program folder with the old passwords is gone, the database stayed. Run inside its own container,
# where the local socket needs no password. Only the passwords change.
ADMIN_PASSWORD="$(cat /run/secrets/postgres_admin_password)"
APP_PASSWORD="$(cat /run/secrets/crm_db_password)"
export ADMIN_PASSWORD APP_PASSWORD
psql --quiet --no-psqlrc --set=ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'SQL'
\getenv admin_password ADMIN_PASSWORD
\getenv app_password APP_PASSWORD
BEGIN;
ALTER ROLE crm_bootstrap PASSWORD :'admin_password';
ALTER ROLE crm_dev PASSWORD :'app_password';
COMMIT;
SQL
