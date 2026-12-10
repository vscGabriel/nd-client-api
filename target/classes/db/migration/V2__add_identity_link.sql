-- Clientes anteriores à integração permanecem sem identidade até serem vinculados.
ALTER TABLE customer ADD COLUMN identity_subject UUID;
ALTER TABLE customer ADD COLUMN email VARCHAR(254);

CREATE UNIQUE INDEX uk_customer_identity_subject ON customer (identity_subject)
    WHERE identity_subject IS NOT NULL;
CREATE UNIQUE INDEX uk_customer_email_normalized ON customer (lower(email))
    WHERE email IS NOT NULL;
