package br.com.sistemadeestoque.usuarios;

import br.com.sistemadeestoque.seguranca.Identidade;
import br.com.sistemadeestoque.auditoria.ContextoAuditoria;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UsuariosServico implements UserDetailsService {
    private final JdbcTemplate banco;
    private final PasswordEncoder encoder;

    public record Usuario(long id, String login, String nome, Perfil perfil, boolean ativo) {}

    public UsuariosServico(JdbcTemplate banco, PasswordEncoder encoder) {
        this.banco = banco;
        this.encoder = encoder;
    }

    public static String normalizarLogin(String login) {
        return login == null ? "" : login.strip().toLowerCase(Locale.ROOT);
    }

    private String loginValido(String login) {
        String normal = normalizarLogin(login);
        if (!normal.matches("[a-z0-9][a-z0-9._-]{2,79}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Login inválido");
        }
        return normal;
    }

    private String nomeValido(String nome) {
        if (nome == null || nome.isBlank() || nome.length() > 150) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nome inválido");
        }
        return nome.strip();
    }

    private String hashSeguro(String senha) {
        if (senha == null || senha.length() < 12 || senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Senha fora dos limites permitidos");
        }
        return encoder.encode(senha);
    }

    @Override
    public UserDetails loadUserByUsername(String login) {
        String normal = normalizarLogin(login);
        if (!normal.matches("[a-z0-9][a-z0-9._-]{2,79}")) {
            throw new UsernameNotFoundException("Credenciais inválidas");
        }
        return banco.query(
            "SELECT id,login,senha_hash,perfil,ativo,versao_sessao FROM usuarios WHERE login=?",
            (rs, i) -> new Identidade(rs.getLong("id"), rs.getString("login"), rs.getString("senha_hash"),
                rs.getString("perfil"), rs.getBoolean("ativo"), rs.getLong("versao_sessao")), normal)
            .stream().findFirst().orElseThrow(() -> new UsernameNotFoundException("Credenciais inválidas"));
    }

    public boolean sessaoValida(Identidade identidade) {
        return Boolean.TRUE.equals(banco.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM usuarios WHERE id=? AND login=? AND perfil=? AND ativo AND versao_sessao=?)",
            Boolean.class, identidade.id(), identidade.getUsername(), identidade.perfil(), identidade.versao()));
    }

    private void bloquearAdministracao() {
        // Serializa alterações administrativas e provisionamento inicial.
        banco.execute("SELECT pg_advisory_xact_lock(582019)");
    }

    private void exigirAdministrador(Identidade identidade) {
        if (!"ADMINISTRADOR".equals(identidade.perfil()) || !sessaoValida(identidade)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    @Transactional
    public void inicializarAdministrador(String login, String nome, String senha) {
        bloquearAdministracao();
        if (Boolean.TRUE.equals(banco.queryForObject("SELECT EXISTS(SELECT 1 FROM usuarios)", Boolean.class))) {
            return;
        }
        inserir(login, nome, senha, Perfil.ADMINISTRADOR);
    }

    private Usuario inserir(String login, String nome, String senha, Perfil perfil) {
        String normal = loginValido(login);
        String nomeLimpo = nomeValido(nome);
        if (perfil == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String hash = hashSeguro(senha);
        Long id = banco.queryForObject(
            "INSERT INTO usuarios(login,nome,senha_hash,perfil) VALUES (?,?,?,?) RETURNING id",
            Long.class, normal, nomeLimpo, hash, perfil.name());
        return new Usuario(id, normal, nomeLimpo, perfil, true);
    }

    @Transactional
    public Usuario criar(Identidade administrador, String login, String nome, String senha, Perfil perfil) {
        bloquearAdministracao();
        exigirAdministrador(administrador);
        ContextoAuditoria.definir(banco,administrador);
        return inserir(login, nome, senha, perfil);
    }

    public List<Usuario> listar(Identidade administrador, long depoisDe, int limite) {
        exigirAdministrador(administrador);
        if (depoisDe < 0 || limite < 1 || limite > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return banco.query("SELECT id,login,nome,perfil,ativo FROM usuarios WHERE id>? ORDER BY id LIMIT ?",
            (rs, i) -> new Usuario(rs.getLong("id"), rs.getString("login"), rs.getString("nome"),
                Perfil.valueOf(rs.getString("perfil")), rs.getBoolean("ativo")), depoisDe, limite);
    }

    @Transactional
    public void alterar(Identidade administrador, long id, Perfil perfil, boolean ativo) {
        bloquearAdministracao();
        exigirAdministrador(administrador);
        ContextoAuditoria.definir(banco,administrador);
        if (id == administrador.id()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Não é permitido alterar o próprio acesso");
        }
        if (perfil == null || id <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        int linhas = banco.update("UPDATE usuarios SET perfil=?,ativo=?,versao_sessao=versao_sessao+1 WHERE id=?",
            perfil.name(), ativo, id);
        if (linhas == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @Transactional
    public void redefinirSenha(Identidade administrador, long id, String senha) {
        bloquearAdministracao();
        exigirAdministrador(administrador);
        ContextoAuditoria.definir(banco,administrador);
        if (id == administrador.id()) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (id <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        int linhas = banco.update("UPDATE usuarios SET senha_hash=?,versao_sessao=versao_sessao+1 WHERE id=?",
            hashSeguro(senha), id);
        if (linhas == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
