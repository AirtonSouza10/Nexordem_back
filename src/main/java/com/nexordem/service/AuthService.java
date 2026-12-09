package com.nexordem.service;

import java.util.Comparator;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.LoginRequestDTO;
import com.nexordem.dto.LoginResponseDTO;
import com.nexordem.dto.UnidadeResumoDTO;
import com.nexordem.dto.UsuarioLogadoDTO;
import com.nexordem.entidade.Usuario;
import com.nexordem.mapper.UnidadeMapper;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.security.TokenService;
import com.nexordem.security.UsuarioLogadoUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final TokenService tokenService;
    private final UsuarioRepository usuarioRepository;
    private final UnidadeMapper unidadeMapper;
    private final PreferenciasUsuarioService preferenciasService;

    @Transactional(readOnly = true)
    public LoginResponseDTO login(LoginRequestDTO dto) {
        var credenciais = new UsernamePasswordAuthenticationToken(dto.email().trim().toLowerCase(), dto.senha());
        var auth = authenticationManager.authenticate(credenciais);
        return gerarTokens((Usuario) auth.getPrincipal());
    }

    @Transactional(readOnly = true)
    public LoginResponseDTO refresh(String refreshToken) {
        String login = tokenService.validateToken(refreshToken, TokenService.TIPO_REFRESH);
        if (login.isEmpty()) {
            throw new BadCredentialsException("Refresh token inválido");
        }
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(login)
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new BadCredentialsException("Usuário inativo"));
        return gerarTokens(usuario);
    }

    @Transactional(readOnly = true)
    public UsuarioLogadoDTO usuarioLogado() {
        Long id = UsuarioLogadoUtil.getUsuarioLogado().getId();
        return toDTO(usuarioRepository.findById(id).orElseThrow());
    }

    private LoginResponseDTO gerarTokens(Usuario usuario) {
        Usuario completo = usuarioRepository.findById(usuario.getId()).orElseThrow();
        return new LoginResponseDTO(tokenService.generateAccessToken(completo),
                tokenService.generateRefreshToken(completo), "Bearer", tokenService.getAccessExpiration(),
                toDTO(completo));
    }

    private UsuarioLogadoDTO toDTO(Usuario usuario) {
        var unidades = usuario.getUnidades().stream()
                .map(unidadeMapper::toResumo)
                .sorted(Comparator.comparing(UnidadeResumoDTO::nome))
                .toList();
        return new UsuarioLogadoDTO(usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getPerfil(), unidades,
                preferenciasService.ler(usuario));
    }
}
