package com.nexordem.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.hub.EmpresaDaUnidade;
import com.nexordem.dto.DadosParticipanteDTO;
import com.nexordem.dto.InscricaoLoteComissaoDTO;
import com.nexordem.dto.PerguntaFormularioDTO;
import com.nexordem.dto.ResultadoImportacaoDTO;
import com.nexordem.entidade.CategoriaParticipante;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.Pessoa;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.OrigemInscricao;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.repository.CategoriaParticipanteRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.VinculoComissaoRepository;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.utils.CpfUtils;
import com.nexordem.utils.PlanilhaXlsx;
import com.nexordem.utils.TextoUtils;

import lombok.RequiredArgsConstructor;

/**
 * Inscricoes em quantidade: integrantes de uma comissao, importacao de planilha e exportacao.
 * Cada pessoa entra na sua propria transacao: uma linha com problema nao impede as demais.
 */
@Service
@RequiredArgsConstructor
public class InscricaoPlanilhaService {

    public static final int MAX_LINHAS = 2000;

    private final InscricaoEventoService inscricoes;
    private final ComissaoPosseService comissoesPosse;
    private final EmpresaDaUnidade empresaDaUnidade;
    private final InscricaoEventoRepository repository;
    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final CategoriaParticipanteService categoriaService;
    private final CategoriaParticipanteRepository categoriaRepository;
    private final ParticipanteEventoService participantes;
    private final PerguntaFormularioService perguntas;
    private final VinculoComissaoRepository vinculoRepository;
    private final AuditoriaService auditoria;
    private final TransactionTemplate transacao;

    public record Arquivo(String nome, byte[] conteudo) {
    }

    // ---------------------------- lote por comissao ----------------------------

