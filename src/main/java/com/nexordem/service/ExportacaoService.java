package com.nexordem.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.ContagemComissaoDTO;
import com.nexordem.dto.DashboardDTO;
import com.nexordem.dto.PessoaResumoDTO;
import com.nexordem.dto.VinculoResponseDTO;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.mapper.PessoaMapper;
import com.nexordem.repository.VinculoComissaoRepository;
import com.nexordem.utils.PlanilhaXlsx;

import lombok.RequiredArgsConstructor;

/**
 * Exporta listagens em .xlsx respeitando o escopo do usuario (reaproveita os services de consulta).
 * CPF sai sempre mascarado. Cada exportacao fica registrada na auditoria (so os filtros, sem dados pessoais).
 */
@Service
@RequiredArgsConstructor
public class ExportacaoService {

    /** Limite de linhas por exportacao, para nao gerar arquivos gigantes. */
    static final int LIMITE = 20_000;

    private static final String ENTIDADE = "Exportacao";
    private static final DateTimeFormatter SUFIXO = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final Map<String, String> ROTULOS = Map.ofEntries(
            Map.entry("PRESIDENTE", "Presidente"), Map.entry("VICE_PRESIDENTE", "Vice-Presidente"),
            Map.entry("SECRETARIO_GERAL", "Secretário(a)-Geral"),
            Map.entry("SECRETARIO_ADJUNTO", "Secretário(a) Adjunto(a)"), Map.entry("MEMBRO", "Membro"),
            Map.entry("ESTUDANTE", "Estudante"), Map.entry("OUVINTE", "Ouvinte"),
            Map.entry("OK", "OK"), Map.entry("SEM_MARCACAO", "Sem marcação"),
            Map.entry("NAO_CONSTA_FICHAS", "Não consta nas fichas"), Map.entry("SEM_CONTATO", "Sem contato"),
            Map.entry("FALTA_INTEGRANTES", "Falta integrantes"),
            Map.entry("PENDENTE", "Pendente"), Map.entry("APROVADO", "Aprovado"), Map.entry("REJEITADO", "Rejeitado"),
            Map.entry("INATIVO", "Inativo"), Map.entry("FORMULARIO", "Formulário"),
            Map.entry("IMPORTACAO", "Importação"), Map.entry("MANUAL", "Manual"));

    private static final List<String> COLUNAS_INTEGRANTES = List.of("Comissão", "Cargo", "Nome", "Tipo", "OAB",
            "CPF", "E-mail", "Telefone", "Licenciado(a) OAB", "Status contato", "Data aprovação", "Observações");

    private final DashboardService dashboardService;
    private final PessoaService pessoaService;
    private final InscricaoService inscricaoService;
    private final VinculoComissaoRepository vinculoRepository;
    private final PessoaMapper mapper;
    private final AuditoriaService auditoria;

    public record Arquivo(String nome, byte[] conteudo) {
    }

