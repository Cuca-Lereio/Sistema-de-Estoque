package br.com.sistemadeestoque.seguranca;

import br.com.sistemadeestoque.usuarios.UsuariosServico;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.web.filter.OncePerRequestFilter;

public class LimiteLogin extends OncePerRequestFilter {
    private static final int MAX_CHAVES = 10000;
    private final Map<String, Janela> ips = new HashMap<>();
    private final Map<String, Janela> contas = new HashMap<>();
    private record Janela(long expira, int usos) {}

    private boolean permite(Map<String, Janela> mapa, String chave, long agora, int maximo, long duracao) {
        Janela janela = mapa.get(chave);
        if (janela == null || janela.expira() <= agora) {
            if (mapa.size() >= MAX_CHAVES) mapa.values().removeIf(j -> j.expira() <= agora);
            if (mapa.size() >= MAX_CHAVES && !mapa.containsKey(chave)) return false;
            mapa.put(chave, new Janela(agora + duracao, 1));
            return true;
        }
        if (janela.usos() >= maximo) return false;
        mapa.put(chave, new Janela(janela.expira(), janela.usos() + 1));
        return true;
    }

    private synchronized boolean autoriza(String ip, String login) {
        long agora = System.currentTimeMillis();
        return permite(ips, ip, agora, 60, 60000) && permite(contas, login, agora, 10, 300000);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain cadeia)
            throws ServletException, IOException {
        if ("POST".equals(req.getMethod()) && "/api/autenticacao/login".equals(req.getServletPath())) {
            String login = UsuariosServico.normalizarLogin(req.getParameter("username"));
            if (!login.matches("[a-z0-9][a-z0-9._-]{2,79}")) login = "<invalido>";
            // Não confia em X-Forwarded-For enviado pelo cliente.
            if (!autoriza(req.getRemoteAddr(), login)) {
                res.setStatus(429);
                res.setHeader("Retry-After", "300");
                return;
            }
            String senha=req.getParameter("password");
            if(senha==null||senha.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72){
                res.setStatus(401);
                return;
            }
        }
        cadeia.doFilter(req, res);
    }
}
