-- Desfaz V33. Condicao: CPF e OAB unicos no banco todo (verdade enquanto existir so a empresa 1).
DROP INDEX IF EXISTS idx_pessoa_empresa;
DROP INDEX IF EXISTS uk_pessoa_empresa_oab;
CREATE UNIQUE INDEX uk_pessoa_oab ON pessoa (oab_numero, oab_uf) WHERE oab_numero IS NOT NULL;
ALTER TABLE pessoa DROP CONSTRAINT IF EXISTS uk_pessoa_empresa_cpf;
ALTER TABLE pessoa ADD CONSTRAINT uk_pessoa_cpf UNIQUE (cpf);
ALTER TABLE pessoa DROP COLUMN IF EXISTS empresa_id;
