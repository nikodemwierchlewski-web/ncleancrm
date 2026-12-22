-- Owner confirmations only. Copying a draft never records a contact.
CREATE TABLE visit_followup (
    booking_id bigint NOT NULL REFERENCES booking(id) ON DELETE CASCADE,
    kind text NOT NULL CHECK (kind IN ('CARE','REVIEW')),
    confirmation uuid NOT NULL UNIQUE,
    recorded_at timestamptz NOT NULL DEFAULT current_timestamp,
    PRIMARY KEY (booking_id,kind)
);
