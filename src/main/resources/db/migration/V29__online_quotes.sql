ALTER TABLE online_request ADD COLUMN revision integer NOT NULL DEFAULT 0 CHECK (revision >= 0);
-- Revision zero preserves the customer's original scope for retries.
CREATE TABLE online_quote_line (
 request_id bigint NOT NULL REFERENCES online_request(id),
 revision integer NOT NULL CHECK (revision >= 0),
 service_id bigint NOT NULL REFERENCES service_definition(id),
 name varchar(120) NOT NULL, unit varchar(20) NOT NULL,
 quantity numeric(6,2) NOT NULL CHECK (quantity > 0),
 base numeric(12,2) NOT NULL CHECK (base >= 0),
 price numeric(12,2) NOT NULL CHECK (price >= 0),
 PRIMARY KEY(request_id,revision,service_id)
);
