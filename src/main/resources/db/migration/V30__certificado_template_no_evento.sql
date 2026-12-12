-- Fase 8: o evento escolhe templates do editor visual por tipo (o modelo antigo continua valendo quando vazio),
-- cada certificado guarda a versao do template com que saiu e os modelos antigos convertidos guardam o relatorio.

ALTER TABLE configuracao_certificado_evento
    ADD COLUMN template_participante_id BIGINT REFERENCES certificado_template (id),
    ADD COLUMN template_palestrante_id  BIGINT REFERENCES certificado_template (id),
    ADD COLUMN template_organizador_id  BIGINT REFERENCES certificado_template (id);

ALTER TABLE certificado ADD COLUMN template_versao_id BIGINT REFERENCES certificado_template_versao (id);

-- JSON: {"similaridade": 0.97, "avisos": ["..."]} da conversao de um modelo com imagem de fundo.
ALTER TABLE certificado_template ADD COLUMN migracao TEXT;
CREATE UNIQUE INDEX ux_certificado_template_legado ON certificado_template (modelo_legado_id)
    WHERE modelo_legado_id IS NOT NULL;
