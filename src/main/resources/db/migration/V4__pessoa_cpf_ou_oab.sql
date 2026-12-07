-- Advogados podem ser cadastrados so com OAB (muitos registros existentes nao tem CPF).
-- Estudantes e ouvintes continuam exigindo CPF.
ALTER TABLE pessoa ALTER COLUMN cpf DROP NOT NULL;

ALTER TABLE pessoa ADD CONSTRAINT ck_pessoa_documento CHECK (
    cpf IS NOT NULL OR (tipo = 'ADVOGADO' AND oab_numero IS NOT NULL)
);

CREATE INDEX idx_vinculo_pessoa ON vinculo_comissao (pessoa_id);
CREATE INDEX idx_comissao_unidade ON comissao (unidade_id);
