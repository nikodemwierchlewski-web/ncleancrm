CREATE TABLE contact_inquiry (
    id uuid PRIMARY KEY,
    submitted_at timestamptz NOT NULL,
    customer_name varchar(120) NOT NULL,
    phone varchar(30) NOT NULL,
    email varchar(254) NOT NULL,
    offer varchar(160) NOT NULL,
    message varchar(4000) NOT NULL,
    state text NOT NULL DEFAULT 'WAITING' CHECK (state IN ('WAITING','AWAITING_REPLY','CLOSED')),
    revision integer NOT NULL DEFAULT 0
);
CREATE INDEX contact_inquiry_open ON contact_inquiry (submitted_at DESC,id)
    WHERE state <> 'CLOSED';
CREATE INDEX contact_inquiry_closed ON contact_inquiry (submitted_at DESC,id)
    WHERE state = 'CLOSED';
