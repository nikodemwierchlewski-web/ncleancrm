-- Where an inquiry came from and the first page of that visit. The customer card keeps its own, separate source.
ALTER TABLE contact_inquiry
    ADD COLUMN channel varchar(12) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (channel IN ('GOOGLE_SEO','GOOGLE_MAPS','GOOGLE_ADS','SEARCH','META','WEBSITE','DIRECT','UNKNOWN')),
    ADD COLUMN landing varchar(200) CHECK (landing LIKE '/%');
ALTER TABLE online_request
    ADD COLUMN channel varchar(12) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (channel IN ('GOOGLE_SEO','GOOGLE_MAPS','GOOGLE_ADS','SEARCH','META','WEBSITE','DIRECT','UNKNOWN')),
    ADD COLUMN landing varchar(200) CHECK (landing LIKE '/%');
-- Existing GOOGLE cards stay as they are, because nobody recorded which Google service it was.
ALTER TABLE crm_customer DROP CONSTRAINT crm_customer_source_check;
ALTER TABLE crm_customer ADD CONSTRAINT crm_customer_source_check
    CHECK (source IN ('UNKNOWN','GOOGLE_SEO','GOOGLE_MAPS','GOOGLE_ADS','GOOGLE','FACEBOOK','REFERRAL','OLX','OTHER'));
