-- Paint polishing and correction. The prices are the lowest ones on the website, the owner quotes every car individually.
-- The time is an estimate until the owner changes it. Clients do not see it, because these services are quoted before booking.
-- A similar service or category, also a removed one, means the owner has already decided about it.
INSERT INTO service_category(name)
SELECT 'Polerowanie lakieru'
WHERE NOT EXISTS (SELECT 1 FROM service_category WHERE name ~* 'lakier')
  AND NOT EXISTS (SELECT 1 FROM service_definition WHERE name ~* 'lakier');
INSERT INTO service_definition(category_id,name,unit,price,minutes,callback_months)
SELECT c.id,n.name,'szt.',n.price,n.minutes,12
FROM (VALUES ('Polerowanie lakieru, jeden etap',800,300),('Korekta lakieru',1500,540)) AS n(name,price,minutes)
JOIN service_category c ON c.id=(SELECT min(id) FROM service_category WHERE name='Polerowanie lakieru' AND removed_at IS NULL)
WHERE NOT EXISTS (SELECT 1 FROM service_definition WHERE name ~* 'lakier');
