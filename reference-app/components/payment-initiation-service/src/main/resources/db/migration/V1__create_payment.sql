CREATE TABLE payment (
    id               VARCHAR(36)    PRIMARY KEY,
    consent_id       VARCHAR(36)    NOT NULL,
    amount           NUMERIC(18, 2) NOT NULL,
    currency         VARCHAR(3)     NOT NULL,
    creditor_name    VARCHAR(140)   NOT NULL,
    creditor_account VARCHAR(40)    NOT NULL,
    status           VARCHAR(30)    NOT NULL,
    status_reason    VARCHAR(60),
    end_to_end_id    VARCHAR(32)    NOT NULL,
    idempotency_key  VARCHAR(100)   NOT NULL,
    settled_at       TIMESTAMPTZ,
    created_at       TIMESTAMPTZ    NOT NULL,
    updated_at       TIMESTAMPTZ    NOT NULL
);
