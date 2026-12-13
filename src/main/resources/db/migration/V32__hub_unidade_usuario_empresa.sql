-- Hub de sistemas (Fase 1): unidades e usuarios passam a pertencer a uma empresa.
-- Todos os dados atuais vao para a OAB/DF (empresa 1). ADMIN_MASTER (dono da plataforma) nao tem empresa.
-- Volta: db/rollback/V32__hub_unidade_usuario_empresa.sql

-- Unidades
ALTER TABLE unidade ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE unidade SET empresa_id = 1;
ALTER TABLE unidade ALTER COLUMN empresa_id SET NOT NULL;
CREATE INDEX idx_unidade_empresa ON unidade (empresa_id);

-- nome + tipo passa a ser unico dentro da empresa (antes: no sistema todo)
ALTER TABLE unidade DROP CONSTRAINT uk_unidade_nome_tipo;
ALTER TABLE unidade ADD CONSTRAINT uk_unidade_empresa_nome_tipo UNIQUE (empresa_id, nome, tipo);

-- Usuarios
ALTER TABLE usuario DROP CONSTRAINT usuario_perfil_check;
ALTER TABLE usuario ADD CONSTRAINT usuario_perfil_check
    CHECK (perfil IN ('ADMIN_MASTER', 'SUPER_ADMIN', 'GESTOR', 'PRESIDENTE_COMISSAO', 'EQUIPE_EVENTO', 'MARKETING'));

ALTER TABLE usuario ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE usuario SET empresa_id = 1;
CREATE INDEX idx_usuario_empresa ON usuario (empresa_id);

-- So o administrador master fica sem empresa (e todo o resto tem empresa)
ALTER TABLE usuario ADD CONSTRAINT ck_usuario_empresa
    CHECK ((perfil = 'ADMIN_MASTER') = (empresa_id IS NULL));