    /**
     * Inscreve os integrantes aprovados da comissao e registra a comissao como a da posse de cada um (termo de
     * posse). Quem ja esta inscrito(a) ganha a comissao na inscricao existente (uma inscricao pode ter varias).
     */
    public ResultadoImportacaoDTO inscreverComissao(Long eventoId, InscricaoLoteComissaoDTO dto) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(evento);
        Comissao comissao = comissoesPosse.daUnidadeDoEvento(evento, dto.comissaoId());
        CategoriaParticipante categoria = categoriaService.ativa(empresaDaUnidade.id(evento.getUnidade().getId()),
                dto.categoriaId());
        Long usuarioId = com.nexordem.security.UsuarioLogadoUtil.getUsuarioLogado().getId();
        List<Pessoa> pessoas = vinculoRepository.findPessoasAprovadasDaComissao(comissao.getId());
        Contador c = new Contador();
        for (Pessoa p : pessoas) {
            try {
                boolean criada = Boolean.TRUE.equals(transacao.execute(s -> {
                    Evento travado = inscricoes.travarParaEquipe(eventoId);
                    InscricaoEvento existente = repository.findByEventoIdAndPessoaId(eventoId, p.getId())
                            .filter(i -> i.getStatus().isAtiva()).orElse(null);
                    if (existente != null) {
                        comissoesPosse.vincular(existente, comissao, usuarioId);
                        return false;
                    }
                    InscricaoEvento nova = inscricoes.inscrever(travado, new InscricaoEventoService.Pedido(p, categoria,
                            null, null, null, OrigemInscricao.MANUAL, false,
                            Boolean.TRUE.equals(dto.comprovanteAprovado())));
                    comissoesPosse.vincular(nova, comissao, usuarioId);
                    return true;
                }));
                if (criada) {
                    c.criadas++;
                } else {
                    c.jaInscritas++;
                }
            } catch (NegocioException e) {
                c.falhas.add(new ResultadoImportacaoDTO.Falha(p.getNomeCompleto(), e.getMessage()));
            }
        }
        return c.resultado();
    }

    // ---------------------------- importacao ----------------------------

    /**
     * Planilha com cabecalho na primeira linha. Colunas reconhecidas (em qualquer ordem): Nome, CPF, E-mail,
     * Telefone, OAB, UF e Categoria (codigo ou nome). Sem coluna Categoria, vale a categoria padrao informada.
     */
    public ResultadoImportacaoDTO importar(Long eventoId, MultipartFile arquivo, Long categoriaPadraoId) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(evento);
        if (arquivo == null || arquivo.isEmpty()) {
            throw new NegocioException("ARQUIVO_VAZIO", "Envie a planilha.");
        }
        Long empresaId = empresaDaUnidade.id(evento.getUnidade().getId());
        CategoriaParticipante padrao = categoriaPadraoId == null ? null
                : categoriaService.ativa(empresaId, categoriaPadraoId);
        Map<String, CategoriaParticipante> porNome = new HashMap<>();
        for (CategoriaParticipante cat : categoriaRepository.findByEmpresaIdAndAtivoTrueOrderByOrdemAscNomeAsc(empresaId)) {
            porNome.put(chave(cat.getCodigo()), cat);
            porNome.put(chave(cat.getNome()), cat);
        }

        List<Map<String, String>> linhas = ler(arquivo);
        Contador c = new Contador();
        int numero = 1;
        for (Map<String, String> l : linhas) {
            numero++;
            String rotulo = "Linha " + numero + (l.getOrDefault("nome", "").isBlank() ? "" : " (" + l.get("nome") + ")");
            processar(c, rotulo, () -> {
                String nomeCategoria = l.getOrDefault("categoria", "");
                CategoriaParticipante cat = nomeCategoria.isBlank() ? padrao : porNome.get(chave(nomeCategoria));
                if (cat == null) {
                    throw new NegocioException("CATEGORIA_INVALIDA", nomeCategoria.isBlank()
                            ? "Informe a categoria (coluna Categoria ou categoria padrão)."
                            : "Categoria não encontrada: " + nomeCategoria);
                }
                if (l.getOrDefault("email", "").isBlank()) {
                    throw new NegocioException("EMAIL_OBRIGATORIO", "Informe o e-mail.");
                }
                Evento travado = inscricoes.travarParaEquipe(eventoId);
                Pessoa p = participantes.localizarOuCriar(
                        empresaDaUnidade.referencia(travado.getUnidade().getId()), new DadosParticipanteDTO(l.getOrDefault("nome", ""),
                        l.getOrDefault("cpf", ""), l.get("email"), l.get("telefone"), l.get("oab"), l.get("uf")), cat);
                inscricoes.inscrever(travado, new InscricaoEventoService.Pedido(p, cat, null, null, null,
                        OrigemInscricao.IMPORTACAO, false, false));
            });
        }
        return c.resultado();
    }

    private List<Map<String, String>> ler(MultipartFile arquivo) {
        try (InputStream in = arquivo.getInputStream(); Workbook wb = new XSSFWorkbook(in)) {
            Sheet sheet = wb.getSheetAt(0);
            DataFormatter fmt = new DataFormatter(java.util.Locale.of("pt", "BR"));
            Row cab = sheet.getRow(sheet.getFirstRowNum());
            if (cab == null) {
                throw new NegocioException("PLANILHA_VAZIA", "A planilha está vazia.");
            }
            Map<Integer, String> colunas = new HashMap<>();
            for (Cell cell : cab) {
                String campo = campo(fmt.formatCellValue(cell));
                if (campo != null) {
                    colunas.put(cell.getColumnIndex(), campo);
                }
            }
            if (!colunas.containsValue("nome") || !colunas.containsValue("cpf")) {
                throw new NegocioException("COLUNAS_OBRIGATORIAS",
                        "A planilha precisa das colunas Nome e CPF (e de preferência E-mail).");
            }
            List<Map<String, String>> linhas = new ArrayList<>();
            for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                Map<String, String> l = new HashMap<>();
                colunas.forEach((idx, campo) -> {
                    Cell cell = row.getCell(idx);
                    l.put(campo, cell == null ? "" : fmt.formatCellValue(cell).trim());
                });
                if (l.values().stream().allMatch(String::isBlank)) {
                    continue;
                }
                linhas.add(l);
                if (linhas.size() > MAX_LINHAS) {
                    throw new NegocioException("PLANILHA_GRANDE", "Importe no máximo " + MAX_LINHAS + " linhas por vez.");
                }
            }
            return linhas;
        } catch (IOException | RuntimeException e) {
            if (e instanceof NegocioException n) {
                throw n;
            }
            throw new NegocioException("PLANILHA_INVALIDA", "Não foi possível ler a planilha. Envie um arquivo .xlsx.");
        }
    }

    private static String campo(String cabecalho) {
        String c = chave(cabecalho);
        return switch (c) {
            case "nome", "nome completo", "participante" -> "nome";
            case "cpf" -> "cpf";
            case "email", "e-mail", "e mail" -> "email";
            case "telefone", "celular", "whatsapp" -> "telefone";
            case "oab", "numero oab", "n oab", "inscricao oab" -> "oab";
            case "uf", "uf oab", "seccional" -> "uf";
            case "categoria" -> "categoria";
            default -> null;
        };
    }

    private static String chave(String s) {
        return s == null ? "" : TextoUtils.normalizar(s).toLowerCase().replace('_', ' ').replaceAll("[º°.]", "").trim();
    }

    // ---------------------------- exportacao ----------------------------

    @Transactional
    public Arquivo exportar(Long eventoId, InscricaoEventoService.Filtro filtro) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(evento);
        List<PerguntaFormularioDTO> qs = perguntas.doEvento(eventoId);
        List<InscricaoEvento> lista = repository.findAll(inscricoes.especificacao(eventoId, filtro),
                Sort.by("dataInscricao", "id"));
        List<String> colunas = new ArrayList<>(List.of("Código", "Nome", "CPF", "OAB", "E-mail", "Telefone",
                "Categoria", "Situação", "Valor base", "Desconto", "Valor final", "Cupom", "Comprovante",
                "Origem", "Data da inscrição"));
        qs.forEach(q -> colunas.add(q.rotulo()));
        List<List<Object>> linhas = new ArrayList<>();
        for (InscricaoEvento i : lista) {
            Pessoa p = i.getPessoa();
            List<Object> l = new ArrayList<>(List.of());
            l.add(i.getCodigo());
            l.add(p.getNomeCompleto());
            l.add(CpfUtils.formatar(p.getCpf()));
            l.add(p.getOabNumero() == null ? null : p.getOabNumero() + "/" + p.getOabUf());
            l.add(p.getEmail());
            l.add(p.getTelefone());
            l.add(i.getCategoria().getNome());
            l.add(nome(i.getStatus()));
            l.add(i.getValorBase());
            l.add(i.getValorDesconto());
            l.add(i.getValorFinal());
            l.add(i.getCupomInformado());
            l.add(i.getComprovanteStatus() == null ? null : i.getComprovanteStatus().name());
            l.add(i.getOrigem().name());
            l.add(i.getDataInscricao());
            Map<Long, String> respostas = new HashMap<>();
            perguntas.respostasLegiveis(eventoId, i.getRespostasFormulario())
                    .forEach(r -> respostas.put(r.perguntaId(), r.resposta()));
            qs.forEach(q -> l.add(respostas.get(q.id())));
            linhas.add(l);
        }
        try (PlanilhaXlsx planilha = new PlanilhaXlsx()) {
            planilha.aba("Inscrições", colunas, linhas, null);
            auditoria.registrar("Exportacao", eventoId, AcaoAuditoria.EXPORTACAO, null,
                    Map.of("tipo", "inscricoes-evento", "eventoId", eventoId, "linhas", linhas.size()));
            return new Arquivo("inscricoes-" + evento.getSlug() + "-" + LocalDate.now() + ".xlsx", planilha.bytes());
        }
    }

    private static String nome(StatusInscricao s) {
        return switch (s) {
            case PENDENTE_PAGAMENTO -> "Pendente de pagamento";
            case PENDENTE_APROVACAO -> "Pendente de aprovação";
            case CONFIRMADA -> "Confirmada";
            case LISTA_ESPERA -> "Lista de espera";
            case CANCELADA -> "Cancelada";
            case RECUSADA -> "Recusada";
        };
    }

    // ------------------------------------------------------------------

    private void processar(Contador c, String rotulo, Runnable acao) {
        try {
            transacao.executeWithoutResult(s -> acao.run());
            c.criadas++;
        } catch (NegocioException e) {
            if ("JA_INSCRITO".equals(e.getCodigo())) {
                c.jaInscritas++;
            } else {
                c.falhas.add(new ResultadoImportacaoDTO.Falha(rotulo, e.getMessage()));
            }
        }
    }

    private static class Contador {
        int criadas;
        int jaInscritas;
        List<ResultadoImportacaoDTO.Falha> falhas = new ArrayList<>();

        ResultadoImportacaoDTO resultado() {
            return new ResultadoImportacaoDTO(criadas, jaInscritas, falhas);
        }
    }
}
