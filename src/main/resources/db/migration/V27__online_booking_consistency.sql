ALTER TABLE online_request ADD CONSTRAINT online_booking_consistency
    CHECK ((state = 'ACCEPTED') = (booking_id IS NOT NULL));
