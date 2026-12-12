-- Modelos de fabrica do editor visual de certificados (atualizados na subida pelo hash) e miniatura em cache.
ALTER TABLE certificado_template ADD COLUMN hash_origem VARCHAR(64);
ALTER TABLE certificado_template ADD COLUMN miniatura_versao INTEGER;
