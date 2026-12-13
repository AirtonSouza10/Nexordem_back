package com.nexordem.dto;

import java.util.List;

import com.nexordem.enumerator.Perfil;

/** Sistema liberado para a empresa e os perfis que ele aceita (para a secao "Acesso aos sistemas"). */
public record SistemaDisponivelDTO(String codigo, String nome, String icone, String cor, List<Perfil> perfis) {
}
