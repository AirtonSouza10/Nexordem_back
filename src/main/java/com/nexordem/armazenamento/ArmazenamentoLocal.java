package com.nexordem.armazenamento;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.nexordem.exceptions.RecursoNaoEncontradoException;

/** Grava os arquivos numa pasta local (ARQUIVOS_DIR). */
@Component
public class ArmazenamentoLocal implements ArmazenamentoArquivos {

    private final Path raiz;

    public ArmazenamentoLocal(@Value("${api.arquivos.diretorio:./arquivos}") String diretorio) {
        this.raiz = Path.of(diretorio).toAbsolutePath().normalize();
    }

    @Override
    public void gravar(String chave, byte[] conteudo) {
        Path destino = resolver(chave);
        try {
            Files.createDirectories(destino.getParent());
            Files.write(destino, conteudo, StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao gravar arquivo", e);
        }
    }

    @Override
    public byte[] ler(String chave) {
        Path origem = resolver(chave);
        if (!Files.exists(origem)) {
            throw new RecursoNaoEncontradoException("Arquivo", chave);
        }
        try {
            return Files.readAllBytes(origem);
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler arquivo", e);
        }
    }

    @Override
    public void remover(String chave) {
        try {
            Files.deleteIfExists(resolver(chave));
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao remover arquivo", e);
        }
    }

    /** Impede que uma chave escape da pasta raiz. */
    private Path resolver(String chave) {
        Path p = raiz.resolve(chave).normalize();
        if (!p.startsWith(raiz)) {
            throw new IllegalArgumentException("Chave de arquivo inválida");
        }
        return p;
    }
}
