package com.nexordem.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Migrations do hub (V31 a V33) em dois cenarios: banco vazio e banco com os dados de hoje (migrado ate a V30,
 * com unidades e usuarios de todos os perfis antes de aplicar as migrations do hub).
 */
class MigracoesHubTest {

    private static final Map<String, String> PLACEHOLDERS = Map.of("adminSenha", "SenhaAdminTeste#1",
            "adminEmail", "admin@teste.local", "adminNome", "Administrador");

    private static Flyway flyway(PostgreSQLContainer pg, String alvo) {
        var config = Flyway.configure().dataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword())
                .locations("classpath:db/migration").placeholders(PLACEHOLDERS);
        if (alvo != null) {
            config.target(alvo);
        }
        return config.load();
    }

    private static Connection conectar(PostgreSQLContainer pg) throws SQLException {
        return DriverManager.getConnection(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
    }

    private static long numero(Statement st, String sql) throws SQLException {
        try (ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    void bancoVazio() throws Exception {
        try (var pg = new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"))) {
            pg.start();
            flyway(pg, null).migrate();
            try (Connection c = conectar(pg); Statement st = c.createStatement()) {
                assertThat(numero(st, "select count(*) from empresa where id = 1 and slug = 'oabdf' and situacao = 'ATIVA'"))
                        .isEqualTo(1);
                assertThat(numero(st, "select count(*) from sistema where codigo = 'GESTAO_COMISSOES_EVENTOS'"))
                        .isEqualTo(1);
                assertThat(numero(st, "select count(*) from empresa_sistema es join sistema s on s.id = es.sistema_id "
                        + "where es.empresa_id = 1 and s.codigo = 'GESTAO_COMISSOES_EVENTOS' and es.situacao = 'ATIVA' "
                        + "and es.fim is null")).isEqualTo(1);
                assertThat(numero(st, "select count(*) from unidade where empresa_id is distinct from 1")).isZero();
                assertThat(numero(st, "select count(*) from unidade")).isEqualTo(2);
                assertThat(numero(st, "select count(*) from usuario where perfil = 'SUPER_ADMIN' and empresa_id = 1"))
                        .isEqualTo(1);

                // proximos ids nao colidem com os fixos da migration
                st.execute("insert into empresa (nome, nome_exibicao, slug) values ('Empresa B', 'B', 'empresa-b')");
                assertThat(numero(st, "select max(id) from empresa")).isEqualTo(2);
                st.execute("insert into sistema (codigo, nome, descricao_curta, icone, cor, rota_entrada) "
                        + "values ('OUTRO', 'Outro', 'x', 'apps', '#000000', '/outro')");
                assertThat(numero(st, "select max(id) from sistema")).isEqualTo(2);

                // mesmo nome de unidade em empresas diferentes e permitido; na mesma empresa, nao
                st.execute("insert into unidade (nome, tipo, uf, empresa_id) values ('OAB/DF - Sede', 'SEDE', 'DF', 2)");
                assertThatThrownBy(() -> st.execute(
                        "insert into unidade (nome, tipo, uf, empresa_id) values ('OAB/DF - Sede', 'SEDE', 'DF', 1)"))
                        .hasMessageContaining("uk_unidade_empresa_nome_tipo");
                assertThatThrownBy(() -> st.execute(
                        "insert into empresa (nome, nome_exibicao, slug) values ('X', 'X', 'Slug Invalido')"))
                        .hasMessageContaining("ck_empresa_slug");
            }
        }
    }

    @Test
    void bancoComOsDadosDeHoje() throws Exception {
        try (var pg = new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"))) {
            pg.start();
            flyway(pg, "30").migrate();
            try (Connection c = conectar(pg); Statement st = c.createStatement()) {
                // dados como os de producao antes do hub: mais unidades e usuarios de todos os perfis
                st.execute("insert into unidade (nome, tipo, cidade, uf, unidade_pai_id) "
                        + "select 'Taguatinga', 'SUBSECAO', 'Taguatinga', 'DF', id from unidade where tipo = 'SEDE'");
                st.execute("insert into unidade (nome, tipo, uf, ativo) values ('Sede antiga', 'SEDE', 'DF', false)");
                for (String perfil : new String[] { "GESTOR", "PRESIDENTE_COMISSAO", "EQUIPE_EVENTO", "MARKETING" }) {
                    st.execute("insert into usuario (nome, email, senha_hash, perfil) values ('" + perfil + "', '"
                            + perfil.toLowerCase() + "@teste.local', 'hash', '" + perfil + "')");
                }
                st.execute("insert into usuario_unidade (usuario_id, unidade_id) select u.id, un.id from usuario u, "
                        + "unidade un where u.perfil = 'GESTOR' and un.nome = 'Ceilândia'");
                st.execute("insert into comissao (unidade_id, nome, nome_normalizado) select id, 'Comissão X', "
                        + "'comissao x' from unidade where nome = 'Ceilândia'");
                st.execute("insert into pessoa (nome_completo, cpf, oab_numero, oab_uf, tipo) "
                        + "values ('Pessoa Antiga', '52998224725', '12345', 'DF', 'ADVOGADO')");
            }

            var resultado = flyway(pg, null).migrate();
            assertThat(resultado.success).isTrue();

            try (Connection c = conectar(pg); Statement st = c.createStatement()) {
                assertThat(numero(st, "select count(*) from unidade")).isEqualTo(4);
                assertThat(numero(st, "select count(*) from unidade where empresa_id = 1")).isEqualTo(4);
                assertThat(numero(st, "select count(*) from usuario")).isEqualTo(5);
                assertThat(numero(st, "select count(*) from usuario where empresa_id = 1")).isEqualTo(5);
                // nada mais mudou
                assertThat(numero(st, "select count(*) from usuario_unidade")).isEqualTo(1);
                assertThat(numero(st, "select count(*) from comissao")).isEqualTo(1);
                assertThat(numero(st, "select count(*) from pessoa where empresa_id = 1")).isEqualTo(1);
                // V35: papel pelo perfil antigo e os membros com o sistema atual, no mesmo perfil
                assertThat(numero(st, "select count(*) from usuario where perfil = 'SUPER_ADMIN' and papel = 'ADMIN_EMPRESA'"))
                        .isEqualTo(1);
                assertThat(numero(st, "select count(*) from usuario where papel = 'MEMBRO'")).isEqualTo(4);
                assertThat(numero(st, "select count(*) from usuario_sistema us join usuario u on u.id = us.usuario_id "
                        + "where us.sistema_id = 1 and us.perfil = u.perfil and us.ativo")).isEqualTo(4);
                assertThat(numero(st, "select count(*) from usuario_sistema us join usuario u on u.id = us.usuario_id "
                        + "where u.papel <> 'MEMBRO'")).isZero();

                // cadastros e modelos de antes do hub ficam com a OAB/DF (V34)
                for (String tabela : new String[] { "tipo_pessoa", "categoria_participante", "modelo_email",
                        "modelo_certificado", "regra_desconto", "logotipo", "email_descadastrado" }) {
                    assertThat(numero(st, "select count(*) from " + tabela + " where empresa_id is distinct from 1"))
                            .as(tabela).isZero();
                }
                assertThat(numero(st, "select count(*) from tipo_pessoa")).isEqualTo(3);
                assertThat(numero(st, "select count(*) from categoria_participante")).isEqualTo(7);
                // itens de fabrica continuam sem empresa (compartilhados)
                assertThat(numero(st, "select count(*) from mailing_template where sistema and empresa_id is not null"))
                        .isZero();
                assertThat(numero(st, "select count(*) from certificado_template where fabrica and empresa_id is not null"))
                        .isZero();

                // CPF e OAB passam a ser unicos por empresa
                st.execute("insert into empresa (nome, nome_exibicao, slug) values ('Empresa B', 'B', 'empresa-b')");
                // a pessoa so pode usar um tipo da propria empresa (V34)
                assertThatThrownBy(() -> st.execute("insert into pessoa (nome_completo, cpf, tipo, empresa_id) "
                        + "values ('Sem tipo em B', '11144477735', 'ADVOGADO', 2)"))
                        .hasMessageContaining("fk_pessoa_tipo");
                st.execute("insert into tipo_pessoa (empresa_id, codigo, nome, cargo_padrao, permite_diretoria, sistema) "
                        + "values (2, 'ADVOGADO', 'Advogado(a)', 'MEMBRO', true, true)");
                st.execute("insert into pessoa (nome_completo, cpf, oab_numero, oab_uf, tipo, empresa_id) "
                        + "values ('Mesma pessoa em B', '52998224725', '12345', 'DF', 'ADVOGADO', 2)");
                assertThatThrownBy(() -> st.execute("insert into pessoa (nome_completo, cpf, tipo, empresa_id) "
                        + "values ('Duplicada', '52998224725', 'ADVOGADO', 1)"))
                        .hasMessageContaining("uk_pessoa_empresa_cpf");
                assertThatThrownBy(() -> st.execute("insert into pessoa (nome_completo, oab_numero, oab_uf, tipo, "
                        + "empresa_id) values ('Duplicada', '12345', 'DF', 'ADVOGADO', 2)"))
                        .hasMessageContaining("uk_pessoa_empresa_oab");
                assertThat(numero(st, "select count(*) from unidade where nome = 'Sede antiga' and not ativo"))
                        .isEqualTo(1);

                // regras novas: so o master fica sem empresa
                assertThatThrownBy(() -> st.execute("insert into usuario (nome, email, senha_hash, perfil, papel) "
                        + "values ('Sem empresa', 'sem.empresa@teste.local', 'hash', 'GESTOR', 'MEMBRO')"))
                        .hasMessageContaining("ck_usuario_empresa");
                assertThatThrownBy(() -> st.execute("insert into usuario (nome, email, senha_hash, perfil, papel, empresa_id) "
                        + "values ('Master errado', 'master.errado@teste.local', 'hash', 'ADMIN_MASTER', 'ADMIN_MASTER', 1)"))
                        .hasMessageContaining("ck_usuario_empresa");
                st.execute("insert into usuario (nome, email, senha_hash, perfil, papel) "
                        + "values ('Master', 'master@teste.local', 'hash', 'ADMIN_MASTER', 'ADMIN_MASTER')");
                assertThatThrownBy(() -> st.execute("insert into unidade (nome, tipo, uf) values ('Sem empresa', 'SEDE', 'DF')"))
                        .hasMessageContaining("empresa_id");
            }
        }
    }
}
