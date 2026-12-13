-- Desfaz V32.
-- Condicao: nenhum usuario ADMIN_MASTER (apague-os antes) e nomes de unidade unicos por (nome, tipo) no banco todo
-- (verdade enquanto existir so a empresa 1).
ALTER TABLE usuario DROP CONSTRAINT IF EXISTS ck_usuario_empresa;
DROP INDEX IF EXISTS idx_usuario_empresa;
ALTER TABLE usuario DROP COLUMN IF EXISTS empresa_id;
ALTER TABLE usuario DROP CONSTRAINT usuario_perfil_check;
ALTER TABLE usuario ADD CONSTRAINT usuario_perfil_check
    CHECK (perfil IN ('SUPER_ADMIN', 'GESTOR', 'PRESIDENTE_COMISSAO', 'EQUIPE_EVENTO', 'MARKETING'));

ALTER TABLE unidade DROP CONSTRAINT IF EXISTS uk_unidade_empresa_nome_tipo;
ALTER TABLE unidade ADD CONSTRAINT uk_unidade_nome_tipo UNIQUE (nome, tipo);
DROP INDEX IF EXISTS idx_unidade_empresa;
ALTER TABLE unidade DROP COLUMN IF EXISTS empresa_id;
