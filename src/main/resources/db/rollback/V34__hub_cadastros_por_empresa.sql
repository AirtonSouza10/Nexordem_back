-- Desfaz V34. Condicao: so a empresa 1 com dados (codigos e nomes unicos no banco todo).
ALTER TABLE email_descadastrado DROP CONSTRAINT email_descadastrado_pkey;
ALTER TABLE email_descadastrado ADD PRIMARY KEY (email);
ALTER TABLE email_descadastrado DROP COLUMN empresa_id;

DROP INDEX uk_logotipo_padrao;
CREATE UNIQUE INDEX uk_logotipo_padrao ON logotipo (COALESCE(unidade_id, 0), variante) WHERE padrao AND ativo;
ALTER TABLE logotipo DROP COLUMN empresa_id;

DROP INDEX ux_mailing_template_padrao;
CREATE UNIQUE INDEX ux_mailing_template_padrao ON mailing_template (COALESCE(unidade_id, 0), finalidade)
    WHERE padrao AND ativo AND evento_id IS NULL;
ALTER TABLE mailing_template DROP CONSTRAINT ck_mailing_template_empresa;
ALTER TABLE mailing_template DROP COLUMN empresa_id;
ALTER TABLE certificado_template DROP CONSTRAINT ck_certificado_template_empresa;
ALTER TABLE certificado_template DROP COLUMN empresa_id;
ALTER TABLE regra_desconto DROP COLUMN empresa_id;
ALTER TABLE modelo_certificado DROP COLUMN empresa_id;
ALTER TABLE modelo_email DROP COLUMN empresa_id;

DROP INDEX idx_auditoria_empresa;
ALTER TABLE auditoria DROP COLUMN empresa_id;

DROP INDEX uk_categoria_empresa_nome;
ALTER TABLE categoria_participante DROP CONSTRAINT uk_categoria_empresa_codigo;
ALTER TABLE categoria_participante ADD CONSTRAINT uk_categoria_codigo UNIQUE (codigo);
CREATE UNIQUE INDEX uk_categoria_nome ON categoria_participante (lower(nome));
ALTER TABLE categoria_participante DROP COLUMN empresa_id;

ALTER TABLE pessoa DROP CONSTRAINT fk_pessoa_tipo;
DROP INDEX uk_tipo_pessoa_empresa_nome;
ALTER TABLE tipo_pessoa DROP CONSTRAINT uk_tipo_pessoa_empresa_codigo;
ALTER TABLE tipo_pessoa ADD CONSTRAINT uk_tipo_pessoa_codigo UNIQUE (codigo);
CREATE UNIQUE INDEX uk_tipo_pessoa_nome ON tipo_pessoa (lower(nome));
ALTER TABLE pessoa ADD CONSTRAINT fk_pessoa_tipo FOREIGN KEY (tipo) REFERENCES tipo_pessoa (codigo) ON UPDATE CASCADE;
ALTER TABLE tipo_pessoa DROP COLUMN empresa_id;
