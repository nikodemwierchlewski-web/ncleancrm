ALTER TABLE service_definition ADD COLUMN callback_months int NOT NULL DEFAULT 6 CHECK(callback_months BETWEEN 1 AND 60);
UPDATE service_definition s SET callback_months=CASE
    WHEN c.name='Tapicerka samochodowa' THEN 4
    WHEN c.name='Polerowanie reflektorów' THEN 12
    WHEN lower(s.name) LIKE '%wykładzin%' THEN 3
    ELSE 6 END
FROM service_category c WHERE c.id=s.category_id;
ALTER TABLE crm_customer ADD COLUMN callbacks_paused boolean NOT NULL DEFAULT false;
ALTER TABLE crm_customer ADD COLUMN callback_set_on date;
UPDATE crm_customer SET callback_set_on=last_contact WHERE contact_due IS NOT NULL;
ALTER TABLE customer_contact ALTER COLUMN next_on DROP NOT NULL;
ALTER TABLE customer_contact ADD COLUMN outcome text NOT NULL DEFAULT 'CONTACT'
    CHECK(outcome IN ('CONTACT','INTERESTED','NO_ANSWER','DECLINED','SNOOZE','PAUSE','RESUME'));
CREATE INDEX customer_contact_history ON customer_contact(customer_id,id DESC);
CREATE INDEX callback_completed ON booking(customer_id,day DESC,id DESC)
 WHERE status='DONE' AND removed_at IS NULL;

-- Take the most recent performance of each service, then one reminder per customer.
CREATE VIEW callback_schedule AS
WITH latest AS (
 SELECT DISTINCT ON (b.customer_id,i.service_id)
    b.customer_id,b.id AS booking_id,b.day AS last_day,i.name AS service_name,
    (b.day+make_interval(months=>s.callback_months))::date AS automatic_due
 FROM booking b JOIN booking_item i ON i.booking_id=b.id
 JOIN service_definition s ON s.id=i.service_id
 JOIN service_category g ON g.id=s.category_id
 WHERE b.status='DONE' AND b.removed_at IS NULL AND b.customer_id IS NOT NULL
   AND s.active AND s.removed_at IS NULL AND g.removed_at IS NULL
 ORDER BY b.customer_id,i.service_id,b.day DESC,b.starts DESC,b.id DESC
), ranked AS (
 SELECT DISTINCT ON (customer_id) * FROM latest ORDER BY customer_id,automatic_due,booking_id DESC,service_name
)
SELECT c.id,c.name,c.phone,c.version,r.booking_id,r.last_day,r.service_name,
 CASE WHEN c.contact_due IS NOT NULL AND NOT EXISTS (
   SELECT 1 FROM booking newer WHERE newer.customer_id=c.id AND newer.status='DONE'
    AND newer.removed_at IS NULL AND newer.day>c.callback_set_on)
 THEN c.contact_due ELSE r.automatic_due END AS due
FROM ranked r JOIN crm_customer c ON c.id=r.customer_id
WHERE c.active AND NOT c.callbacks_paused;
