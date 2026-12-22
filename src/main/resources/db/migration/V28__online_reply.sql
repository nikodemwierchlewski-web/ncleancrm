ALTER TABLE online_request DROP CONSTRAINT online_request_state_check;
ALTER TABLE online_request ADD CONSTRAINT online_request_state_check
    CHECK (state IN ('WAITING','AWAITING_REPLY','ACCEPTED','DECLINED'));
