package com.nexordem.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.PreferenciasUsuarioDTO;
import com.nexordem.entidade.Usuario;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.security.UsuarioLogadoUtil;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Preferencias de interface do usuario logado (guardadas em JSON na tabela usuario). */
@Service
@RequiredArgsConstructor
public class PreferenciasUsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final ObjectMapper json;

    /** Le as preferencias, completando com o padrao o que nao estiver salvo. */
    public PreferenciasUsuarioDTO ler(Usuario usuario) {
        String bruto = usuario.getPreferencias();
        if (bruto == null || bruto.isBlank()) {
            return PreferenciasUsuarioDTO.PADRAO;
        }
        try {
            return PreferenciasUsuarioDTO.PADRAO.mesclar(json.readValue(bruto, PreferenciasUsuarioDTO.class));
        } catch (JacksonException e) {
            return PreferenciasUsuarioDTO.PADRAO;
        }
    }

    @Transactional(readOnly = true)
    public PreferenciasUsuarioDTO minhas() {
        return ler(usuarioLogado());
    }

    @Transactional
    public PreferenciasUsuarioDTO atualizarMinhas(PreferenciasUsuarioDTO alteracoes) {
        Usuario usuario = usuarioLogado();
        PreferenciasUsuarioDTO novas = ler(usuario).mesclar(alteracoes);
        usuario.setPreferencias(json.writeValueAsString(novas));
        return novas;
    }

    private Usuario usuarioLogado() {
        Long id = UsuarioLogadoUtil.getUsuarioLogado().getId();
        return usuarioRepository.findById(id).orElseThrow();
    }
}
