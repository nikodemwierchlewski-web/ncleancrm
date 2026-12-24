-- Konta pomocnicze i uprawnienia w bazie strony (CMS). Uruchamia administrator PostgreSQL w bazie strony:
-- przed pierwszą kopią, po deploy/cms-contact-outbox.sql i po każdym odtworzeniu kopii.
--   sudo -u postgres psql -X -v ON_ERROR_STOP=1 -d nclean_cms -f strona-uprawnienia.sql
-- Najpierw wpisz konto, którym łączy się strona (SPRING_DATASOURCE_USERNAME):
\set strona cms_app

SELECT format('CREATE ROLE %I LOGIN %s', konto, dodatek)
FROM (VALUES ('crm_contact_reader', ''),            -- CRM pobiera nim zapytania z formularza
             ('nclean_cms_backup', ''),             -- kopie, tylko odczyt
             ('nclean_cms_restore', 'CREATEDB')     -- odtworzenie kopii do nowej bazy
     ) AS nowe(konto, dodatek)
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = konto) \gexec
-- Nowym kontom nadaj hasła w psql poleceniem \password. Nie wpisuj ich do tego pliku.

GRANT USAGE ON SCHEMA public TO :"strona", crm_contact_reader, nclean_cms_backup;
SELECT polecenie
FROM (VALUES (format('GRANT INSERT ON public.nclean_contact_outbox TO %I', :'strona')),
             ('GRANT SELECT, DELETE ON public.nclean_contact_outbox TO crm_contact_reader')) AS kolejka(polecenie)
WHERE to_regclass('public.nclean_contact_outbox') IS NOT NULL \gexec

-- Kopia musi widzieć każdą tabelę, także dodaną później. Inaczej od tej nocy kopie strony przestają powstawać.
GRANT SELECT ON ALL TABLES IN SCHEMA public TO nclean_cms_backup;
GRANT SELECT ON ALL SEQUENCES IN SCHEMA public TO nclean_cms_backup;
