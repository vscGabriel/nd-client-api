CREATE TABLE customer (
    client_code UUID PRIMARY KEY,
    full_name VARCHAR(200) NOT NULL,
    document_number VARCHAR(11) NOT NULL UNIQUE,
    mobile_number VARCHAR(20) NOT NULL,
    created_user VARCHAR(100) NOT NULL,
    created_date TIMESTAMPTZ NOT NULL,
    last_updated_user VARCHAR(100) NOT NULL,
    last_updated_date TIMESTAMPTZ NOT NULL,
    active BOOLEAN NOT NULL
);
CREATE INDEX idx_customer_document_active ON customer (document_number, active);
