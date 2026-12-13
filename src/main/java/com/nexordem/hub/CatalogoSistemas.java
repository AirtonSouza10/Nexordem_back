package com.nexordem.hub;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.nexordem.entidade.Sistema;
import com.nexordem.enumerator.Perfil;

/**
 * Sistemas do hub no codigo: as rotas de API de cada um e os perfis que ele aceita. Faz parte do deploy (o banco
 * guarda so o que o administrador master edita: textos, icone, vitrine, ativo).
 */
public final class CatalogoSistemas {

    /**
     * Rotas comuns do hub: valem para qualquer usuario logado, fora do controle por sistema. Os usuarios da empresa
     * ficam aqui porque o administrador da empresa os gerencia para todos os sistemas (o endpoint exige o papel).
     */
    private static final List<String> COMUNS = List.of("/api/v1/auth/", "/api/v1/usuarios/", "/api/v1/hub/",
            "/api/v1/master/", "/api/v1/publico/");
    private static final Set<String> COMUNS_EXATAS = Set.of("/api/v1/auth", "/api/v1/usuarios", "/api/v1/hub",
            "/api/v1/master", "/api/v1/publico");

    /** Um sistema: codigo, prefixos de API e perfis aceitos (alem do administrador da empresa). */
    public record Entrada(String codigo, List<String> prefixos, Set<Perfil> perfis) {

        boolean atende(String uri) {
            return prefixos.stream().anyMatch(uri::startsWith);
        }
    }

    /**
     * Hoje ha um sistema: o NEXORDEM atual (comissoes, eventos, certificados e mailing) responde por todas as rotas
     * de API que nao sao comuns. Um sistema novo entra aqui com os prefixos dele, antes deste.
     */
    public static final List<Entrada> SISTEMAS = List.of(new Entrada(Sistema.GESTAO_COMISSOES_EVENTOS,
            List.of("/api/v1/"),
            Set.of(Perfil.GESTOR, Perfil.PRESIDENTE_COMISSAO, Perfil.EQUIPE_EVENTO, Perfil.MARKETING)));

    private CatalogoSistemas() {
    }

    public static boolean rotaComum(String uri) {
        return COMUNS_EXATAS.contains(uri) || COMUNS.stream().anyMatch(uri::startsWith);
    }

    /** Codigo do sistema dono da rota; vazio para rotas comuns ou fora da API. */
    public static Optional<String> sistemaDaRota(String uri) {
        if (uri == null || rotaComum(uri)) {
            return Optional.empty();
        }
        return SISTEMAS.stream().filter(e -> e.atende(uri)).map(Entrada::codigo).findFirst();
    }

    /** Perfis que o sistema aceita para um membro. */
    public static Set<Perfil> perfis(String codigo) {
        return SISTEMAS.stream().filter(e -> e.codigo().equals(codigo)).map(Entrada::perfis).findFirst()
                .orElse(Set.of());
    }
}
