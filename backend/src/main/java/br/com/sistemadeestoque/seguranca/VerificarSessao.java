package br.com.sistemadeestoque.seguranca;

import br.com.sistemadeestoque.usuarios.UsuariosServico;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

public class VerificarSessao extends OncePerRequestFilter {
    private final UsuariosServico usuarios;

    public VerificarSessao(UsuariosServico usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain cadeia)
            throws ServletException, IOException {
        var autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao != null && autenticacao.getPrincipal() instanceof Identidade identidade
                && !usuarios.sessaoValida(identidade)) {
            new SecurityContextLogoutHandler().logout(req, res, autenticacao);
            res.setStatus(401);
            return;
        }
        cadeia.doFilter(req, res);
    }
}
