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
    private final com.nexordem.hub.AcessoSistemaService acessoSistemas;
    private final com.nexordem.repository.EmpresaRepository empresaRepository;

    @Transactional(readOnly = true)
    public LoginResponseDTO login(LoginRequestDTO dto) {
        var credenciais = new UsernamePasswordAuthenticationToken(dto.email().trim().toLowerCase(), dto.senha());
        var auth = authenticationManager.authenticate(credenciais);
        Usuario usuario = (Usuario) auth.getPrincipal();
        exigirAcessoAoHub(usuario);
        return gerarTokens(usuario);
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
        exigirAcessoAoHub(usuario);
        return gerarTokens(usuario);
    }

    @Transactional(readOnly = true)
    public UsuarioLogadoDTO usuarioLogado() {
        Long id = UsuarioLogadoUtil.getUsuarioLogado().getId();
        return toDTO(usuarioRepository.findById(id).orElseThrow());
    }

    /** Empresa suspensa ou usuario sem nenhum sistema liberado nao entram (o master sempre entra). */
    private void exigirAcessoAoHub(Usuario usuario) {
        acessoSistemas.bloqueioDeLogin(usuario).ifPresent(a -> {
            throw new com.nexordem.exceptions.AcessoNegadoException(a.codigoErro(), a.mensagem());
        });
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
        var empresa = usuario.getEmpresa() == null ? null
                : empresaRepository.findById(usuario.getEmpresa().getId())
                        .map(e -> new UsuarioLogadoDTO.EmpresaResumo(e.getId(), e.getNome(), e.getNomeExibicao(),
                                e.getSlug(), e.getLogotipoArquivoId() == null ? null
                                        : ArquivoService.URL_PUBLICA + e.getLogotipoArquivoId()))
                        .orElse(null);
        var sistemas = acessoSistemas.sistemasDoUsuario(usuario).stream()
                .map(s -> new UsuarioLogadoDTO.SistemaLiberado(s.sistema().getCodigo(), s.sistema().getNome(),
                        s.sistema().getDescricaoCurta(), s.sistema().getIcone(), s.sistema().getCor(),
                        s.sistema().getRotaEntrada(), s.perfil()))
                .toList();
        return new UsuarioLogadoDTO(usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getPerfilGravado(),
                unidades, preferenciasService.ler(usuario), usuario.getPapel(), empresa, sistemas);
    }
}
