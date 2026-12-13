package com.nexordem.controller;

import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.dto.InscricaoEventoDTO;
import com.nexordem.dto.InscricaoEventoResumoDTO;
import com.nexordem.dto.InscricaoLoteComissaoDTO;
import com.nexordem.dto.InscricaoManualDTO;
import com.nexordem.dto.MotivoDTO;
import com.nexordem.dto.PagamentoRequestDTO;
import com.nexordem.dto.PerguntaFormularioDTO;
import com.nexordem.dto.PerguntaFormularioRequestDTO;
import com.nexordem.dto.ResultadoImportacaoDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.service.ArquivoService;
import com.nexordem.service.InscricaoEventoService;
import com.nexordem.service.InscricaoPlanilhaService;
import com.nexordem.service.PagamentoEventoService;
import com.nexordem.service.PerguntaFormularioService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Inscricoes, pagamentos e perguntas do formulario de um evento (equipe do evento). */
@RestController
@RequestMapping(RequestMappingConstants.EVENTOS + "/{eventoId}")
@Tag(name = "Eventos: inscrições")
@RequiredArgsConstructor
public class EventoInscricaoController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final InscricaoEventoService service;
    private final InscricaoPlanilhaService planilhas;
    private final com.nexordem.service.ComissaoPosseService comissoesPosse;
    private final PagamentoEventoService pagamentos;
    private final PerguntaFormularioService perguntas;
    private final ArquivoService arquivos;

    // ---------------------------- perguntas ----------------------------

    @Operation(summary = "Perguntas extras do formulário de inscrição")
    @GetMapping("/perguntas")
    public List<PerguntaFormularioDTO> perguntas(@PathVariable Long eventoId) {
        return perguntas.listar(eventoId);
    }

    @Operation(summary = "Cria pergunta")
    @PostMapping("/perguntas")
    @ResponseStatus(HttpStatus.CREATED)
    public PerguntaFormularioDTO criarPergunta(@PathVariable Long eventoId,
            @RequestBody @Valid PerguntaFormularioRequestDTO dto) {
        return perguntas.criar(eventoId, dto);
    }

    @Operation(summary = "Altera pergunta")
    @PutMapping("/perguntas/{id}")
    public PerguntaFormularioDTO atualizarPergunta(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestBody @Valid PerguntaFormularioRequestDTO dto) {
        return perguntas.atualizar(eventoId, id, dto);
    }

    @Operation(summary = "Exclui pergunta")
    @DeleteMapping("/perguntas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirPergunta(@PathVariable Long eventoId, @PathVariable Long id) {
        perguntas.excluir(eventoId, id);
    }

    // ---------------------------- inscricoes ----------------------------

    @Operation(summary = "Inscrições do evento (CPF mascarado)")
    @GetMapping("/inscricoes")
    public Page<InscricaoEventoResumoDTO> listar(@PathVariable Long eventoId,
            @RequestParam(required = false) StatusInscricao status,
            @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) String termo,
            @PageableDefault(size = 30, sort = "dataInscricao", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listar(eventoId, new InscricaoEventoService.Filtro(status, categoriaId, termo), pageable);
    }

    @Operation(summary = "Quantidade de inscrições por situação")
    @GetMapping("/inscricoes/resumo")
    public Map<String, Long> resumo(@PathVariable Long eventoId) {
        return service.resumo(eventoId);
    }

    @Operation(summary = "Exporta as inscrições (.xlsx), com os mesmos filtros da lista")
    @GetMapping("/inscricoes/exportar")
    public ResponseEntity<byte[]> exportar(@PathVariable Long eventoId,
            @RequestParam(required = false) StatusInscricao status,
            @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) String termo) {
        InscricaoPlanilhaService.Arquivo a = planilhas.exportar(eventoId,
                new InscricaoEventoService.Filtro(status, categoriaId, termo));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(a.nome()).build().toString())
                .body(a.conteudo());
    }

    @Operation(summary = "Detalhe da inscrição")
    @GetMapping("/inscricoes/{id}")
    public InscricaoEventoDTO buscar(@PathVariable Long eventoId, @PathVariable Long id) {
        return service.buscar(eventoId, id);
    }

    @Operation(summary = "Inscrição manual (pessoa cadastrada ou nova)")
    @PostMapping("/inscricoes")
    @ResponseStatus(HttpStatus.CREATED)
    public InscricaoEventoDTO criar(@PathVariable Long eventoId, @RequestBody @Valid InscricaoManualDTO dto) {
        return service.criarManual(eventoId, dto);
    }

    @Operation(summary = "Inscreve os integrantes aprovados de uma comissão")
    @PostMapping("/inscricoes/lote-comissao")
    public ResultadoImportacaoDTO loteComissao(@PathVariable Long eventoId,
            @RequestBody @Valid InscricaoLoteComissaoDTO dto) {
        return planilhas.inscreverComissao(eventoId, dto);
    }

    @Operation(summary = "Comissões em que o inscrito toma posse (termo de posse) e as que podem ser escolhidas")
    @GetMapping("/inscricoes/{id}/comissoes-posse")
    public com.nexordem.dto.ComissoesPosseDTO comissoesPosse(@PathVariable Long eventoId, @PathVariable Long id) {
        return comissoesPosse.listar(eventoId, id);
    }

    @Operation(summary = "Acrescenta uma comissão da posse à inscrição (um termo por comissão)")
    @PostMapping("/inscricoes/{id}/comissoes-posse")
    public com.nexordem.dto.ComissoesPosseDTO adicionarComissaoPosse(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestBody @Valid com.nexordem.dto.ComissaoPosseRequestDTO dto) {
        return comissoesPosse.adicionar(eventoId, id, dto.comissaoId());
    }

    @Operation(summary = "Tira uma comissão da posse da inscrição (os termos já emitidos não mudam)")
    @DeleteMapping("/inscricoes/{id}/comissoes-posse/{comissaoId}")
    public com.nexordem.dto.ComissoesPosseDTO removerComissaoPosse(@PathVariable Long eventoId, @PathVariable Long id,
            @PathVariable Long comissaoId) {
        return comissoesPosse.remover(eventoId, id, comissaoId);
    }

    @Operation(summary = "Importa inscrições de uma planilha .xlsx (colunas Nome, CPF, E-mail, Telefone, OAB, UF, Categoria)")
    @PostMapping(path = "/inscricoes/importar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResultadoImportacaoDTO importar(@PathVariable Long eventoId, @RequestPart("arquivo") MultipartFile arquivo,
            @RequestParam(required = false) Long categoriaId) {
        return planilhas.importar(eventoId, arquivo, categoriaId);
    }

    @Operation(summary = "Cancela a inscrição (libera a vaga para a lista de espera)")
    @PostMapping("/inscricoes/{id}/cancelar")
    public InscricaoEventoDTO cancelar(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestBody(required = false) @Valid MotivoDTO dto) {
        return service.cancelar(eventoId, id, dto == null ? null : dto.motivo());
    }

    @Operation(summary = "Recusa a inscrição")
    @PostMapping("/inscricoes/{id}/recusar")
    public InscricaoEventoDTO recusar(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestBody(required = false) @Valid MotivoDTO dto) {
        return service.recusar(eventoId, id, dto == null ? null : dto.motivo());
    }

    @Operation(summary = "Tira da lista de espera, mesmo sem vaga")
    @PostMapping("/inscricoes/{id}/promover")
    public InscricaoEventoDTO promover(@PathVariable Long eventoId, @PathVariable Long id) {
        return service.promoverManual(eventoId, id);
    }

    @Operation(summary = "Aprova o comprovante de categoria")
    @PostMapping("/inscricoes/{id}/comprovante/aprovar")
    public InscricaoEventoDTO aprovarComprovante(@PathVariable Long eventoId, @PathVariable Long id) {
        return service.avaliarComprovante(eventoId, id, true, null);
    }

    @Operation(summary = "Recusa o comprovante de categoria (o participante pode enviar outro)")
    @PostMapping("/inscricoes/{id}/comprovante/recusar")
    public InscricaoEventoDTO recusarComprovante(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestBody @Valid MotivoDTO dto) {
        return service.avaliarComprovante(eventoId, id, false, dto.motivo());
    }

    @Operation(summary = "Anexa o comprovante de categoria")
    @PostMapping(path = "/inscricoes/{id}/comprovante", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public InscricaoEventoDTO anexarComprovante(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestPart("arquivo") MultipartFile arquivo) {
        return service.anexarComprovante(eventoId, id, arquivo);
    }

    @Operation(summary = "Baixa o comprovante de categoria")
    @GetMapping("/inscricoes/{id}/comprovante")
    public ResponseEntity<byte[]> comprovante(@PathVariable Long eventoId, @PathVariable Long id) {
        return arquivo(service.comprovante(eventoId, id));
    }

    // ---------------------------- pagamentos ----------------------------

    @Operation(summary = "Registra um pagamento recebido (já confirmado)")
    @PostMapping(path = "/inscricoes/{id}/pagamentos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public InscricaoEventoDTO registrarPagamento(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestPart("dados") @Valid PagamentoRequestDTO dto,
            @RequestPart(name = "comprovante", required = false) MultipartFile comprovante) {
        return pagamentos.registrar(eventoId, id, dto, comprovante);
    }

    @Operation(summary = "Confirma o pagamento enviado pelo participante")
    @PostMapping("/inscricoes/{id}/pagamentos/{pagamentoId}/confirmar")
    public InscricaoEventoDTO confirmarPagamento(@PathVariable Long eventoId, @PathVariable Long id,
            @PathVariable Long pagamentoId) {
        return pagamentos.confirmar(eventoId, id, pagamentoId);
    }

    @Operation(summary = "Recusa o comprovante de pagamento enviado pelo participante")
    @PostMapping("/inscricoes/{id}/pagamentos/{pagamentoId}/recusar")
    public InscricaoEventoDTO recusarPagamento(@PathVariable Long eventoId, @PathVariable Long id,
            @PathVariable Long pagamentoId, @RequestBody(required = false) @Valid MotivoDTO dto) {
        return pagamentos.recusar(eventoId, id, pagamentoId, dto == null ? null : dto.motivo());
    }

    @Operation(summary = "Estorna um pagamento confirmado")
    @PostMapping("/inscricoes/{id}/pagamentos/{pagamentoId}/estornar")
    public InscricaoEventoDTO estornarPagamento(@PathVariable Long eventoId, @PathVariable Long id,
            @PathVariable Long pagamentoId, @RequestBody @Valid MotivoDTO dto) {
        return pagamentos.estornar(eventoId, id, pagamentoId, dto.motivo());
    }

    @Operation(summary = "Baixa o comprovante do pagamento")
    @GetMapping("/inscricoes/{id}/pagamentos/{pagamentoId}/comprovante")
    public ResponseEntity<byte[]> comprovantePagamento(@PathVariable Long eventoId, @PathVariable Long id,
            @PathVariable Long pagamentoId) {
        return arquivo(pagamentos.comprovante(eventoId, id, pagamentoId));
    }

    private ResponseEntity<byte[]> arquivo(Arquivo a) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(a.getContentType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(a.getNomeOriginal()).build().toString())
                .body(arquivos.conteudo(a));
    }
}
