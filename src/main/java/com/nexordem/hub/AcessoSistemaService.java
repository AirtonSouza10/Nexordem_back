package com.nexordem.hub;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.entidade.AcessoSistema;
import com.nexordem.entidade.Empresa;
import com.nexordem.entidade.EmpresaSistema;
import com.nexordem.entidade.Sistema;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.PapelPlataforma;
import com.nexordem.enumerator.Perfil;
import com.nexordem.repository.EmpresaRepository;
import com.nexordem.repository.EmpresaSistemaRepository;

import lombok.RequiredArgsConstructor;

/**
 * Decide, a partir do banco, se o usuario entra em um sistema e com qual perfil:
 * empresa ativa, sistema liberado e vigente para a empresa, e o usuario com acesso a ele (o administrador da
 * empresa tem acesso a todos os sistemas liberados, com o perfil SUPER_ADMIN).
 */
@Service
@RequiredArgsConstructor
public class AcessoSistemaService {

    public static final String EMPRESA_SUSPENSA = "EMPRESA_SUSPENSA";
    public static final String SISTEMA_NAO_LIBERADO = "SISTEMA_NAO_LIBERADO";
    public static final String SISTEMA_SEM_ACESSO = "SISTEMA_SEM_ACESSO";
    public static final String SEM_SISTEMA_LIBERADO = "SEM_SISTEMA_LIBERADO";

    private final EmpresaRepository empresas;
    private final EmpresaSistemaRepository liberacoes;

    /** Resultado: o perfil no sistema, ou o codigo e a mensagem da recusa. */
    public record Acesso(Perfil perfil, String codigoErro, String mensagem) {

        static Acesso liberado(Perfil perfil) {
            return new Acesso(perfil, null, null);
        }

        static Acesso negado(String codigo, String mensagem) {
            return new Acesso(null, codigo, mensagem);
        }

        public boolean isLiberado() {
            return perfil != null;
        }
    }

    /** Sistema liberado para o usuario, com o perfil dele ali. */
    public record SistemaDoUsuario(Sistema sistema, Perfil perfil) {
    }

    @Transactional(readOnly = true)
    public Acesso avaliar(Usuario u, String codigoSistema) {
        if (u.getPapel() == PapelPlataforma.ADMIN_MASTER) {
            return Acesso.negado(SISTEMA_SEM_ACESSO, "O administrador master não acessa os sistemas das empresas.");
        }
        Optional<Empresa> empresa = empresa(u);
        if (empresa.isEmpty() || !empresa.get().isAtiva()) {
            return Acesso.negado(EMPRESA_SUSPENSA, "O acesso da sua empresa está suspenso. Fale com o suporte.");
        }
        EmpresaSistema lib = liberacoes.findByEmpresaIdAndSistemaCodigo(empresa.get().getId(), codigoSistema)
                .filter(l -> l.getSistema().isAtivo() && l.isVigente(LocalDate.now())).orElse(null);
        if (lib == null) {
            return Acesso.negado(SISTEMA_NAO_LIBERADO, "Este sistema não está liberado para a sua empresa.");
        }
        Perfil perfil = perfilNoSistema(u, lib.getSistema());
        return perfil == null
                ? Acesso.negado(SISTEMA_SEM_ACESSO, "Você não tem acesso a este sistema. Fale com o administrador da sua empresa.")
                : Acesso.liberado(perfil);
    }

    /** Sistemas liberados para a empresa e para o usuario, na ordem do catalogo. */
    @Transactional(readOnly = true)
    public List<SistemaDoUsuario> sistemasDoUsuario(Usuario u) {
        List<SistemaDoUsuario> lista = new ArrayList<>();
        Optional<Empresa> empresa = empresa(u);
        if (u.getPapel() == PapelPlataforma.ADMIN_MASTER || empresa.isEmpty() || !empresa.get().isAtiva()) {
            return lista;
        }
        LocalDate hoje = LocalDate.now();
        for (EmpresaSistema l : liberacoes.findByEmpresaComSistema(empresa.get().getId())) {
            if (!l.getSistema().isAtivo() || !l.isVigente(hoje)) {
                continue;
            }
            Perfil perfil = perfilNoSistema(u, l.getSistema());
            if (perfil != null) {
                lista.add(new SistemaDoUsuario(l.getSistema(), perfil));
            }
        }
        return lista;
    }

    /**
     * Motivo para recusar o login, se houver: empresa suspensa ou nenhum sistema liberado. O master sempre entra.
     */
    @Transactional(readOnly = true)
    public Optional<Acesso> bloqueioDeLogin(Usuario u) {
        if (u.getPapel() == PapelPlataforma.ADMIN_MASTER) {
            return Optional.empty();
        }
        Optional<Empresa> empresa = empresa(u);
        if (empresa.isEmpty() || !empresa.get().isAtiva()) {
            return Optional.of(Acesso.negado(EMPRESA_SUSPENSA,
                    "O acesso da sua empresa está suspenso. Fale com o suporte."));
        }
        if (sistemasDoUsuario(u).isEmpty()) {
            return Optional.of(Acesso.negado(SEM_SISTEMA_LIBERADO,
                    "Você ainda não tem acesso a nenhum sistema. Fale com o administrador da sua empresa."));
        }
        return Optional.empty();
    }

    private Optional<Empresa> empresa(Usuario u) {
        return u.getEmpresa() == null ? Optional.empty() : empresas.findById(u.getEmpresa().getId());
    }

    private static Perfil perfilNoSistema(Usuario u, Sistema sistema) {
        if (u.getPapel() == PapelPlataforma.ADMIN_EMPRESA) {
            return Perfil.SUPER_ADMIN;
        }
        AcessoSistema a = u.getAcessos().get(sistema.getId());
        if (a == null || !a.isAtivo()) {
            return null;
        }
        try {
            Perfil p = Perfil.valueOf(a.getPerfil());
            return CatalogoSistemas.perfis(sistema.getCodigo()).contains(p) ? p : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
