-- Personal data can be removed on the owner's request. Dates, prices and sales sources stay for reports.
ALTER TABLE crm_customer ADD COLUMN erased_at timestamptz;
ALTER TABLE contact_inquiry ADD COLUMN erased_at timestamptz;
ALTER TABLE online_request ADD COLUMN erased_at timestamptz;
ALTER TABLE online_request DROP CONSTRAINT online_request_check;
ALTER TABLE online_request ADD CONSTRAINT online_request_photo
    CHECK (requested IS NULL OR photo IS NOT NULL OR erased_at IS NOT NULL);
-- What was removed and when, without names or numbers. Needed to repeat the removal after restoring an older backup.
CREATE TABLE data_erasure (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kind varchar(8) NOT NULL CHECK (kind IN ('CUSTOMER','OLD')),
    customer_id bigint REFERENCES crm_customer(id),
    received_before date,
    entries integer NOT NULL CHECK (entries >= 0),
    actor varchar(120) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK ((kind = 'CUSTOMER') = (customer_id IS NOT NULL) AND (kind = 'OLD') = (received_before IS NOT NULL))
);
