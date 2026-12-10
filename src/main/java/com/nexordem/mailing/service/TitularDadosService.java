package com.nexordem.mailing.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.mailing.entidade.CampanhaEnvio;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.enumerator.MotivoSupressao;
import com.nexordem.mailing.repository.CampanhaEnvioRepository;
import com.nexordem.mailing.repository.CampanhaMailingRepository;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.mailing.repository.SupressaoEmailRepository;
import com.nexordem.service.AuditoriaService;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Direitos do titular (LGPD, art. 18): exportar tudo o que o mailing guarda sobre um contato e excluir os dados
 * dele. A exclusao apaga o contato e anonimiza o historico de envios; por padrao o e-mail continua na lista de
 * supressao (so o endereco), para que ele nao volte a receber campanhas numa importacao futura.
 */
@Service
@RequiredArgsConstructor
public class TitularDadosService {

    private final ContatoService contatos;
    private final ContatoRepository contatoRepository;
    private final CampanhaEnvioRepository envios;
    private final CampanhaMailingRepository campanhas;
    private final SupressaoEmailRepository supressaoRepository;
    private final SupressaoService supressao;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;
    private final ObjectMapper json;

    /** Tudo o que existe sobre o contato, em JSON (para entregar ao titular). */
    @Transactional
    public Map<String, Object> exportar(Long contatoId) {
        Contato c = contatos.carregar(contatoId);
        acesso.exigirGestao(c.getUnidadeId());
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("geradoEm", LocalDateTime.now().toString());
        d.put("nome", c.getNome());
        d.put("email", c.getEmail());
        d.put("telefone", c.getTelefone());
        d.put("organizacao", c.getOrganizacao());
        d.put("cargo", c.getCargo());
        d.put("cidade", c.getCidade());
        d.put("uf", c.getUf());
        d.put("categoria", c.getCategoria() == null ? null : c.getCategoria().getNome());
        d.put("camposExtras", json.readValue(c.getCamposExtras() == null ? "{}" : c.getCamposExtras(),
                new TypeReference<Map<String, Object>>() {
                }));
        d.put("status", c.getStatus());
        d.put("baseLegal", c.getBaseLegalLgpd());
        d.put("origem", c.getOrigem());
        d.put("consentimentoEm", texto(c.getConsentimentoEm()));
        d.put("descadastradoEm", texto(c.getDescadastradoEm()));
        d.put("motivoDescadastro", c.getMotivoDescadastro());
        d.put("cadastradoEm", texto(c.getCriadoEm()));
        List<Map<String, Object>> recebidos = new ArrayList<>();
        for (CampanhaEnvio e : envios.findByContatoId(c.getId())) {
            Map<String, Object> r = new LinkedHashMap<>();
            var campanha = campanhas.findById(e.getCampanhaId()).orElse(null);
            r.put("campanha", campanha == null ? null : campanha.getNome());
            r.put("assunto", campanha == null ? null : campanha.getAssunto());
            r.put("situacao", e.getStatus());
            r.put("enviadoEm", texto(e.getEnviadoEm()));
            r.put("abertoEm", texto(e.getAbertoEm()));
            r.put("aberturas", e.getTotalAberturas());
            r.put("clicadoEm", texto(e.getClicadoEm()));
            r.put("cliques", e.getTotalCliques());
            r.put("descadastrouPorEsteEmail", texto(e.getDescadastradoEm()));
            recebidos.add(r);
        }
        d.put("campanhasRecebidas", recebidos);
        d.put("naListaDeSupressao", supressao.suprimido(c.getUnidadeId(), c.getEmailNormalizado()));
        auditoria.registrar(ContatoService.ENTIDADE, c.getId(), AcaoAuditoria.EXPORTACAO, null,
                Map.of("acao", "exportacao-titular"));
        return d;
    }

    /**
     * Exclui o contato a pedido do titular.
     *
     * @param manterBloqueio mantem so o e-mail na supressao (nao recebe mais campanhas da unidade)
     */
    @Transactional
    public void excluir(Long contatoId, boolean manterBloqueio) {
        Contato c = contatos.carregar(contatoId);
        acesso.exigirGestao(c.getUnidadeId());
        Long unidadeId = c.getUnidadeId();
        String email = c.getEmailNormalizado();
        for (CampanhaEnvio e : envios.findByContatoId(c.getId())) {
            String anonimo = "removido-" + e.getId() + "@anonimo.invalid";
            envios.anonimizarMensagem(e.getId(), anonimo);
            e.setEmail(anonimo);
            e.setNome(null);
            e.setContatoId(null);
            e.setErro(null);
        }
        envios.flush();
        if (manterBloqueio) {
            supressao.suprimir(unidadeId, email, MotivoSupressao.MANUAL, "Exclusão a pedido do titular (LGPD)",
                    acesso.usuarioId());
        } else {
            supressaoRepository.deleteByUnidadeIdAndEmail(unidadeId, email);
        }
        contatoRepository.delete(c);
        contatoRepository.flush();
        // sem dados pessoais no registro de auditoria
        auditoria.registrar(ContatoService.ENTIDADE, contatoId, AcaoAuditoria.EXCLUSAO, null,
                Map.of("acao", "exclusao-titular", "unidadeId", unidadeId, "manterBloqueio", manterBloqueio));
    }

    private static String texto(LocalDateTime d) {
        return d == null ? null : d.toString();
    }
}
