package com.nexordem.mailing.controller;

import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.dto.ConfiguracaoImportacaoDTO;
import com.nexordem.mailing.dto.ContatoDTO;
import com.nexordem.mailing.dto.ContatoRequestDTO;
import com.nexordem.mailing.dto.HistoricoContatoDTO;
import com.nexordem.mailing.dto.ImportacaoContatosDTO;
import com.nexordem.mailing.dto.ImportarPessoasDTO;
import com.nexordem.mailing.dto.LoteContatosDTO;
import com.nexordem.mailing.dto.OpcoesImportarPessoasDTO;
import com.nexordem.mailing.dto.PreviaImportacaoDTO;
import com.nexordem.mailing.dto.ResultadoImportacaoPessoasDTO;
import com.nexordem.mailing.dto.ResultadoLoteContatosDTO;
import com.nexordem.mailing.dto.StatusContatoRequestDTO;
import com.nexordem.mailing.enumerator.StatusContato;
import com.nexordem.mailing.service.ContatoService;
import com.nexordem.mailing.service.ImportacaoContatosService;
import com.nexordem.mailing.service.ImportacaoPessoasService;
import com.nexordem.mailing.service.RelatoriosMailingService;
import com.nexordem.mailing.service.TitularDadosService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MAILING + "/contatos")
@Tag(name = "Mailing - contatos")
@RequiredArgsConstructor
public class ContatoController {

    private final ContatoService service;
    private final TitularDadosService titular;
    private final RelatoriosMailingService relatorios;
    private final ImportacaoContatosService importacao;
    private final ImportacaoPessoasService pessoas;

    @Operation(summary = "Busca por nome/e-mail/organização, filtro por categoria e status")
    @GetMapping
    public Page<ContatoDTO> listar(@RequestParam Long unidadeId, @RequestParam(required = false) String termo,
            @RequestParam(required = false) Long categoriaId, @RequestParam(required = false) StatusContato status,
            @PageableDefault(size = 20, sort = "nome", direction = Sort.Direction.ASC) Pageable pageable) {
        return service.listar(new ContatoService.Filtro(unidadeId, termo, categoriaId, status), pageable);
    }

    @Operation(summary = "Contatos em .xlsx (filtros da lista ou ids escolhidos)")
    @GetMapping("/exportar")
    public ResponseEntity<byte[]> exportar(@RequestParam Long unidadeId, @RequestParam(required = false) String termo,
            @RequestParam(required = false) Long categoriaId, @RequestParam(required = false) StatusContato status,
            @RequestParam(required = false) List<Long> ids) {
        return Planilhas.resposta(
                service.exportar(new ContatoService.Filtro(unidadeId, termo, categoriaId, status), ids));
    }

    @GetMapping("/{id}")
    public ContatoDTO buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContatoDTO criar(@RequestBody @Valid ContatoRequestDTO dto) {
        return service.criar(dto);
    }

    @PutMapping("/{id}")
    public ContatoDTO atualizar(@PathVariable Long id, @RequestBody @Valid ContatoRequestDTO dto) {
        return service.atualizar(id, dto);
    }

    @Operation(summary = "Muda o status (reativar descadastrado exige novo consentimento)")
    @PatchMapping("/{id}/status")
    public ContatoDTO status(@PathVariable Long id, @RequestBody @Valid StatusContatoRequestDTO dto) {
        return service.alterarStatus(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }

    @Operation(summary = "LGPD: exporta tudo o que o mailing guarda sobre o contato (JSON)")
    @GetMapping("/{id}/titular")
    public ResponseEntity<Map<String, Object>> exportarTitular(@PathVariable Long id) {
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"dados-contato-" + id + ".json\"")
                .body(titular.exportar(id));
    }

    @Operation(summary = "Campanhas que o contato recebeu, com aberturas e cliques")
    @GetMapping("/{id}/campanhas")
    public List<HistoricoContatoDTO> campanhas(@PathVariable Long id) {
        return relatorios.historicoContato(id);
    }

    @Operation(summary = "LGPD: exclui o contato a pedido do titular e anonimiza o histórico de envios")
    @DeleteMapping("/{id}/titular")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirTitular(@PathVariable Long id, @RequestParam(defaultValue = "true") boolean manterBloqueio) {
        titular.excluir(id, manterBloqueio);
    }

    @Operation(summary = "Ações em lote: mover de categoria ou excluir")
    @PostMapping("/lote")
    public ResultadoLoteContatosDTO lote(@RequestBody @Valid LoteContatosDTO dto) {
        return service.lote(dto);
    }

    // ---------------------------- importacao de planilha ----------------------------

    @Operation(summary = "Envia a planilha (.csv ou .xlsx): devolve colunas, amostra e mapeamento sugerido")
    @PostMapping(value = "/importacoes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImportacaoContatosDTO enviar(@RequestParam Long unidadeId, @RequestPart("arquivo") MultipartFile arquivo) {
        return importacao.enviar(unidadeId, arquivo);
    }

    @Operation(summary = "Pré-visualiza a importação com a situação de cada linha")
    @PostMapping("/importacoes/{id}/previa")
    public PreviaImportacaoDTO previa(@PathVariable Long id, @RequestBody @Valid ConfiguracaoImportacaoDTO cfg) {
        return importacao.previa(id, cfg);
    }

    @Operation(summary = "Confirma a importação")
    @PostMapping("/importacoes/{id}/confirmar")
    public PreviaImportacaoDTO confirmar(@PathVariable Long id, @RequestBody @Valid ConfiguracaoImportacaoDTO cfg) {
        return importacao.confirmar(id, cfg);
    }

    @Operation(summary = "Relatório final da importação (.xlsx)")
    @GetMapping("/importacoes/{id}/relatorio")
    public ResponseEntity<byte[]> relatorio(@PathVariable Long id) {
        return Planilhas.resposta(importacao.relatorio(id));
    }

    // ---------------------------- importacao de pessoas ----------------------------

    @Operation(summary = "Comissões, eventos e tipos que podem ser importados")
    @GetMapping("/importar-pessoas/opcoes")
    public OpcoesImportarPessoasDTO opcoes(@RequestParam Long unidadeId) {
        return pessoas.opcoes(unidadeId);
    }

    @PostMapping("/importar-pessoas/previa")
    public ResultadoImportacaoPessoasDTO previaPessoas(@RequestBody @Valid ImportarPessoasDTO dto) {
        return pessoas.previa(dto);
    }

    @PostMapping("/importar-pessoas")
    public ResultadoImportacaoPessoasDTO importarPessoas(@RequestBody @Valid ImportarPessoasDTO dto) {
        return pessoas.importar(dto);
    }
}
