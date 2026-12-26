-- Paint times given by the owner: one stage takes 8-10 hours, a correction 2-3 days. The longer end is used, so nobody books
-- an hour in the middle of the work. 1440 minutes is the longest time the catalogue accepts: three days of eight hours.
-- A time that somebody has already changed stays.
UPDATE service_definition SET minutes=600,version=version+1
WHERE name='Polerowanie lakieru, jeden etap' AND minutes=300 AND removed_at IS NULL;
UPDATE service_definition SET minutes=1440,version=version+1
WHERE name='Korekta lakieru' AND minutes=540 AND removed_at IS NULL;
