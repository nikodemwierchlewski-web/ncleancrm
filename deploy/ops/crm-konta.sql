-- Konta i pusta baza CRM. Uruchamia raz administrator PostgreSQL 17, przed pierwszym startem CRM:
--   sudo -u postgres psql -X -v ON_ERROR_STOP=1 -f crm-konta.sql
--   sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d nclean_crm -f crm-uprawnienia.sql
-- Potem nadaj hasła w psql: \password nclean_crm_migrator i tak samo pozostałym trzem kontom.
-- Haseł nie wpisuj do tego pliku ani do poleceń.

CREATE ROLE nclean_crm_migrator LOGIN;                                      -- właściciel bazy, zakłada i zmienia tabele
CREATE ROLE nclean_crm_runtime LOGIN;                                       -- program na co dzień, bez zmiany tabel
CREATE ROLE nclean_crm_backup LOGIN;                                        -- kopie, tylko odczyt
CREATE ROLE nclean_crm_restore LOGIN CREATEDB IN ROLE nclean_crm_migrator;  -- odtworzenie kopii do nowej bazy

-- Polska kolejność liter. Bez niej Łukasz jest na liście klientów dopiero po Zofii.
CREATE DATABASE nclean_crm OWNER nclean_crm_migrator TEMPLATE template0 ENCODING 'UTF8'
    LOCALE 'C.UTF-8' LOCALE_PROVIDER icu ICU_LOCALE 'pl';
