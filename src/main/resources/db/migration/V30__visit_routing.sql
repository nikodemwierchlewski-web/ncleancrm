ALTER TABLE booking ADD COLUMN route_district_id bigint REFERENCES district(id);
UPDATE booking b SET route_district_id=q.district_id FROM online_request q WHERE q.booking_id=b.id;
CREATE TABLE visit_routing (
 id int PRIMARY KEY CHECK(id=1),
 travel int NOT NULL DEFAULT 0 CHECK(travel BETWEEN 0 AND 240),
 setup int NOT NULL DEFAULT 0 CHECK(setup BETWEEN 0 AND 120),
 pack int NOT NULL DEFAULT 0 CHECK(pack BETWEEN 0 AND 120),
 version bigint NOT NULL DEFAULT 0
);
INSERT INTO visit_routing(id) VALUES(1);
CREATE TABLE nearby_district (
 a bigint REFERENCES district(id), b bigint REFERENCES district(id),
 PRIMARY KEY(a,b), CHECK(a<b)
);
CREATE VIEW visit_window AS
 SELECT b.id,b.day,b.starts,b.day+b.starts AS begins,
        b.day+b.starts+greatest(1,ceil(sum(coalesce(i.standard_work_minutes,
          CASE WHEN s.unit=i.unit THEN s.minutes*i.quantity END,30))))*interval '1 minute' AS ends,
        b.route_district_id AS area,
        (b.status='PLANNED' AND b.removed_at IS NULL AND NOT b.historical) AS planned
 FROM booking b LEFT JOIN booking_item i ON i.booking_id=b.id
 LEFT JOIN service_definition s ON s.id=i.service_id
 GROUP BY b.id;
