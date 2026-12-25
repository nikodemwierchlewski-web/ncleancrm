-- The catalogue starts from the "from" prices published on nclean.pl, because clients now see them in the calendar.
-- Only an untouched example price from V3 changes. Prices set by the owner, saved visits and quotes stay as they are.
UPDATE service_definition s SET price=n.published,version=s.version+1
FROM (VALUES
    ('Krzesło tapicerowane',30,15),
    ('Fotel',90,70),
    ('Kanapa / sofa',180,120),
    ('Narożnik',250,120),
    ('Materac jednostronnie',120,80),
    ('Fotel samochodowy',60,50),
    ('Komplet siedzeń',250,200),
    ('Całe wnętrze samochodu',400,300)
) AS n(name,example,published)
WHERE s.name=n.name AND s.price=n.example AND s.removed_at IS NULL;

-- The website sells corner sofas in three sizes. "Narożnik" stays as the small one, the other two follow its settings.
-- An owner with a different corner price, or with a size already in the catalogue, has decided about it.
INSERT INTO service_definition(category_id,name,unit,price,minutes,callback_months)
SELECT s.category_id,n.name,s.unit,n.price,s.minutes+n.extra,s.callback_months
FROM (VALUES (1,'Narożnik duży',160,30),(2,'Narożnik w kształcie U',180,60)) AS n(position,name,price,extra)
JOIN service_definition s ON s.id=(SELECT min(id) FROM service_definition WHERE name='Narożnik' AND price=120 AND active AND removed_at IS NULL)
WHERE NOT EXISTS (SELECT 1 FROM service_definition WHERE name ~* 'narożnik' AND name ~* 'duż|kształ')
ORDER BY n.position;
