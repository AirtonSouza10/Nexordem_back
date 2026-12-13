package com.nexordem.hub;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.entidade.CategoriaParticipante;
import com.nexordem.entidade.TipoPessoa;
import com.nexordem.enumerator.Cargo;
import com.nexordem.repository.CategoriaParticipanteRepository;
import com.nexordem.repository.TipoPessoaRepository;

import lombok.RequiredArgsConstructor;

/**
 * Cadastros base de uma empresa nova: os tres tipos de pessoa do sistema e as categorias de participante. O
 * codigo depende desses codigos (ADVOGADO, ESTUDANTE, MEMBRO_OUVINTE...), por isso toda empresa precisa deles.
 * Idempotente: so cria o que ainda nao existe.
 */
@Service
@RequiredArgsConstructor
public class CadastrosPadraoEmpresa {

    private final TipoPessoaRepository tipos;
    private final CategoriaParticipanteRepository categorias;

    @Transactional
    public void criar(Long empresaId) {
        tipo(empresaId, TipoPessoa.ADVOGADO, "Advogado(a)", Cargo.MEMBRO, true, 1);
        tipo(empresaId, TipoPessoa.ESTUDANTE, "Estudante", Cargo.ESTUDANTE, false, 2);
        tipo(empresaId, TipoPessoa.MEMBRO_OUVINTE, "Membro ouvinte", Cargo.OUVINTE, false, 3);

        categoria(empresaId, "ADVOGADO", "Advogado(a)", null, false, 1);
        categoria(empresaId, "ADVOGADO_JOVEM", "Advogado(a) jovem", "Até 5 anos de inscrição na OAB (autodeclarado)",
                true, 2);
        categoria(empresaId, "ESTUDANTE", "Estudante", "Graduação em Direito", true, 3);
        categoria(empresaId, "ESTAGIARIO", "Estagiário(a)", "Inscrito(a) como estagiário(a) na OAB", true, 4);
        categoria(empresaId, "SERVIDOR", "Servidor(a)", "Servidor(a) da OAB", true, 5);
        categoria(empresaId, "PUBLICO_GERAL", "Público geral", null, false, 6);
        categoria(empresaId, "MEMBRO_COMISSAO", "Membro de comissão", "Integrante de comissão da OAB", false, 7);
    }

    private void tipo(Long empresaId, String codigo, String nome, Cargo cargo, boolean diretoria, int ordem) {
        if (tipos.existsByEmpresaIdAndCodigo(empresaId, codigo)) {
            return;
        }
        TipoPessoa t = TipoPessoa.novo(codigo, nome, cargo, diretoria);
        t.setEmpresaId(empresaId);
        t.setSistema(true);
        t.setOrdem(ordem);
        tipos.save(t);
    }

    private void categoria(Long empresaId, String codigo, String nome, String descricao, boolean comprovante,
            int ordem) {
        if (categorias.existsByEmpresaIdAndCodigo(empresaId, codigo)) {
            return;
        }
        CategoriaParticipante c = new CategoriaParticipante();
        c.setEmpresaId(empresaId);
        c.setCodigo(codigo);
        c.setNome(nome);
        c.setDescricao(descricao);
        c.setExigeComprovante(comprovante);
        c.setOrdem(ordem);
        categorias.save(c);
    }
}
