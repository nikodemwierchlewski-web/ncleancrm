-- Clicks on the phone number on nclean.pl, as daily sums. No visitor, number, address or identifier is stored.
CREATE TABLE phone_click (
    day date NOT NULL,
    channel varchar(12) NOT NULL,
    landing varchar(200) NOT NULL DEFAULT '',
    clicks integer NOT NULL CHECK (clicks > 0),
    PRIMARY KEY (day,channel,landing)
);
