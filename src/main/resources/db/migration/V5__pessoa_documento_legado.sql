-- Cadastros importados das fichas de papel podem nao ter CPF nem OAB (ex.: membros ouvintes).
-- A obrigatoriedade do documento passa a ser regra da aplicacao para novos cadastros.
ALTER TABLE pessoa DROP CONSTRAINT ck_pessoa_documento;
