package com.nexordem.variaveis;

import static com.nexordem.variaveis.DefinicaoVariavel.texto;
import static com.nexordem.variaveis.GrupoVariavel.CERTIFICADO;
import static com.nexordem.variaveis.GrupoVariavel.CONTATO;
import static com.nexordem.variaveis.GrupoVariavel.EVENTO;
import static com.nexordem.variaveis.GrupoVariavel.GERAL;
import static com.nexordem.variaveis.GrupoVariavel.INSCRICAO;
import static com.nexordem.variaveis.GrupoVariavel.LINKS;
import static com.nexordem.variaveis.GrupoVariavel.PAGAMENTO;
import static com.nexordem.variaveis.GrupoVariavel.PARTICIPANTE;
import static com.nexordem.variaveis.GrupoVariavel.UNIDADE;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Declaracao unica das variaveis de cada contexto (e-mails do mailing, e-mails dos eventos e certificados). Os
 * editores montam o menu a partir daqui, a pre-visualizacao usa os exemplos e o salvamento recusa variaveis que
 * nao estejam aqui. Os campos extras dos contatos do mailing entram em tempo de execucao ({@link VariavelRegistry}).
 */
public final class CatalogoVariaveis {

    // ------------------------------ participante ------------------------------
    static final DefinicaoVariavel PARTICIPANTE_NOME = texto("participante.nome", "Nome completo", PARTICIPANTE,
            "Maria Aparecida Souza");
    static final DefinicaoVariavel PARTICIPANTE_PRIMEIRO_NOME = texto("participante.primeiroNome", "Primeiro nome",
            PARTICIPANTE, "Maria");
    static final DefinicaoVariavel PARTICIPANTE_CPF_MASCARADO = texto("participante.cpf", "CPF mascarado",
            PARTICIPANTE, "***.456.789-**");
    static final DefinicaoVariavel PARTICIPANTE_OAB = texto("participante.oab", "Número da OAB", PARTICIPANTE,
            "12345/DF");
    static final DefinicaoVariavel PARTICIPANTE_EMAIL = texto("participante.email", "E-mail", PARTICIPANTE,
            "maria@exemplo.com.br");

    // ------------------------------ evento ------------------------------
    static final String INICIO = "2026-12-07T19:00";
    static final String FIM = "2026-12-09T22:00";
    static final DefinicaoVariavel EVENTO_TITULO = texto("evento.titulo", "Título do evento", EVENTO,
            "Seminário de Direito Digital");
    static final DefinicaoVariavel EVENTO_DATA_INICIO = texto("evento.dataInicio", "Data de início", EVENTO,
            "7 de dezembro de 2026").descrita("Data de início por extenso").tipo(TipoVariavel.DATA, INICIO);
    static final DefinicaoVariavel EVENTO_HORA_INICIO = texto("evento.horaInicio", "Hora de início", EVENTO, "19:00")
            .tipo(TipoVariavel.DATA, INICIO);
    static final DefinicaoVariavel EVENTO_DATA_FIM = texto("evento.dataFim", "Data de término", EVENTO,
            "9 de dezembro de 2026").descrita("Data de término por extenso").tipo(TipoVariavel.DATA, FIM);
    static final DefinicaoVariavel EVENTO_HORA_FIM = texto("evento.horaFim", "Hora de término", EVENTO, "22:00")
            .tipo(TipoVariavel.DATA, FIM);
    static final DefinicaoVariavel EVENTO_LOCAL = texto("evento.local", "Local", EVENTO, "Auditório da Subseção");
    static final DefinicaoVariavel EVENTO_ENDERECO = texto("evento.endereco", "Endereço", EVENTO,
            "QNM 1, Ceilândia - DF");
    static final DefinicaoVariavel EVENTO_CARGA = texto("evento.cargaHoraria", "Carga horária do evento", EVENTO,
            "12 horas").descrita("Carga horária total do evento").tipo(TipoVariavel.NUMERO, "720");
    static final DefinicaoVariavel EVENTO_INSTRUCOES = texto("evento.instrucoesPagamento", "Instruções de pagamento",
            PAGAMENTO, "PIX: eventos@exemplo.com.br");
    static final DefinicaoVariavel EVENTO_LINK = texto("evento.link", "Página pública do evento", LINKS,
            "https://exemplo/agenda/seminario").tipo(TipoVariavel.URL, null);
    static final DefinicaoVariavel EVENTO_TRANSMISSAO = texto("evento.linkTransmissao", "Link da transmissão (online)",
            LINKS, "").tipo(TipoVariavel.URL, null);

