-- Run in the CMS database, never in the CRM database. Assign grants separately.
CREATE TABLE nclean_contact_outbox (
  id uuid PRIMARY KEY,
  submitted_at timestamptz NOT NULL DEFAULT current_timestamp,
  customer_name varchar(120) NOT NULL,
  phone varchar(30) NOT NULL,
  email varchar(254) NOT NULL,
  offer varchar(160) NOT NULL,
  message varchar(4000) NOT NULL
);
CREATE INDEX nclean_outbox_order ON nclean_contact_outbox(submitted_at,id);
