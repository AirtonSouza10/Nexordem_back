-- Volta da V37. Os termos de posse emitidos perdem a comissao impressa (o PDF continua igual) e, havendo mais de
-- um termo valido na mesma inscricao, so o mais recente continua valido. Templates POSSE viram OUTRO.
ALTER TABLE configuracao_certificado_evento DROP COLUMN IF EXISTS posse_mandato;

UPDATE certificado c SET status = 'SUBSTITUIDO'
 WHERE c.status = 'VALIDO' AND c.inscricao_id IS NOT NULL
   AND EXISTS (SELECT 1 FROM certificado o WHERE o.inscricao_id = c.inscricao_id AND o.status = 'VALIDO'
               AND o.id > c.id);
DROP INDEX IF EXISTS uk_certificado_posse_valido;
DROP INDEX IF EXISTS uk_certificado_inscricao_valido;
CREATE UNIQUE INDEX uk_certificado_inscricao_valido ON certificado (inscricao_id)
    WHERE status = 'VALIDO' AND inscricao_id IS NOT NULL;
ALTER TABLE certificado DROP CONSTRAINT IF EXISTS ck_certificado_posse;
ALTER TABLE certificado DROP COLUMN IF EXISTS posse_comissao_nome;
ALTER TABLE certificado DROP COLUMN IF EXISTS posse_comissao_id;

DROP TABLE IF EXISTS inscricao_comissao_posse;

UPDATE certificado_template SET categoria = 'OUTRO' WHERE categoria = 'POSSE';
ALTER TABLE certificado_template DROP CONSTRAINT certificado_template_categoria_check;
ALTER TABLE certificado_template ADD CONSTRAINT certificado_template_categoria_check
    CHECK (categoria IN ('PARTICIPACAO', 'PALESTRANTE', 'ORGANIZACAO', 'OUTRO'));
