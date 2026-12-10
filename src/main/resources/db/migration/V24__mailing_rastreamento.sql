-- Mailing fase 7: rastreamento de cliques e aberturas, bounces por envio e relatorios.

-- Links das campanhas: o redirecionamento de cliques so aceita URLs registradas aqui (sem open redirect).
CREATE TABLE mailing_campanha_link (
    id            BIGSERIAL     PRIMARY KEY,
    campanha_id   BIGINT        NOT NULL REFERENCES mailing_campanha (id) ON DELETE CASCADE,
    url           VARCHAR(2000) NOT NULL,
    url_hash      VARCHAR(64)   NOT NULL,
    total_cliques INTEGER       NOT NULL DEFAULT 0,
    criado_em     TIMESTAMP     NOT NULL DEFAULT now(),
    CONSTRAINT uk_mailing_campanha_link UNIQUE (campanha_id, url_hash)
);

-- Cada clique (spec: CliqueLink).
CREATE TABLE mailing_clique_link (
    id                 BIGSERIAL     PRIMARY KEY,
    campanha_envio_id  BIGINT        NOT NULL REFERENCES mailing_campanha_envio (id) ON DELETE CASCADE,
    link_id            BIGINT        NOT NULL REFERENCES mailing_campanha_link (id) ON DELETE CASCADE,
    url_original       VARCHAR(2000) NOT NULL,
    clicado_em         TIMESTAMP     NOT NULL DEFAULT now(),
    user_agent         VARCHAR(120)
);
CREATE INDEX idx_mailing_clique_envio ON mailing_clique_link (campanha_envio_id);
CREATE INDEX idx_mailing_clique_link ON mailing_clique_link (link_id);

ALTER TABLE mailing_campanha_envio ADD COLUMN bounce_em TIMESTAMP;

CREATE INDEX idx_mailing_envio_aberto ON mailing_campanha_envio (campanha_id, aberto_em) WHERE aberto_em IS NOT NULL;
CREATE INDEX idx_mailing_envio_clicado ON mailing_campanha_envio (campanha_id, clicado_em) WHERE clicado_em IS NOT NULL;
CREATE INDEX idx_mailing_campanha_agenda ON mailing_campanha (unidade_id, agendada_para);
