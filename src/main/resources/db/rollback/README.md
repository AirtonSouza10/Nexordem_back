# Scripts de volta (rollback) das migrations

O Flyway **não** executa estes scripts (eles ficam fora de `db/migration`). Servem para desfazer uma migration
à mão, em caso de problema em produção:

1. Faça backup do banco.
2. Pare a aplicação e volte o deploy para a versão anterior.
3. Rode o script da migration mais nova primeiro, em ordem decrescente (ex.: `V34`, depois `V33`, depois `V32`, depois `V31`).
4. Remova as linhas correspondentes do histórico do Flyway:
   `DELETE FROM flyway_schema_history WHERE version IN ('34', '33', '32', '31');`

Cada script diz se tem alguma condição para funcionar (por exemplo, só existir a empresa 1).
