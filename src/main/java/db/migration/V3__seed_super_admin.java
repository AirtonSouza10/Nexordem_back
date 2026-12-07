package db.migration;

import java.sql.PreparedStatement;
import java.util.Map;
import java.util.TreeMap;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Cria o SUPER_ADMIN inicial. A senha vem da variavel de ambiente ADMIN_SENHA
 * (placeholder do Flyway "adminSenha") e e gravada apenas como hash BCrypt.
 */
public class V3__seed_super_admin extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        Map<String, String> placeholders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        placeholders.putAll(context.getConfiguration().getPlaceholders());
        String nome = placeholders.getOrDefault("adminNome", "Administrador");
        String email = placeholders.getOrDefault("adminEmail", "admin@nexordem.local");
        String senha = placeholders.get("adminSenha");

        if (senha == null || senha.isBlank()) {
            throw new IllegalStateException(
                    "Defina a variavel de ambiente ADMIN_SENHA (no .env ou no sistema) para criar o SUPER_ADMIN inicial.");
        }

        String hash = new BCryptPasswordEncoder().encode(senha);

        try (PreparedStatement ps = context.getConnection().prepareStatement(
                "INSERT INTO usuario (nome, email, senha_hash, perfil, ativo) VALUES (?, ?, ?, 'SUPER_ADMIN', TRUE)")) {
            ps.setString(1, nome);
            ps.setString(2, email.trim().toLowerCase());
            ps.setString(3, hash);
            ps.executeUpdate();
        }
    }
}
