-- Mailing fase 8: modelos de e-mail de eventos feitos no editor visual e formulario publico de inscricao.

ALTER TABLE modelo_email
    ADD COLUMN visual        BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN editor_json   TEXT,
    ADD COLUMN corpo_simples TEXT;

-- Formulario publico de inscricao na lista, um por unidade.
CREATE TABLE mailing_formulario (
    unidade_id          BIGINT       PRIMARY KEY REFERENCES unidade (id),
    ativo               BOOLEAN      NOT NULL DEFAULT FALSE,
    titulo              VARCHAR(150) NOT NULL,
    texto               VARCHAR(600),
    categoria_padrao_id BIGINT       REFERENCES mailing_categoria (id),
    permitir_escolher   BOOLEAN      NOT NULL DEFAULT FALSE,
    criado_em           TIMESTAMP    NOT NULL DEFAULT now(),
    atualizado_em       TIMESTAMP    NOT NULL DEFAULT now()
);

-- Inscricoes esperando a confirmacao pelo link enviado ao e-mail (dupla confirmacao).
CREATE TABLE mailing_inscricao_pendente (
    id            BIGSERIAL    PRIMARY KEY,
    unidade_id    BIGINT       NOT NULL REFERENCES unidade (id),
    nome          VARCHAR(200) NOT NULL,
    email         VARCHAR(150) NOT NULL,
    categoria_id  BIGINT       NOT NULL REFERENCES mailing_categoria (id),
    token         VARCHAR(64)  NOT NULL UNIQUE,
    ip            VARCHAR(64),
    confirmado_em TIMESTAMP,
    criado_em     TIMESTAMP    NOT NULL DEFAULT now(),
    atualizado_em TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE INDEX idx_mailing_inscricao_pendente_email ON mailing_inscricao_pendente (unidade_id, email);
