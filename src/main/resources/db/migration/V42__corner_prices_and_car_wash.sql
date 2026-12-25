-- Corner sofa prices given by the owner for the website. A price that somebody has already changed stays.
UPDATE service_definition s SET price=n.published,version=s.version+1
FROM (VALUES
    ('Narożnik',120,250),
    ('Narożnik duży',160,300),
    ('Narożnik w kształcie U',180,350)
) AS n(name,earlier,published)
WHERE s.name=n.name AND s.price=n.earlier AND s.removed_at IS NULL;

-- Rinseless car wash. Price 0 means the service is quoted individually. The time is an estimate until the owner changes it.
-- A similar service or category, also a removed one, means the owner has already decided about it.
INSERT INTO service_category(name)
SELECT 'Mycie samochodów'
WHERE NOT EXISTS (SELECT 1 FROM service_category WHERE name ~* 'myci')
  AND NOT EXISTS (SELECT 1 FROM service_definition WHERE name ~* 'myci.*(aut|samoch)');
INSERT INTO service_definition(category_id,name,unit,price,minutes,callback_months)
SELECT c.id,'Mycie samochodu z zewnątrz','szt.',0,90,4
FROM service_category c
WHERE c.id=(SELECT min(id) FROM service_category WHERE name='Mycie samochodów' AND removed_at IS NULL)
  AND NOT EXISTS (SELECT 1 FROM service_definition WHERE name ~* 'myci.*(aut|samoch)');
