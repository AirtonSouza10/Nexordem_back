-- Fase 4: migracao dos modelos antigos de e-mail para os templates e campanhas do evento no editor visual.

-- modelo antigo de onde o template veio (a migracao e idempotente por esta ligacao)
ALTER TABLE mailing_template
    ADD COLUMN legado_modelo_id BIGINT REFERENCES modelo_email (id) ON DELETE SET NULL;
CREATE INDEX idx_mailing_template_legado ON mailing_template (legado_modelo_id);

-- modelo antigo ja migrado: continua guardado, mas sai da escolha dos e-mails automaticos
ALTER TABLE modelo_email
    ADD COLUMN migrado_em  TIMESTAMP,
    ADD COLUMN template_id BIGINT REFERENCES mailing_template (id) ON DELETE SET NULL;

-- campanha do evento feita no editor visual (documento completo, sem o layout padrao)
ALTER TABLE envio_email
    ADD COLUMN visual      BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN editor_json TEXT,
    ADD COLUMN pre_header  VARCHAR(250),
    ADD COLUMN template_id BIGINT REFERENCES mailing_template (id) ON DELETE SET NULL;
