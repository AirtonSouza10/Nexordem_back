package com.nexordem.armazenamento;

/**
 * Storage abstrato do conteudo dos arquivos. Hoje grava em disco local ({@link ArmazenamentoLocal});
 * para usar um storage S3-compativel basta outra implementacao desta interface.
 */
public interface ArmazenamentoArquivos {

    void gravar(String chave, byte[] conteudo);

    byte[] ler(String chave);

    void remover(String chave);
}
