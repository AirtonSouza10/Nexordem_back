package com.nexordem.hub;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.repository.UsuarioRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Cria o administrador master (dono da plataforma) na subida da aplicacao, a partir das variaveis de ambiente
 * MASTER_EMAIL, MASTER_SENHA e MASTER_NOME. Sem e-mail ou sem senha, nao faz nada. Se o e-mail ja existe, nao
 * altera nada (nem a senha): a variavel serve so para criar o primeiro master. A senha e gravada so como hash.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CriadorAdminMaster implements ApplicationRunner {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${hub.master.email:}")
    private String email;

    @Value("${hub.master.senha:}")
    private String senha;

    @Value("${hub.master.nome:Administrador master}")
    private String nome;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        criarSeConfigurado();
    }

    /** @return true se criou o usuario agora. */
    @Transactional
    public boolean criarSeConfigurado() {
        if (email == null || email.isBlank() || senha == null || senha.isBlank()) {
            return false;
        }
        String login = email.trim().toLowerCase();
        var existente = usuarioRepository.findByEmailIgnoreCase(login);
        if (existente.isPresent()) {
            if (existente.get().getPerfil() != Perfil.ADMIN_MASTER) {
                log.warn("MASTER_EMAIL pertence a um usuário de empresa; o administrador master não foi criado.");
            }
            return false;
        }
        if (senha.length() < 8) {
            log.warn("MASTER_SENHA precisa ter pelo menos 8 caracteres; o administrador master não foi criado.");
            return false;
        }
        Usuario master = new Usuario();
        master.setNome(nome == null || nome.isBlank() ? "Administrador master" : nome.trim());
        master.setEmail(login);
        master.setSenhaHash(passwordEncoder.encode(senha));
        master.setPerfil(Perfil.ADMIN_MASTER);
        master.setEmpresa(null);
        usuarioRepository.save(master);
        log.info("Administrador master criado (id {}).", master.getId());
        return true;
    }
}
