package com.nexordem;

import com.nexordem.entidade.Empresa;

/** Referencias as empresas dos testes. A OAB/DF (id 1) e criada pela migration V31. */
public final class EmpresasTeste {

    private EmpresasTeste() {
    }

    /** Referencia (sem carregar) a OAB/DF, para ligar unidades e usuarios criados direto pelo repositorio. */
    public static Empresa oabdf() {
        Empresa e = new Empresa();
        e.setId(Empresa.ID_OABDF);
        return e;
    }

    /** Libera o sistema atual (GESTAO_COMISSOES_EVENTOS) para a empresa, se ainda nao estiver liberado. */
    public static void liberarSistemaAtual(com.nexordem.repository.EmpresaSistemaRepository liberacoes, Empresa e) {
        if (liberacoes.findByEmpresaIdAndSistemaCodigo(e.getId(), com.nexordem.entidade.Sistema.GESTAO_COMISSOES_EVENTOS)
                .isPresent()) {
            return;
        }
        com.nexordem.entidade.EmpresaSistema l = new com.nexordem.entidade.EmpresaSistema();
        l.setEmpresa(e);
        com.nexordem.entidade.Sistema s = new com.nexordem.entidade.Sistema();
        s.setId(com.nexordem.entidade.Sistema.ID_GESTAO_COMISSOES_EVENTOS);
        l.setSistema(s);
        l.setInicio(java.time.LocalDate.now().minusDays(1));
        liberacoes.save(l);
    }
}
