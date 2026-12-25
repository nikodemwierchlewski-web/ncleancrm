-- Car wash price and time given by the owner. The ceramic sealant lasts about three months, so the reminder comes then.
-- A service that somebody has already changed stays.
UPDATE service_definition SET price=150,minutes=60,callback_months=3,version=version+1
WHERE name='Mycie samochodu z zewnątrz' AND price=0 AND minutes=90 AND callback_months=4 AND removed_at IS NULL;
