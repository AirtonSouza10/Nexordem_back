-- Hub de sistemas (Fase 2B): cadastros, modelos e auditoria passam a ser de cada empresa.
-- Itens que eram "do sistema todo" (unidade nula) passam a ser da OAB/DF (empresa 1). Os de fabrica
-- (certificado_template.fabrica, mailing_template.sistema) ficam sem empresa: compartilhados e so leitura.
-- Volta: db/rollback/V34__hub_cadastros_por_empresa.sql

-- ---------------------------------------------------------------- tipos de pessoa
ALTER TABLE tipo_pessoa ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE tipo_pessoa SET empresa_id = 1;
ALTER TABLE tipo_pessoa ALTER COLUMN empresa_id SET NOT NULL;

-- a pessoa aponta para o tipo da propria empresa (empresa_id + codigo)
ALTER TABLE pessoa DROP CONSTRAINT fk_pessoa_tipo;
ALTER TABLE tipo_pessoa DROP CONSTRAINT uk_tipo_pessoa_codigo;
DROP INDEX uk_tipo_pessoa_nome;
ALTER TABLE tipo_pessoa ADD CONSTRAINT uk_tipo_pessoa_empresa_codigo UNIQUE (empresa_id, codigo);
CREATE UNIQUE INDEX uk_tipo_pessoa_empresa_nome ON tipo_pessoa (empresa_id, lower(nome));
ALTER TABLE pessoa ADD CONSTRAINT fk_pessoa_tipo FOREIGN KEY (empresa_id, tipo)
    REFERENCES tipo_pessoa (empresa_id, codigo) ON UPDATE CASCADE;

-- ---------------------------------------------------------------- categorias de participante
ALTER TABLE categoria_participante ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE categoria_participante SET empresa_id = 1;
ALTER TABLE categoria_participante ALTER COLUMN empresa_id SET NOT NULL;
ALTER TABLE categoria_participante DROP CONSTRAINT uk_categoria_codigo;
DROP INDEX uk_categoria_nome;
ALTER TABLE categoria_participante ADD CONSTRAINT uk_categoria_empresa_codigo UNIQUE (empresa_id, codigo);
CREATE UNIQUE INDEX uk_categoria_empresa_nome ON categoria_participante (empresa_id, lower(nome));

-- ---------------------------------------------------------------- auditoria (nula = acao do master na plataforma)
ALTER TABLE auditoria ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE auditoria SET empresa_id = 1;
CREATE INDEX idx_auditoria_empresa ON auditoria (empresa_id, data_hora DESC);

-- ---------------------------------------------------------------- modelos e templates
-- empresa_id e sempre a da unidade; com unidade nula, e o item "geral da empresa" (ou de fabrica, se nulo)
ALTER TABLE modelo_email ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE modelo_email SET empresa_id = 1;
ALTER TABLE modelo_email ALTER COLUMN empresa_id SET NOT NULL;
CREATE INDEX idx_modelo_email_empresa ON modelo_email (empresa_id);

ALTER TABLE modelo_certificado ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE modelo_certificado SET empresa_id = 1;
ALTER TABLE modelo_certificado ALTER COLUMN empresa_id SET NOT NULL;
CREATE INDEX idx_modelo_certificado_empresa ON modelo_certificado (empresa_id);

ALTER TABLE regra_desconto ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE regra_desconto SET empresa_id = 1;
ALTER TABLE regra_desconto ALTER COLUMN empresa_id SET NOT NULL;
CREATE INDEX idx_regra_desconto_empresa ON regra_desconto (empresa_id) WHERE evento_id IS NULL;

ALTER TABLE certificado_template ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE certificado_template SET empresa_id = 1 WHERE NOT fabrica;
ALTER TABLE certificado_template ADD CONSTRAINT ck_certificado_template_empresa
    CHECK (fabrica OR empresa_id IS NOT NULL);
CREATE INDEX idx_certificado_template_empresa ON certificado_template (empresa_id);

ALTER TABLE mailing_template ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE mailing_template SET empresa_id = 1 WHERE NOT sistema;
ALTER TABLE mailing_template ADD CONSTRAINT ck_mailing_template_empresa CHECK (sistema OR empresa_id IS NOT NULL);
CREATE INDEX idx_mailing_template_empresa ON mailing_template (empresa_id, ativo);
-- padrao da finalidade: um por unidade, um geral por empresa e um de fabrica
DROP INDEX ux_mailing_template_padrao;
CREATE UNIQUE INDEX ux_mailing_template_padrao
    ON mailing_template (COALESCE(empresa_id, 0), COALESCE(unidade_id, 0), finalidade)
    WHERE padrao AND ativo AND evento_id IS NULL;

ALTER TABLE logotipo ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE logotipo SET empresa_id = 1;
ALTER TABLE logotipo ALTER COLUMN empresa_id SET NOT NULL;
DROP INDEX uk_logotipo_padrao;
CREATE UNIQUE INDEX uk_logotipo_padrao ON logotipo (empresa_id, COALESCE(unidade_id, 0), variante) WHERE padrao AND ativo;

-- ---------------------------------------------------------------- descadastro dos e-mails de eventos
ALTER TABLE email_descadastrado ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE email_descadastrado SET empresa_id = 1;
ALTER TABLE email_descadastrado ALTER COLUMN empresa_id SET NOT NULL;
ALTER TABLE email_descadastrado DROP CONSTRAINT email_descadastrado_pkey;
ALTER TABLE email_descadastrado ADD PRIMARY KEY (empresa_id, email);
