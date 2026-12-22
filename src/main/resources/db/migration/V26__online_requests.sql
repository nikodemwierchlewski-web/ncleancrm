CREATE TABLE online_hours (
 weekday int PRIMARY KEY CHECK(weekday BETWEEN 1 AND 7),
 opens time NOT NULL, closes time NOT NULL CHECK(closes>opens), enabled boolean NOT NULL DEFAULT false
);
INSERT INTO online_hours(weekday,opens,closes) SELECT i,'09:00','17:00' FROM generate_series(1,7) i;
CREATE TABLE online_request (
 id bigserial PRIMARY KEY, token uuid UNIQUE NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
 customer_name varchar(120) NOT NULL, phone varchar(20) NOT NULL, address varchar(240) NOT NULL,
 district_id bigint NOT NULL REFERENCES district, service_id bigint NOT NULL REFERENCES service_definition,
 quantity numeric(6,2) NOT NULL CHECK(quantity>0), requested timestamp, photo bytea,
 state text NOT NULL DEFAULT 'WAITING' CHECK(state IN ('WAITING','ACCEPTED','DECLINED')),
 booking_id bigint UNIQUE REFERENCES booking, CHECK(requested IS NULL OR photo IS NOT NULL)
);
CREATE INDEX online_queue ON online_request(state,created_at);