    static final DefinicaoVariavel EVENTO_BANNER = texto("evento.bannerUrl", "Endereço do banner do evento", EVENTO,
            "").descrita("Endereço da imagem do banner (vazio se o evento não tiver)").tipo(TipoVariavel.URL, null);
    static final DefinicaoVariavel EVENTO_AGENDA = texto("evento.linkAgenda", "Adicionar à agenda (.ics)", LINKS,
            "https://exemplo/api/v1/publico/eventos/seminario/agenda.ics").tipo(TipoVariavel.URL, null);

    // ------------------------------ inscricao ------------------------------
    static final DefinicaoVariavel INSCRICAO_CODIGO = texto("inscricao.codigo", "Código da inscrição", INSCRICAO,
            "EVT-7K3P9Q");
    static final DefinicaoVariavel INSCRICAO_SITUACAO = texto("inscricao.situacao", "Situação da inscrição",
            INSCRICAO, "Confirmada");
    static final DefinicaoVariavel INSCRICAO_CATEGORIA = texto("inscricao.categoria", "Categoria do participante",
            INSCRICAO, "Advogado(a)");
    static final DefinicaoVariavel INSCRICAO_MOTIVO = texto("inscricao.motivo", "Motivo do cancelamento/recusa",
            INSCRICAO, "");
    static final DefinicaoVariavel INSCRICAO_ORIENTACAO = texto("inscricao.orientacao", "Próximo passo",
            INSCRICAO, "").descrita("Próximo passo conforme a situação (pagar, enviar comprovante...)")
            .bruta(TipoVariavel.TEXTO);
    static final DefinicaoVariavel INSCRICAO_QRCODE = texto("inscricao.qrcode", "QR code da inscrição", INSCRICAO,
            "").descrita("QR code da inscrição (para o check-in)").bruta(TipoVariavel.IMAGEM);
    static final DefinicaoVariavel INSCRICAO_VALOR = texto("inscricao.valor", "Valor a pagar", PAGAMENTO,
            "R$ 80,00");
    static final DefinicaoVariavel INSCRICAO_LINK = texto("inscricao.linkConsulta", "Link de \"Minha inscrição\"",
            LINKS, "https://exemplo/minha-inscricao").tipo(TipoVariavel.URL, null);

    // ------------------------------ certificado (nos e-mails) ------------------------------
    static final DefinicaoVariavel CERT_CODIGO = texto("certificado.codigo", "Código de validação do certificado",
            CERTIFICADO, "8F2K-91QX-7TZ3");
    static final DefinicaoVariavel CERT_URL = texto("certificado.urlValidacao", "Link de validação do certificado",
            CERTIFICADO, "https://exemplo/validar/8F2K-91QX-7TZ3").tipo(TipoVariavel.URL, null);
    static final DefinicaoVariavel CERT_DOCUMENTO = texto("certificado.documento", "Nome do documento", CERTIFICADO,
            "certificado").descrita("\"certificado\" ou \"termo de posse\" (e-mail do certificado)");

    // ------------------------------ unidade e geral ------------------------------
    static final DefinicaoVariavel UNIDADE_NOME = texto("unidade.nome", "Nome da unidade", UNIDADE,
            "Subseção de Ceilândia");
    static final DefinicaoVariavel UNIDADE_LOGO = texto("unidade.logo", "Logotipo da unidade", UNIDADE, "")
            .descrita("Logotipo da unidade (imagem)").bruta(TipoVariavel.IMAGEM);
    static final DefinicaoVariavel UNIDADE_LOGO_URL = texto("unidade.logoUrl", "Endereço do logotipo", UNIDADE, "")
            .descrita("Endereço do logotipo da unidade (para imagens)").tipo(TipoVariavel.URL, null);
    static final DefinicaoVariavel COMISSAO = texto("comissao.nome", "Comissão organizadora", UNIDADE,
            "Comissão de Direito Digital");
    static final DefinicaoVariavel DATA_HOJE = texto("data.hoje", "Data de hoje", GERAL, "9 de dezembro de 2026")
            .descrita("Data de hoje por extenso").tipo(TipoVariavel.DATA, "2026-12-09");

