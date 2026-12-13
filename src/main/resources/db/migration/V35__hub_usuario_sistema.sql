-- Hub de sistemas (Fase 3): acesso e perfil de cada usuario por sistema.
-- usuario.papel: ADMIN_MASTER (plataforma), ADMIN_EMPRESA (administra a empresa, acesso total aos sistemas liberados
-- para ela) ou MEMBRO (acessa so os sistemas de usuario_sistema, com o perfil gravado ali).
-- usuario.perfil continua gravado (sincronizado pela aplicacao) para facilitar a volta; deixa de decidir acesso.
-- Volta: db/rollback/V35__hub_usuario_sistema.sql

ALTER TABLE usuario ADD COLUMN papel VARCHAR(20);
UPDATE usuario SET papel = CASE perfil
    WHEN 'ADMIN_MASTER' THEN 'ADMIN_MASTER'
    WHEN 'SUPER_ADMIN' THEN 'ADMIN_EMPRESA'
    ELSE 'MEMBRO' END;
ALTER TABLE usuario ALTER COLUMN papel SET NOT NULL;
ALTER TABLE usuario ADD CONSTRAINT ck_usuario_papel CHECK (papel IN ('ADMIN_MASTER', 'ADMIN_EMPRESA', 'MEMBRO'));
ALTER TABLE usuario ADD CONSTRAINT ck_usuario_papel_empresa CHECK ((papel = 'ADMIN_MASTER') = (empresa_id IS NULL));

CREATE TABLE usuario_sistema (
    usuario_id BIGINT      NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    sistema_id BIGINT      NOT NULL REFERENCES sistema (id),
    perfil     VARCHAR(40) NOT NULL,
    ativo      BOOLEAN     NOT NULL DEFAULT TRUE,
    criado_em  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (usuario_id, sistema_id)
);
CREATE INDEX idx_usuario_sistema_sistema ON usuario_sistema (sistema_id);

-- os membros de hoje recebem o sistema atual com o perfil que ja tinham
INSERT INTO usuario_sistema (usuario_id, sistema_id, perfil)
SELECT u.id, 1, u.perfil FROM usuario u WHERE u.papel = 'MEMBRO';
