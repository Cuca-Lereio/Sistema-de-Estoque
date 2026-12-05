package br.com.sistemadeestoque.api;

import br.com.sistemadeestoque.seguranca.Identidade;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AutenticacaoController {
    @GetMapping("/api/autenticacao/csrf")
    public Map<String,String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken(), "cabecalho", token.getHeaderName());
    }

    @GetMapping("/api/autenticacao/eu")
    public Map<String,Object> eu(@AuthenticationPrincipal Identidade identidade) {
        return Map.of("id", identidade.id(), "login", identidade.getUsername(), "perfil", identidade.perfil());
    }
}
