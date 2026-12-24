-- Uprawnienia kont w bazie CRM. Uruchamia administrator PostgreSQL w bazie CRM:
-- raz po crm-konta.sql i ponownie po każdym odtworzeniu kopii, bo kopia nie zawiera uprawnień.
--   sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d nclean_crm -f crm-uprawnienia.sql

SELECT format('REVOKE ALL ON DATABASE %I FROM PUBLIC', current_database()) \gexec
SELECT format('GRANT CONNECT ON DATABASE %I TO nclean_crm_runtime, nclean_crm_backup, nclean_crm_restore', current_database()) \gexec
GRANT USAGE ON SCHEMA public TO nclean_crm_runtime, nclean_crm_backup;

-- Tabele, które już są.
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO nclean_crm_runtime;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO nclean_crm_runtime;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO nclean_crm_backup;
GRANT SELECT ON ALL SEQUENCES IN SCHEMA public TO nclean_crm_backup;

-- Tabele, które dopiero założy migrator przy następnych wersjach.
ALTER DEFAULT PRIVILEGES FOR ROLE nclean_crm_migrator IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO nclean_crm_runtime;
ALTER DEFAULT PRIVILEGES FOR ROLE nclean_crm_migrator IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO nclean_crm_runtime;
ALTER DEFAULT PRIVILEGES FOR ROLE nclean_crm_migrator IN SCHEMA public GRANT SELECT ON TABLES TO nclean_crm_backup;
ALTER DEFAULT PRIVILEGES FOR ROLE nclean_crm_migrator IN SCHEMA public GRANT SELECT ON SEQUENCES TO nclean_crm_backup;
