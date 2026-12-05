package br.com.sistemadeestoque.seguranca;

import br.com.sistemadeestoque.usuarios.UsuariosServico;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.springframework.web.filter.OncePerRequestFilter;

public class LimiteLogin extends OncePerRequestFilter {
    private static final String RESULTADO = LimiteLogin.class.getName() + ".resultado";
    private static final Pattern LOGIN = Pattern.compile("[a-z0-9][a-z0-9._-]{2,79}");
    private final PoliticaLogin politica;

    LimiteLogin(PoliticaLogin politica) {
        this.politica = politica;
    }

    static void resultado(HttpServletRequest req, PoliticaLogin.Resultado resultado) {
        req.setAttribute(RESULTADO, resultado);
    }

    static String chaveDaConta(String usuario) {
        // O filtro de formulário do Spring aplica trim antes de chamar o serviço de usuários.
        String login = UsuariosServico.normalizarLogin(usuario == null ? "" : usuario.trim());
        return LOGIN.matcher(login).matches() ? login : "<invalido>";
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain cadeia)
            throws ServletException, IOException {
        if (!"POST".equals(req.getMethod()) || !"/api/autenticacao/login".equals(req.getServletPath())) {
            cadeia.doFilter(req, res);
            return;
        }
        String login = chaveDaConta(req.getParameter("username"));
        var decisao = politica.admitir(req.getRemoteAddr(), login);
        if (decisao.tentativa() == null) {
            res.setStatus(decisao.status());
            res.setHeader("Retry-After", Long.toString(decisao.segundos()));
            return;
        }
        try {
            String senha = req.getParameter("password");
            if (senha == null || senha.getBytes(StandardCharsets.UTF_8).length > 72) {
                resultado(req, PoliticaLogin.Resultado.CREDENCIAL_RECUSADA);
                res.setStatus(401);
                return;
            }
            cadeia.doFilter(req, res);
        } finally {
            var resultado = req.getAttribute(RESULTADO);
            politica.concluir(decisao.tentativa(), resultado instanceof PoliticaLogin.Resultado r
                ? r : PoliticaLogin.Resultado.INDETERMINADO);
        }
    }
}
