-- Uploaded files and their processing state.
CREATE TABLE kakebo_upload (
    id                UUID PRIMARY KEY,
    original_filename VARCHAR(255) NOT NULL,
    storage_key       VARCHAR(512),          -- S3 object key; NULL once the original PDF is deleted
    status            VARCHAR(20)  NOT NULL, -- UPLOADED, PROCESSING, COMPLETED, FAILED
    error_message     VARCHAR(1000),
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_kakebo_upload_created_at ON kakebo_upload (created_at DESC);

-- One parsed paystub per upload. Amounts only; no names, SSNs or account numbers.
CREATE TABLE kakebo (
    id                          UUID PRIMARY KEY,
    upload_id                   UUID NOT NULL UNIQUE REFERENCES kakebo_upload (id) ON DELETE CASCADE,
    pay_begin_date              DATE,
    pay_end_date                DATE,
    pay_date                    DATE,
    gross_current               NUMERIC(12, 2) NOT NULL,
    fed_taxable_gross_current   NUMERIC(12, 2),
    total_taxes_current         NUMERIC(12, 2) NOT NULL,
    total_deductions_current    NUMERIC(12, 2) NOT NULL,
    net_pay_current             NUMERIC(12, 2),
    gross_ytd                   NUMERIC(12, 2) NOT NULL,
    fed_taxable_gross_ytd       NUMERIC(12, 2),
    total_taxes_ytd             NUMERIC(12, 2) NOT NULL,
    total_deductions_ytd        NUMERIC(12, 2) NOT NULL,
    net_pay_ytd                 NUMERIC(12, 2),
    validation_ok               BOOLEAN NOT NULL,
    validation_message          VARCHAR(1000),
    created_at                  TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_kakebo_pay_date ON kakebo (pay_date DESC);

CREATE TABLE kakebo_line_item (
    id             BIGSERIAL PRIMARY KEY,
    kakebo_id     UUID NOT NULL REFERENCES kakebo (id) ON DELETE CASCADE,
    sort_order     INT NOT NULL,
    category       VARCHAR(30)  NOT NULL,
    code           VARCHAR(40)  NOT NULL,
    description    VARCHAR(255) NOT NULL,
    current_amount NUMERIC(12, 2) NOT NULL,
    ytd_amount     NUMERIC(12, 2) NOT NULL
);
CREATE INDEX idx_line_item_kakebo ON kakebo_line_item (kakebo_id);
