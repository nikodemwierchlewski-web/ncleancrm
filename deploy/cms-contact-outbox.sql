-- Run in the CMS database, never in the CRM database. Assign grants separately.
CREATE TABLE nclean_contact_outbox (
  id uuid PRIMARY KEY,
  submitted_at timestamptz NOT NULL DEFAULT current_timestamp,
  customer_name varchar(120) NOT NULL,
  phone varchar(30) NOT NULL,
  email varchar(254) NOT NULL,
  offer varchar(160) NOT NULL,
  message varchar(4000) NOT NULL,
  origin varchar(220) NOT NULL DEFAULT ''
);
-- A queue created before stage 16 needs only this line, run before the new CMS and CRM start:
-- ALTER TABLE nclean_contact_outbox ADD COLUMN IF NOT EXISTS origin varchar(220) NOT NULL DEFAULT '';
CREATE INDEX nclean_outbox_order ON nclean_contact_outbox(submitted_at,id);
-- The website keeps the contact from every message here as well. The date lets the owner delete old ones, see deploy/PUBLIKACJA.md.
ALTER TABLE IF EXISTS email_clients ADD COLUMN IF NOT EXISTS created_at timestamptz NOT NULL DEFAULT current_timestamp;
