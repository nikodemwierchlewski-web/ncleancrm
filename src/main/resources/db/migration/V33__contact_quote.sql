ALTER TABLE online_request ADD COLUMN contact_id uuid UNIQUE REFERENCES contact_inquiry(id);
