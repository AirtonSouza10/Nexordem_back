-- Hub de sistemas (Fase 2A): o cadastro de pessoas passa a ser de cada empresa.
-- CPF e OAB continuam unicos, mas dentro da empresa (a mesma pessoa pode estar em duas empresas clientes).
-- Volta: db/rollback/V33__hub_pessoa_empresa.sql

ALTER TABLE pessoa ADD COLUMN empresa_id BIGINT REFERENCES empresa (id);
UPDATE pessoa SET empresa_id = 1;
ALTER TABLE pessoa ALTER COLUMN empresa_id SET NOT NULL;

ALTER TABLE pessoa DROP CONSTRAINT uk_pessoa_cpf;
ALTER TABLE pessoa ADD CONSTRAINT uk_pessoa_empresa_cpf UNIQUE (empresa_id, cpf);

DROP INDEX uk_pessoa_oab;
CREATE UNIQUE INDEX uk_pessoa_empresa_oab ON pessoa (empresa_id, oab_numero, oab_uf) WHERE oab_numero IS NOT NULL;

CREATE INDEX idx_pessoa_empresa ON pessoa (empresa_id);
