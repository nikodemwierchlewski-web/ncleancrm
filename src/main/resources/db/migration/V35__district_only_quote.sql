-- A preliminary quote needs only the district. A date chosen by the client and an accepted visit still need the address.
ALTER TABLE online_request ALTER COLUMN address DROP NOT NULL;
ALTER TABLE online_request ADD CONSTRAINT online_request_address
    CHECK (address IS NULL OR btrim(address)<>'');
ALTER TABLE online_request ADD CONSTRAINT online_request_address_required
    CHECK (address IS NOT NULL OR (requested IS NULL AND state<>'ACCEPTED'));
