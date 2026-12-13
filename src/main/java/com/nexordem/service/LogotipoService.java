package com.nexordem.service;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.dto.LogotipoDTO;
import com.nexordem.dto.LogotipoEfetivoDTO;
import com.nexordem.dto.LogotiposEfetivosDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.Logotipo;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.CorFundoLogotipo;
import com.nexordem.enumerator.FormatoLogotipo;
import com.nexordem.enumerator.OrigemLogotipo;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.enumerator.VarianteLogotipo;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.logotipo.RenderizadorLogotipo;
import com.nexordem.logotipo.SanitizadorSvg;
import com.nexordem.repository.LogotipoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.security.EscopoUnidadeService;

import lombok.RequiredArgsConstructor;

/**
 * Logotipos do cliente: upload (SVG sanitizado + PNG em alta, raster validado), padrao por variante,
 * remocao e a hierarquia de fallback usada em todo o sistema:
 * <b>unidade -> unidade superior (sede) -> logotipo geral do cliente -> Nexordem (fixo)</b>.
 */
@Service
@RequiredArgsConstructor
public class LogotipoService {

    public static final long TAMANHO_MAXIMO = 2L * 1024 * 1024;
    private static final java.util.regex.Pattern TEXTO_EM_SVG = java.util.regex.Pattern
            .compile("<(?:[\\w-]+:)?text[\\s>]");
    private static final int LADO_MINIMO = 16;
    private static final int MAX_NIVEIS = 10;

    private final LogotipoRepository repository;
    private final UnidadeRepository unidadeRepository;
    private final ArquivoService arquivoService;
    private final SanitizadorSvg sanitizador;
    private final RenderizadorLogotipo renderizador;
    private final EscopoUnidadeService escopo;
    private final AuditoriaService auditoria;
    private final com.nexordem.hub.EmpresaPublica empresaPublica;

    // ------------------------------------------------------------------ consulta

    @Transactional(readOnly = true)
    public List<LogotipoDTO> listar(Long unidadeId) {
        if (unidadeId != null) {
            escopo.verificarAcesso(unidadeId);
        }
        return repository.listarAtivos(escopo.exigirEmpresaId(), unidadeId).stream().map(l -> toDTO(l, List.of()))
                .toList();
    }

    /** Logotipos que valem para a unidade (ou so os gerais da empresa do usuario, se unidadeId for nulo). */
    @Transactional(readOnly = true)
    public LogotiposEfetivosDTO efetivos(Long unidadeId) {
        return efetivos(null, unidadeId);
    }

    /**
     * Logotipos que valem para a unidade; sem unidade, os gerais da empresa informada (nula: a do usuario logado
     * ou, nas telas publicas, a empresa padrao).
     */
    @Transactional(readOnly = true)
    public LogotiposEfetivosDTO efetivos(Long empresaId, Long unidadeId) {
        Cadeia cadeia = cadeia(unidadeId, empresaId);
        Map<VarianteLogotipo, LogotipoEfetivoDTO> efetivos = new EnumMap<>(VarianteLogotipo.class);
        for (VarianteLogotipo v : VarianteLogotipo.values()) {
            if (v != VarianteLogotipo.PARCEIRO) {
                efetivos.put(v, resolver(cadeia, v));
            }
        }
        return new LogotiposEfetivosDTO(unidadeId, cadeia.isEmpty() ? null : cadeia.getFirst().getNome(),
                efetivos.get(VarianteLogotipo.PRINCIPAL), efetivos.get(VarianteLogotipo.FUNDO_ESCURO),
                efetivos.get(VarianteLogotipo.SIMBOLO), efetivos.get(VarianteLogotipo.MONOCROMATICO),
                parceiros(cadeia));
    }

    /** Unidade e superiores (da mais especifica para a mais geral) e a empresa dona delas. */
    private record Cadeia(Long empresaId, List<Unidade> unidades) {

        boolean isEmpty() {
            return unidades.isEmpty();
        }

        Unidade getFirst() {
            return unidades.getFirst();
        }
    }

    /** Logotipo efetivo de uma variante (unico ponto de fallback do backend). */
    @Transactional(readOnly = true)
    public LogotipoEfetivoDTO efetivo(Long unidadeId, VarianteLogotipo variante) {
        return resolver(cadeia(unidadeId, null), variante);
    }

