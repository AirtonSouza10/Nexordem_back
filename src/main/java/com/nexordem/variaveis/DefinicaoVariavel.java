package com.nexordem.variaveis;

/**
 * Uma variavel disponivel num contexto.
 *
 * @param chave nome usado no texto: {{chave}}
 * @param exemplo valor de exemplo (pre-visualizacao sem dados reais), ja formatado
 * @param exemploBruto valor de origem do exemplo, para as formatacoes (data ISO, minutos); nulo se nao houver
 * @param bruta o valor e HTML gerado pelo sistema (QR code, logotipo...): nao e escapado nem formatado
 */
public record DefinicaoVariavel(String chave, String rotulo, String descricao, TipoVariavel tipo, GrupoVariavel grupo,
        String exemplo, String exemploBruto, boolean bruta) {

    static DefinicaoVariavel texto(String chave, String rotulo, GrupoVariavel grupo, String exemplo) {
        return new DefinicaoVariavel(chave, rotulo, rotulo, TipoVariavel.TEXTO, grupo, exemplo, null, false);
    }

    DefinicaoVariavel descrita(String descricao) {
        return new DefinicaoVariavel(chave, rotulo, descricao, tipo, grupo, exemplo, exemploBruto, bruta);
    }

    DefinicaoVariavel rotulada(String novoRotulo) {
        return new DefinicaoVariavel(chave, novoRotulo, novoRotulo.equals(descricao) ? novoRotulo : descricao, tipo,
                grupo, exemplo, exemploBruto, bruta);
    }

    DefinicaoVariavel exemplo(String novoExemplo) {
        return new DefinicaoVariavel(chave, rotulo, descricao, tipo, grupo, novoExemplo, exemploBruto, bruta);
    }

    DefinicaoVariavel tipo(TipoVariavel novoTipo, String bruto) {
        return new DefinicaoVariavel(chave, rotulo, descricao, novoTipo, grupo, exemplo, bruto, bruta);
    }

    DefinicaoVariavel bruta(TipoVariavel novoTipo) {
        return new DefinicaoVariavel(chave, rotulo, descricao, novoTipo, grupo, exemplo, exemploBruto, true);
    }

    DefinicaoVariavel grupo(GrupoVariavel novoGrupo) {
        return new DefinicaoVariavel(chave, rotulo, descricao, tipo, novoGrupo, exemplo, exemploBruto, bruta);
    }
}
