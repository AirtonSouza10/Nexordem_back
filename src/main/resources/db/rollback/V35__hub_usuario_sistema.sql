-- Volta da V35 (Fase 3). usuario.perfil foi mantido sincronizado, entao nada se perde.
DROP TABLE IF EXISTS usuario_sistema;
ALTER TABLE usuario DROP CONSTRAINT IF EXISTS ck_usuario_papel_empresa;
ALTER TABLE usuario DROP CONSTRAINT IF EXISTS ck_usuario_papel;
ALTER TABLE usuario DROP COLUMN IF EXISTS papel;