    // ------------------------------ links do mailing ------------------------------
    static final DefinicaoVariavel LINK_DESCADASTRO = texto("link.descadastro", "Link de descadastro", LINKS, "")
            .descrita("Link de descadastro (obrigatório no rodapé)").tipo(TipoVariavel.URL, null);
    static final DefinicaoVariavel LINK_PREFERENCIAS = texto("link.preferencias", "Página de preferências", LINKS,
            "").descrita("Link da página de preferências").tipo(TipoVariavel.URL, null);
    static final DefinicaoVariavel LINK_NAVEGADOR = texto("link.verNoNavegador", "Ver no navegador", LINKS, "")
            .descrita("Link \"ver no navegador\"").tipo(TipoVariavel.URL, null);

    private static final List<DefinicaoVariavel> MAILING = List.of(
            texto("contato.nome", "Nome completo", CONTATO, "Maria Aparecida Souza"),
            texto("contato.primeiroNome", "Primeiro nome", CONTATO, "Maria"),
            texto("contato.email", "E-mail", CONTATO, "maria@exemplo.com.br"),
            texto("contato.organizacao", "Organização", CONTATO, "Souza & Associados"),
            texto("contato.cargo", "Cargo", CONTATO, "Sócia"),
            texto("contato.telefone", "Telefone", CONTATO, "(61) 99999-0000"),
            texto("contato.cidade", "Cidade", CONTATO, "Brasília"),
            texto("contato.uf", "UF", CONTATO, "DF"),
            texto("categoria.nome", "Categoria do contato", CONTATO, "Previdenciário"),
            UNIDADE_NOME, UNIDADE_LOGO, UNIDADE_LOGO_URL, LINK_DESCADASTRO, LINK_PREFERENCIAS, LINK_NAVEGADOR,
            DATA_HOJE);

    private static final List<DefinicaoVariavel> PESSOA = List.of(PARTICIPANTE_NOME, PARTICIPANTE_PRIMEIRO_NOME,
            PARTICIPANTE_CPF_MASCARADO, PARTICIPANTE_OAB, PARTICIPANTE_EMAIL);

    private static final List<DefinicaoVariavel> DADOS_EVENTO = List.of(EVENTO_TITULO, EVENTO_DATA_INICIO,
            EVENTO_HORA_INICIO, EVENTO_DATA_FIM, EVENTO_HORA_FIM, EVENTO_LOCAL, EVENTO_ENDERECO, EVENTO_CARGA, EVENTO_BANNER,
            EVENTO_AGENDA);

    private static final List<DefinicaoVariavel> INSCRICAO_COMPLETA = List.of(INSCRICAO_CODIGO, INSCRICAO_SITUACAO,
            INSCRICAO_CATEGORIA, INSCRICAO_MOTIVO, INSCRICAO_ORIENTACAO, INSCRICAO_QRCODE, INSCRICAO_VALOR,
            EVENTO_INSTRUCOES);

    private static final List<DefinicaoVariavel> ORGANIZACAO = List.of(UNIDADE_NOME, UNIDADE_LOGO, UNIDADE_LOGO_URL,
            COMISSAO);

    private static final List<DefinicaoVariavel> EVENTO_INSCRICAO = juntar(PESSOA, DADOS_EVENTO, INSCRICAO_COMPLETA,
            List.of(CERT_CODIGO, CERT_URL, CERT_DOCUMENTO), ORGANIZACAO, List.of(EVENTO_LINK, EVENTO_TRANSMISSAO, INSCRICAO_LINK,
                    DATA_HOJE));

