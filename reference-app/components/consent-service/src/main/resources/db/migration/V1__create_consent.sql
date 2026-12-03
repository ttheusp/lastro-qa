CREATE TABLE consent (
    id                     VARCHAR(36)    PRIMARY KEY,
    type                   VARCHAR(20)    NOT NULL,
    status                 VARCHAR(30)    NOT NULL,
    max_amount_per_payment NUMERIC(18, 2) NOT NULL,
    expiration_date_time   TIMESTAMP      NOT NULL,
    created_at             TIMESTAMPTZ    NOT NULL,
    updated_at             TIMESTAMPTZ    NOT NULL
);

CREATE INDEX idx_consent_status_created_at ON consent (status, created_at);