    /** Resumo da unidade, todos os integrantes aprovados e uma aba por comissao. */
    @Transactional
    public Arquivo comissoesDaUnidade(Long unidadeId) {
        DashboardDTO painel = dashboardService.unidade(unidadeId); // valida escopo e existencia
        List<VinculoResponseDTO> integrantes = vinculoRepository.findAprovadosDaUnidade(unidadeId).stream()
                .map(mapper::toVinculo)
                .sorted(Comparator.comparing(VinculoResponseDTO::comissaoNome, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(VinculoResponseDTO::cargo)
                        .thenComparing(VinculoResponseDTO::pessoaNome, String.CASE_INSENSITIVE_ORDER))
                .toList();

        try (PlanilhaXlsx planilha = new PlanilhaXlsx()) {
            planilha.aba("Resumo", List.of("Comissão", "Status diretoria", "Total advogados", "Cargos preenchidos",
                    "Cargos vagos", "Membros sem cargo", "Estudantes e ouvintes", "Total geral", "Pendentes"),
                    painel.comissoes().stream().map(l -> {
                        ContagemComissaoDTO c = l.contagem();
                        return linha(l.nome(), rotulo(l.statusDiretoria()), c.totalAdvogados(),
                                c.cargosDiretoriaPreenchidos(), c.cargosDiretoriaVagos(), c.membrosSemCargo(),
                                c.estudantesEOuvintes(), c.totalGeral(), c.pendentes());
                    }).toList(),
                    linha("Total", null, painel.totais().advogados(), painel.totais().cargosPreenchidos(),
                            painel.totais().cargosVagos(), painel.totais().membrosSemCargo(),
                            painel.totais().estudantesEOuvintes(), painel.totais().totalIntegrantes(),
                            painel.totais().pendentes()));

            planilha.aba("Integrantes", COLUNAS_INTEGRANTES, integrantes.stream().map(this::linhaIntegrante).toList(),
                    null);

            Map<String, List<VinculoResponseDTO>> porComissao = new LinkedHashMap<>();
            painel.comissoes().forEach(l -> porComissao.put(l.nome(), new ArrayList<>()));
            integrantes.forEach(v -> porComissao.computeIfAbsent(v.comissaoNome(), k -> new ArrayList<>()).add(v));
            List<String> colunasComissao = COLUNAS_INTEGRANTES.subList(1, COLUNAS_INTEGRANTES.size());
            porComissao.forEach((nome, lista) -> planilha.aba(nome, colunasComissao,
                    lista.stream().map(v -> linhaIntegrante(v).subList(1, COLUNAS_INTEGRANTES.size())).toList(),
                    null));

            registrar(unidadeId, Map.of("tipo", "comissoes", "unidadeId", unidadeId, "linhas", integrantes.size()));
            return new Arquivo("comissoes-" + slug(painel.unidadeNome()) + "-" + hoje() + ".xlsx", planilha.bytes());
        }
    }

    /** Pessoas, com os mesmos filtros da tela. */
    @Transactional
    public Arquivo pessoas(String termo, String tipo, Boolean ativo, Long unidadeId) {
        List<PessoaResumoDTO> pessoas = pessoaService
                .listar(termo, tipo, ativo, unidadeId, pagina(Sort.by("nomeCompleto"))).getContent();
        try (PlanilhaXlsx planilha = new PlanilhaXlsx()) {
            planilha.aba("Pessoas", List.of("Nome", "Tipo", "OAB", "CPF", "E-mail", "Telefone", "Licenciado(a) OAB",
                    "Situação"),
                    pessoas.stream().map(p -> linha(p.nomeCompleto(), p.tipoNome(), oab(p.oabNumero(), p.oabUf()),
                            p.cpfMascarado(), p.email(), telefone(p.telefone()), p.licenciadoOab(),
                            p.ativo() ? "Ativo" : "Inativo")).toList(),
                    null);
            Map<String, Object> filtros = filtros("pessoas", pessoas.size());
            filtros.put("tipoPessoa", tipo);
            filtros.put("ativo", ativo);
            filtros.put("unidadeId", unidadeId);
            filtros.put("comBusca", termo != null && !termo.isBlank());
            registrar(unidadeId, filtros);
            return new Arquivo("pessoas-" + hoje() + ".xlsx", planilha.bytes());
        }
    }

    /** Inscricoes (por padrao, as pendentes), com os mesmos filtros da tela. */
    @Transactional
    public Arquivo inscricoes(StatusVinculo status, Long unidadeId, Long comissaoId, String tipo, LocalDate de,
            LocalDate ate, String termo) {
        List<VinculoResponseDTO> lista = inscricaoService
                .listar(status, unidadeId, comissaoId, tipo, de, ate, termo, pagina(Sort.by("dataInscricao")))
                .getContent();
        try (PlanilhaXlsx planilha = new PlanilhaXlsx()) {
            planilha.aba("Inscrições", List.of("Data inscrição", "Unidade", "Comissão", "Nome", "Tipo", "Cargo",
                    "OAB", "CPF", "E-mail", "Telefone", "Situação", "Origem", "Observações"),
                    lista.stream().map(v -> linha(v.dataInscricao(), v.unidadeNome(), v.comissaoNome(), v.pessoaNome(),
                            v.pessoaTipoNome(), rotulo(v.cargo()), oab(v.oabNumero(), v.oabUf()), v.cpfMascarado(),
                            v.email(), telefone(v.telefone()), rotulo(v.status()), rotulo(v.origem()), v.observacoes()))
                            .toList(),
                    null);
            Map<String, Object> filtros = filtros("inscricoes", lista.size());
            filtros.put("status", status == null ? StatusVinculo.PENDENTE : status);
            filtros.put("unidadeId", unidadeId);
            filtros.put("comissaoId", comissaoId);
            filtros.put("tipoPessoa", tipo);
            filtros.put("de", de);
            filtros.put("ate", ate);
            filtros.put("comBusca", termo != null && !termo.isBlank());
            registrar(unidadeId, filtros);
            return new Arquivo("inscricoes-" + hoje() + ".xlsx", planilha.bytes());
        }
    }

    // ---------------------------------------------------------------------------------------------

    private List<Object> linhaIntegrante(VinculoResponseDTO v) {
        return linha(v.comissaoNome(), rotulo(v.cargo()), v.pessoaNome(), v.pessoaTipoNome(),
                oab(v.oabNumero(), v.oabUf()), v.cpfMascarado(), v.email(), telefone(v.telefone()), v.licenciadoOab(),
                rotulo(v.statusContato()), v.dataAprovacao(), v.observacoes());
    }

    private static List<Object> linha(Object... valores) {
        List<Object> l = new ArrayList<>(valores.length);
        for (Object v : valores) {
            l.add(v);
        }
        return l;
    }

    private static Pageable pagina(Sort sort) {
        return PageRequest.of(0, LIMITE, sort);
    }

    private static String rotulo(Enum<?> e) {
        return e == null ? null : ROTULOS.getOrDefault(e.name(), e.name());
    }

    private static String oab(String numero, String uf) {
        return numero == null || numero.isBlank() ? null : numero + "/" + (uf == null ? "DF" : uf);
    }

    /** (61) 99999-9999 ou (61) 3333-4444; outros formatos ficam como estao. */
    static String telefone(String t) {
        if (t == null) {
            return null;
        }
        String d = t.replaceAll("[^0-9]", "");
        if (d.length() == 11) {
            return "(" + d.substring(0, 2) + ") " + d.substring(2, 7) + "-" + d.substring(7);
        }
        if (d.length() == 10) {
            return "(" + d.substring(0, 2) + ") " + d.substring(2, 6) + "-" + d.substring(6);
        }
        return t;
    }

    private static String hoje() {
        return LocalDate.now().format(SUFIXO);
    }

    /** Nome de arquivo so com letras ASCII minusculas, digitos e hifens. */
    static String slug(String texto) {
        String s = java.text.Normalizer.normalize(texto == null ? "" : texto, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return s.isEmpty() ? "unidade" : s;
    }

    private static Map<String, Object> filtros(String tipo, int linhas) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tipo", tipo);
        m.put("linhas", linhas);
        return m;
    }

    private void registrar(Long unidadeId, Map<String, Object> dados) {
        auditoria.registrar(ENTIDADE, unidadeId, AcaoAuditoria.EXPORTACAO, null, dados);
    }
}