    /** Entidade efetiva (para PDF/e-mail lerem o conteudo); vazio = usar o logotipo fixo do Nexordem. */
    @Transactional(readOnly = true)
    public Optional<Logotipo> efetivoEntidade(Long unidadeId, VarianteLogotipo variante) {
        return buscarNaCadeia(cadeia(unidadeId, null), variante);
    }

    private LogotipoEfetivoDTO resolver(Cadeia cadeia, VarianteLogotipo variante) {
        for (int i = 0; i < cadeia.unidades().size(); i++) {
            Optional<Logotipo> l = repository.buscarPadrao(cadeia.empresaId(), cadeia.unidades().get(i).getId(), variante);
            if (l.isPresent()) {
                return efetivoDTO(l.get(), i == 0 ? OrigemLogotipo.UNIDADE : OrigemLogotipo.UNIDADE_SUPERIOR);
            }
        }
        return repository.buscarPadrao(cadeia.empresaId(), null, variante).map(l -> efetivoDTO(l, OrigemLogotipo.CLIENTE))
                .orElseGet(() -> LogotipoEfetivoDTO.nexordem(variante));
    }

    /** Parceiros do primeiro nivel que tiver algum (unidade, superior, cliente). */
    private List<LogotipoEfetivoDTO> parceiros(Cadeia cadeia) {
        NivelParceiros n = nivelParceiros(cadeia);
        return n.logotipos().stream().map(l -> efetivoDTO(l, n.origem())).toList();
    }

    private record NivelParceiros(OrigemLogotipo origem, List<Logotipo> logotipos) {
    }

    private NivelParceiros nivelParceiros(Cadeia cadeia) {
        List<Long> niveis = new ArrayList<>(cadeia.unidades().stream().map(Unidade::getId).toList());
        niveis.add(null);
        for (int i = 0; i < niveis.size(); i++) {
            Long id = niveis.get(i);
            OrigemLogotipo origem = id == null ? OrigemLogotipo.CLIENTE
                    : i == 0 ? OrigemLogotipo.UNIDADE : OrigemLogotipo.UNIDADE_SUPERIOR;
            List<Logotipo> lista = repository.listarAtivos(cadeia.empresaId(), id).stream()
                    .filter(l -> l.getVariante() == VarianteLogotipo.PARCEIRO).toList();
            if (!lista.isEmpty()) {
                return new NivelParceiros(origem, lista);
            }
        }
        return new NivelParceiros(OrigemLogotipo.NEXORDEM, List.of());
    }

    /**
     * Arquivo (PNG para impressao, se houver) de um logotipo, ja lido dentro da transacao: quem gera PDF ou e-mail
     * le o conteudo depois, sem depender da sessao do banco.
     */
    public record FonteImpressao(Long logotipoId, String nome, UUID arquivoId, String chave) {

        static FonteImpressao de(Logotipo l) {
            Arquivo a = l.arquivoParaImpressao();
            return new FonteImpressao(l.getId(), l.getNome(), a.getId(), a.getChave());
        }
    }

    /** Logotipos efetivos da unidade para PDF/e-mail. Variante ausente = usar o logotipo fixo do Nexordem. */
    public record ParaImpressao(String unidadeNome, Map<VarianteLogotipo, FonteImpressao> variantes,
            List<FonteImpressao> parceiros) {
    }

    @Transactional(readOnly = true)
    public ParaImpressao paraImpressao(Long unidadeId) {
        Cadeia cadeia = cadeia(unidadeId, null);
        Map<VarianteLogotipo, FonteImpressao> variantes = new EnumMap<>(VarianteLogotipo.class);
        for (VarianteLogotipo v : VarianteLogotipo.values()) {
            if (v != VarianteLogotipo.PARCEIRO) {
                buscarNaCadeia(cadeia, v).ifPresent(l -> variantes.put(v, FonteImpressao.de(l)));
            }
        }
        return new ParaImpressao(cadeia.isEmpty() ? null : cadeia.getFirst().getNome(), variantes,
                nivelParceiros(cadeia).logotipos().stream().map(FonteImpressao::de).toList());
    }

