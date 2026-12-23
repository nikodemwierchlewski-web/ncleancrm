-- Part of the signature of logins kept on the owner's own devices.
-- "Wyloguj wszystkie urządzenia" draws a new value, so every remembered login stops working at once.
CREATE TABLE owner_device_secret (
    id smallint PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    secret uuid NOT NULL DEFAULT gen_random_uuid()
);
INSERT INTO owner_device_secret DEFAULT VALUES;