    private static final List<DefinicaoVariavel> EVENTO_EQUIPE = juntar(PESSOA, DADOS_EVENTO,
            List.of(CERT_CODIGO, CERT_URL, CERT_DOCUMENTO), ORGANIZACAO, List.of(EVENTO_LINK, EVENTO_TRANSMISSAO, DATA_HOJE));

    private static final List<DefinicaoVariavel> EVENTO_GERAL = juntar(DADOS_EVENTO, List.of(EVENTO_INSTRUCOES),
            ORGANIZACAO, List.of(EVENTO_LINK, EVENTO_TRANSMISSAO, DATA_HOJE));

    // ------------------------------ certificado ------------------------------
    private static final String EMISSAO = "2026-12-10";
    private static final List<DefinicaoVariavel> CERTIFICADOS = List.of(
            PARTICIPANTE_NOME,
            texto("participante.cpf", "CPF completo", PARTICIPANTE, "123.456.789-09"),
            texto("participante.cpfMascarado", "CPF mascarado", PARTICIPANTE, "***.456.789-**"),
            PARTICIPANTE_OAB,
            EVENTO_TITULO,
            texto("evento.tipo", "Tipo do evento", EVENTO, "seminário").descrita("Tipo (palestra, curso...)"),
            EVENTO_DATA_INICIO.exemplo("7 de dezembro de 2026"),
            EVENTO_DATA_FIM,
            texto("evento.periodo", "Período", EVENTO, "de 7 a 9 de dezembro de 2026")
                    .descrita("Período por extenso, com preposição"),
            EVENTO_LOCAL,
            EVENTO_CARGA,
            texto("evento.programacao", "Programação", EVENTO, "").descrita("Tabela da programação (para o verso)")
                    .bruta(TipoVariavel.LISTA),
            texto("evento.parceiros", "Logotipos dos parceiros", UNIDADE, "")
                    .descrita("Logotipos dos parceiros e apoiadores").bruta(TipoVariavel.IMAGEM),
            texto("certificado.tipo", "Tipo do certificado", CERTIFICADO, "Participante"),
            texto("certificado.funcao", "Função", CERTIFICADO, "participante")
                    .descrita("Função (participante, palestrante, organizador(a)...)"),
            texto("certificado.atividade", "Atividade", CERTIFICADO, "")
                    .descrita("Atividade/sessão em que atuou (equipe)"),
            texto("certificado.cargaHoraria", "Carga horária certificada", CERTIFICADO, "12 horas")
                    .tipo(TipoVariavel.NUMERO, "720"),
            texto("certificado.codigo", "Código de validação", CERTIFICADO, "8F2K-91QX-7TZ3"),
            CERT_URL.rotulada("Link de validação"),
            texto("certificado.dataEmissao", "Data de emissão", CERTIFICADO, "10 de dezembro de 2026")
                    .descrita("Data de emissão por extenso").tipo(TipoVariavel.DATA, EMISSAO),
            texto("certificado.texto", "Texto do certificado", CERTIFICADO, "")
                    .descrita("Texto do certificado (configurado no evento)").bruta(TipoVariavel.TEXTO),
            texto("posse.data", "Data da posse", CERTIFICADO, "10 de dezembro de 2026")
                    .descrita("Data da posse (início do evento). Use | extenso para o texto de ata")
                    .tipo(TipoVariavel.DATA, EMISSAO),
            texto("posse.comissao", "Comissão da posse", CERTIFICADO, "Comissão da Criança e Adolescente")
                    .descrita("Comissão em que a pessoa toma posse (termo de posse)"),
            texto("posse.cargo", "Cargo na comissão", CERTIFICADO, "membro(a)")
                    .descrita("Cargo da pessoa na comissão da posse (membro(a), presidente...)"),
            texto("posse.mandato", "Mandato / período da posse", CERTIFICADO, "para o ano de 2026")
                    .descrita("Período da posse configurado no evento (padrão: para o ano de...)"),
            texto("certificado.qrcode", "QR code de validação", CERTIFICADO, "")
                    .descrita("QR code que abre a validação").bruta(TipoVariavel.IMAGEM),
            texto("assinaturas", "Assinaturas", CERTIFICADO, "")
                    .descrita("Bloco com as assinaturas configuradas no evento").bruta(TipoVariavel.LISTA),
            texto("unidade.nome", "Nome da unidade", UNIDADE, "Ceilândia"),
            texto("unidade.descricao", "Unidade com o tipo", UNIDADE, "Subseção de Ceilândia")
                    .descrita("Unidade com o tipo (Subseção de...)"),
            texto("unidade.cidade", "Cidade da unidade", UNIDADE, "Ceilândia"),
            COMISSAO,
            texto("unidade.logo", "Logotipo da unidade", UNIDADE, "").descrita("Logotipo da unidade (versão principal)")
                    .bruta(TipoVariavel.IMAGEM),
            texto("unidade.logoFundoEscuro", "Logotipo para fundo escuro", UNIDADE, "")
                    .descrita("Logotipo da unidade para fundo escuro").bruta(TipoVariavel.IMAGEM),
            texto("unidade.simbolo", "Símbolo da unidade", UNIDADE, "").bruta(TipoVariavel.IMAGEM),
            texto("unidade.logoMonocromatico", "Logotipo monocromático", UNIDADE, "")
                    .descrita("Logotipo monocromático da unidade").bruta(TipoVariavel.IMAGEM),
            texto("sistema.logo", "Logotipo do Nexordem", UNIDADE, "").bruta(TipoVariavel.IMAGEM));

