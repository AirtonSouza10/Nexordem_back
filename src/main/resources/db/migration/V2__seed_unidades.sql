-- Unidades iniciais: Sede OAB/DF e subsecao Ceilandia
INSERT INTO unidade (nome, tipo, cidade, uf) VALUES ('OAB/DF - Sede', 'SEDE', 'Brasília', 'DF');

INSERT INTO unidade (nome, tipo, cidade, uf, unidade_pai_id)
SELECT 'Ceilândia', 'SUBSECAO', 'Ceilândia', 'DF', id FROM unidade WHERE nome = 'OAB/DF - Sede' AND tipo = 'SEDE';
