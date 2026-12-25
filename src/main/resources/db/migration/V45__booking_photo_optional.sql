-- A client may choose an hour without a photo. The owner accepts every visit anyway and can ask for the photo then.
ALTER TABLE online_request DROP CONSTRAINT online_request_photo;
