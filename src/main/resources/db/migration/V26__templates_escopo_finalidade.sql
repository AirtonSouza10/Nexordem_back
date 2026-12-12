-- Templates e-mail unificados (fase 2): os e-mails dos eventos passam a usar os templates do mailing.

ALTER TABLE mailing_template
    -- MAILING (campanhas), EVENTO_TRANSACIONAL (e-mails automaticos dos eventos) ou EVENTO_DIVULGACAO
    ADD COLUMN escopo     VARCHAR(30) NOT NULL DEFAULT 'MAILING'
        CHECK (escopo IN ('MAILING', 'EVENTO_TRANSACIONAL', 'EVENTO_DIVULGACAO')),
    -- para que serve o template transacional (confirmacao, lembrete...)
    ADD COLUMN finalidade VARCHAR(40),
    -- template personalizado para um evento
    ADD COLUMN evento_id  BIGINT REFERENCES evento (id) ON DELETE CASCADE,
    -- padrao da finalidade no seu nivel: da unidade (unidade_id) ou do sistema (unidade_id nulo)
    ADD COLUMN padrao     BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT ck_mailing_template_finalidade
        CHECK (escopo <> 'EVENTO_TRANSACIONAL' OR finalidade IS NOT NULL);

-- um padrao ativo por finalidade em cada nivel e um personalizado ativo por evento e finalidade
CREATE UNIQUE INDEX ux_mailing_template_padrao ON mailing_template (COALESCE(unidade_id, 0), finalidade)
    WHERE padrao AND ativo AND evento_id IS NULL;
CREATE UNIQUE INDEX ux_mailing_template_evento ON mailing_template (evento_id, finalidade)
    WHERE evento_id IS NOT NULL AND ativo;
CREATE INDEX idx_mailing_template_escopo ON mailing_template (escopo, finalidade);

-- E-mails automaticos ligados ou desligados por evento e finalidade (sem linha = padrao da finalidade).
CREATE TABLE evento_email_automatico (
    evento_id     BIGINT      NOT NULL REFERENCES evento (id) ON DELETE CASCADE,
    finalidade    VARCHAR(40) NOT NULL,
    ativo         BOOLEAN     NOT NULL,
    atualizado_em TIMESTAMP   NOT NULL DEFAULT now(),
    PRIMARY KEY (evento_id, finalidade)
);

-- traz o que ja estava configurado; "inscricao recebida" cobria pagamento pendente e lista de espera
INSERT INTO evento_email_automatico (evento_id, finalidade, ativo)
SELECT evento_id, f.finalidade, f.ativo
FROM configuracao_email_evento c
CROSS JOIN LATERAL (VALUES
    ('INSCRICAO_RECEBIDA', c.inscricao_recebida),
    ('PENDENTE_PAGAMENTO', c.inscricao_recebida),
    ('LISTA_ESPERA', c.inscricao_recebida),
    ('CONFIRMACAO_INSCRICAO', c.confirmacao),
    ('PAGAMENTO_CONFIRMADO', c.pagamento_confirmado),
    ('VAGA_LIBERADA', c.vaga_liberada),
    ('CANCELAMENTO_INSCRICAO', c.cancelamento),
    ('CANCELAMENTO_EVENTO', c.cancelamento),
    ('LEMBRETE', c.lembrete)) AS f (finalidade, ativo);