    private static final Map<ContextoVariaveis, List<DefinicaoVariavel>> POR_CONTEXTO = new EnumMap<>(Map.of(
            ContextoVariaveis.MAILING_CONTATO, MAILING,
            ContextoVariaveis.EVENTO_INSCRICAO, EVENTO_INSCRICAO,
            ContextoVariaveis.EVENTO_EQUIPE, EVENTO_EQUIPE,
            ContextoVariaveis.EVENTO_GERAL, EVENTO_GERAL,
            ContextoVariaveis.CERTIFICADO, CERTIFICADOS));

    /**
     * Aceitas sem aparecer no menu: os links do rodape do mailing, que os e-mails de eventos feitos no editor visual
     * herdam dos templates e que viram o aviso de e-mail transacional no envio.
     */
    private static final Map<ContextoVariaveis, Set<String>> TOLERADAS = Map.of(
            ContextoVariaveis.EVENTO_INSCRICAO, Set.of("link.descadastro", "link.preferencias", "link.verNoNavegador"),
            ContextoVariaveis.EVENTO_EQUIPE, Set.of("link.descadastro", "link.preferencias", "link.verNoNavegador"),
            ContextoVariaveis.EVENTO_GERAL, Set.of("link.descadastro", "link.preferencias", "link.verNoNavegador"));

    private CatalogoVariaveis() {
    }

    public static List<DefinicaoVariavel> de(ContextoVariaveis contexto) {
        return POR_CONTEXTO.get(contexto);
    }

    public static Set<String> toleradas(ContextoVariaveis contexto) {
        return TOLERADAS.getOrDefault(contexto, Set.of());
    }

    /** Valores de exemplo do contexto, com os valores de origem (para as formatacoes) em chave + "@bruto". */
    public static Map<String, String> exemplos(ContextoVariaveis contexto) {
        Map<String, String> v = new java.util.LinkedHashMap<>();
        for (DefinicaoVariavel d : de(contexto)) {
            if (d.bruta()) {
                continue;
            }
            v.put(d.chave(), d.exemplo());
            if (d.exemploBruto() != null) {
                v.put(d.chave() + Formatadores.BRUTO, d.exemploBruto());
            }
        }
        return v;
    }

    @SafeVarargs
    private static List<DefinicaoVariavel> juntar(List<DefinicaoVariavel>... listas) {
        List<DefinicaoVariavel> r = new ArrayList<>();
        Arrays.stream(listas).flatMap(List::stream).forEach(d -> {
            if (r.stream().noneMatch(x -> x.chave().equals(d.chave()))) {
                r.add(d);
            }
        });
        return List.copyOf(r);
    }

    static Stream<ContextoVariaveis> contextos() {
        return Arrays.stream(ContextoVariaveis.values());
    }
}