    private Optional<Logotipo> buscarNaCadeia(Cadeia cadeia, VarianteLogotipo variante) {
        for (Unidade u : cadeia.unidades()) {
            Optional<Logotipo> l = repository.buscarPadrao(cadeia.empresaId(), u.getId(), variante);
            if (l.isPresent()) {
                return l;
            }
        }
        return repository.buscarPadrao(cadeia.empresaId(), null, variante);
    }

    /**
     * A unidade e suas superiores, da mais especifica para a mais geral, com a empresa dona. Sem unidade: a empresa
     * informada, a do usuario logado ou a empresa padrao das telas publicas.
     */
    private Cadeia cadeia(Long unidadeId, Long empresaSemUnidade) {
        List<Unidade> cadeia = new ArrayList<>();
        if (unidadeId == null) {
            return new Cadeia(empresaSemUnidade != null ? empresaSemUnidade : empresaDoContexto(), cadeia);
        }
        Unidade u = unidadeRepository.findById(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId));
        while (u != null && cadeia.size() < MAX_NIVEIS && !cadeia.contains(u)) {
            cadeia.add(u);
            u = u.getUnidadePai();
        }
        return new Cadeia(cadeia.getFirst().getEmpresa().getId(), cadeia);
    }

    private Long empresaDoContexto() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof com.nexordem.entidade.Usuario u && u.getEmpresa() != null) {
            return u.getEmpresa().getId();
        }
        return empresaPublica.id(null);
    }

    // ------------------------------------------------------------------ alteracao

    @Transactional
    public LogotipoDTO enviar(MultipartFile multipart, Long unidadeId, VarianteLogotipo variante, String nome,
            CorFundoLogotipo corFundo, Boolean padrao) {
        verificarGestao(unidadeId);
        if (variante == null) {
            throw new NegocioException("VARIANTE_OBRIGATORIA", "Informe a variante do logotipo.");
        }
        byte[] conteudo = bytes(multipart);
        if (conteudo.length > TAMANHO_MAXIMO) {
            throw new NegocioException("ARQUIVO_GRANDE", "O logotipo passa do limite de 2 MB.");
        }
        Unidade unidade = unidadeId == null ? null
                : unidadeRepository.findById(unidadeId)
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId));

        List<String> avisos = new ArrayList<>();
        Logotipo l = new Logotipo();
        String nomeArquivo = multipart.getOriginalFilename();
        String tipoReal = ArquivoService.detectarTipo(conteudo);

        if ("image/svg+xml".equals(tipoReal) || tipoReal == null && contemSvg(conteudo)) {
            SanitizadorSvg.Resultado limpo = sanitizador.sanitizar(conteudo);
            RenderizadorLogotipo.Imagem png = renderizador.svgParaPng(limpo.svg());
            l.setFormato(FormatoLogotipo.SVG);
            l.setArquivo(arquivoService.gravar(limpo.svg(), trocarExtensao(nomeArquivo, ".svg"), TipoUpload.LOGOTIPO,
                    true));
            l.setPngArquivo(arquivoService.gravar(png.png(), trocarExtensao(nomeArquivo, ".png"), TipoUpload.IMAGEM,
                    true));
            l.setLarguraPx(limpo.larguraPx() != null ? limpo.larguraPx() : png.largura());
            l.setAlturaPx(limpo.alturaPx() != null ? limpo.alturaPx() : png.altura());
            if (!limpo.removidos().isEmpty()) {
                avisos.add("Removemos do SVG itens não permitidos por segurança (scripts, links ou referências "
                        + "externas). Confira a pré-visualização.");
            }
            if (TEXTO_EM_SVG.matcher(new String(limpo.svg(), java.nio.charset.StandardCharsets.UTF_8)).find()) {
                avisos.add("O SVG tem textos escritos com fonte. Nos PDFs e e-mails a fonte pode ser outra e o texto "
                        + "pode mudar de tamanho; para ficar igual em todo lugar, converta os textos em curvas "
                        + "(\"criar contornos\") no programa de desenho.");
            }
        } else if (tipoReal != null && tipoReal.startsWith("image/")) {
            BufferedImage img = renderizador.lerRaster(conteudo);
            if (img.getWidth() < LADO_MINIMO || img.getHeight() < LADO_MINIMO) {
                throw new NegocioException("IMAGEM_PEQUENA", "A imagem é pequena demais para um logotipo.");
            }
            int minimo = variante == VarianteLogotipo.SIMBOLO ? 256 : 600;
            if (img.getWidth() < minimo) {
                avisos.add("A imagem tem %d px de largura; o recomendado é ao menos %d px para não pixelar na "
                        .formatted(img.getWidth(), minimo) + "impressão. Se possível, envie em SVG.");
            }
            l.setFormato(switch (tipoReal) {
                case "image/png" -> FormatoLogotipo.PNG;
                case "image/jpeg" -> FormatoLogotipo.JPG;
                default -> FormatoLogotipo.WEBP;
            });
            l.setArquivo(arquivoService.gravar(conteudo, nomeArquivo, TipoUpload.LOGOTIPO, true));
            if (l.getFormato() == FormatoLogotipo.WEBP) {
                // o gerador de PDF nao le WEBP: guarda uma copia em PNG
                l.setPngArquivo(arquivoService.gravar(renderizador.paraPng(img), trocarExtensao(nomeArquivo, ".png"),
                        TipoUpload.IMAGEM, true));
            }
            l.setLarguraPx(img.getWidth());
            l.setAlturaPx(img.getHeight());
        } else {
            throw new NegocioException("TIPO_ARQUIVO_INVALIDO", "Envie um logotipo SVG, PNG, JPG ou WebP.");
        }

        l.setEmpresaId(unidade == null ? escopo.exigirEmpresaId() : unidade.getEmpresa().getId());
        l.setUnidade(unidade);
        l.setVariante(variante);
        l.setNome(nomeOuPadrao(nome, nomeArquivo, variante));
        l.setCorFundoRecomendada(corFundo != null ? corFundo
                : variante == VarianteLogotipo.FUNDO_ESCURO ? CorFundoLogotipo.ESCURO : CorFundoLogotipo.CLARO);
        l.setCriadoPor(escopo.usuarioLogado().getId());
        repository.save(l);

        boolean temPadrao = repository.buscarPadrao(l.getEmpresaId(), unidadeId, variante).isPresent();
        if (variante != VarianteLogotipo.PARCEIRO && (Boolean.TRUE.equals(padrao) || !temPadrao)) {
            tornarPadrao(l);
        }
        auditoria.registrar("Logotipo", l.getId(), AcaoAuditoria.CRIACAO, null, resumo(l));
        return toDTO(l, avisos);
    }

    @Transactional
    public LogotipoDTO definirPadrao(Long id) {
        Logotipo l = buscarGerenciavel(id);
        if (l.getVariante() == VarianteLogotipo.PARCEIRO) {
            throw new NegocioException("PARCEIRO_SEM_PADRAO", "Logotipos de parceiros não têm padrão.");
        }
        Map<String, Object> antes = resumo(l);
        tornarPadrao(l);
        auditoria.registrar("Logotipo", l.getId(), AcaoAuditoria.EDICAO, antes, resumo(l));
        return toDTO(l, List.of());
    }

    /** Remove (inativa). Se era o padrao, o mais recente da mesma variante assume. */
    @Transactional
    public void remover(Long id) {
        Logotipo l = buscarGerenciavel(id);
        Map<String, Object> antes = resumo(l);
        boolean eraPadrao = l.isPadrao();
        l.setAtivo(false);
        l.setPadrao(false);
        repository.flush();
        if (eraPadrao) {
            Long unidadeId = l.getUnidade() == null ? null : l.getUnidade().getId();
            repository.listarAtivos(l.getEmpresaId(), unidadeId).stream().filter(o -> o.getVariante() == l.getVariante()).findFirst()
                    .ifPresent(this::tornarPadrao);
        }
        auditoria.registrar("Logotipo", l.getId(), AcaoAuditoria.EXCLUSAO, antes, resumo(l));
    }

    private void tornarPadrao(Logotipo l) {
        Long unidadeId = l.getUnidade() == null ? null : l.getUnidade().getId();
        repository.limparPadrao(l.getEmpresaId(), unidadeId, l.getVariante(), l.getId());
        l.setPadrao(true);
        repository.flush();
    }

    private Logotipo buscarGerenciavel(Long id) {
        Logotipo l = repository.findById(id).filter(Logotipo::isAtivo)
                .filter(x -> x.getEmpresaId().equals(escopo.exigirEmpresaId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Logotipo", id));
        verificarGestao(l.getUnidade() == null ? null : l.getUnidade().getId());
        return l;
    }

    /** SUPER_ADMIN gerencia todos (inclusive os gerais do cliente); GESTOR, os das suas unidades. */
    private void verificarGestao(Long unidadeId) {
        if (unidadeId == null) {
            if (!escopo.isSuperAdmin()) {
                throw new AcessoNegadoException("Só o administrador da empresa altera os logotipos gerais.");
            }
            return;
        }
        escopo.verificarAcesso(unidadeId);
    }

    // ------------------------------------------------------------------ apoio

    private LogotipoDTO toDTO(Logotipo l, List<String> avisos) {
        Unidade u = l.getUnidade();
        return new LogotipoDTO(l.getId(), u == null ? null : u.getId(), u == null ? null : u.getNome(), l.getNome(),
                l.getVariante(), l.getFormato(), l.getLarguraPx(), l.getAlturaPx(), l.getCorFundoRecomendada(),
                l.isPadrao(), ArquivoService.urlPublica(l.getArquivo()),
                ArquivoService.urlPublica(l.arquivoParaImpressao()), l.getCriadoEm(), List.copyOf(avisos));
    }

    private static LogotipoEfetivoDTO efetivoDTO(Logotipo l, OrigemLogotipo origem) {
        return new LogotipoEfetivoDTO(l.getVariante(), origem, l.getId(),
                l.getUnidade() == null ? null : l.getUnidade().getId(), l.getNome(),
                ArquivoService.urlPublica(l.getArquivo()), ArquivoService.urlPublica(l.arquivoParaImpressao()),
                l.getLarguraPx(), l.getAlturaPx());
    }

    private static Map<String, Object> resumo(Logotipo l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("unidadeId", l.getUnidade() == null ? null : l.getUnidade().getId());
        m.put("nome", l.getNome());
        m.put("variante", l.getVariante());
        m.put("formato", l.getFormato());
        m.put("arquivo", l.getArquivo() == null ? null : l.getArquivo().getId());
        m.put("padrao", l.isPadrao());
        m.put("ativo", l.isAtivo());
        return m;
    }

    private static byte[] bytes(MultipartFile f) {
        if (f == null || f.isEmpty()) {
            throw new NegocioException("ARQUIVO_VAZIO", "Envie um arquivo.");
        }
        try {
            return f.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean contemSvg(byte[] b) {
        String inicio = new String(b, 0, Math.min(b.length, 4096), java.nio.charset.StandardCharsets.UTF_8);
        return inicio.contains("<svg");
    }

    private static String trocarExtensao(String nome, String ext) {
        if (nome == null || nome.isBlank()) {
            return "logotipo" + ext;
        }
        int ponto = nome.lastIndexOf('.');
        return (ponto > 0 ? nome.substring(0, ponto) : nome) + ext;
    }

    private static String nomeOuPadrao(String nome, String nomeArquivo, VarianteLogotipo v) {
        if (nome != null && !nome.isBlank()) {
            return nome.trim().length() > 120 ? nome.trim().substring(0, 120) : nome.trim();
        }
        if (nomeArquivo != null && !nomeArquivo.isBlank()) {
            String n = nomeArquivo.replaceAll("\\.[A-Za-z0-9]+$", "").replace('\\', '/');
            n = n.substring(n.lastIndexOf('/') + 1);
            return n.length() > 120 ? n.substring(0, 120) : n;
        }
        return switch (v) {
            case PRINCIPAL -> "Logotipo principal";
            case FUNDO_ESCURO -> "Logotipo para fundo escuro";
            case SIMBOLO -> "Símbolo";
            case MONOCROMATICO -> "Logotipo monocromático";
            case PARCEIRO -> "Parceiro";
        };
    }
}
