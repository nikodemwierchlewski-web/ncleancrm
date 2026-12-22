-- Services sold on nclean.pl that the catalogue did not have. Prices are the published "from" prices, times are estimates.
-- A similar service, also a switched off or removed one, means the owner has already decided about it.
INSERT INTO service_definition(category_id,name,unit,price,minutes,callback_months)
SELECT c.id,n.name,'szt.',n.price,n.minutes,n.months
FROM (VALUES
    (1,'Tapicerka meblowa','Poduszka tapicerowana',10,10,6,'poduszk'),
    (2,'Tapicerka meblowa','Gondola / wózek / fotelik',50,30,6,'gondol|wóz(ek|k)|fotelik'),
    (3,'Tapicerka samochodowa','Tylna kanapa auta',100,45,4,'tyln'),
    (4,'Tapicerka samochodowa','Dywanik samochodowy',25,10,4,'dywanik'),
    (5,'Tapicerka samochodowa','Wykładzina podłogowa auta',80,40,4,'podłog|wykładzin.*(aut|samoch)')
) AS n(position,category,name,price,minutes,months,pattern)
JOIN service_category c ON c.id=(SELECT min(id) FROM service_category WHERE name=n.category AND removed_at IS NULL)
WHERE NOT EXISTS (SELECT 1 FROM service_definition s WHERE s.name ~* n.pattern)
ORDER BY n.position;

-- The website and the owner give 200-300 for a pair. Only the untouched example price changes, saved visits keep their own.
UPDATE service_definition SET price=200,version=version+1
WHERE name='Polerowanie pary reflektorów' AND price=150 AND removed_at IS NULL;
