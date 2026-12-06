package br.com.sistemadeestoque.seguranca;

import br.com.sistemadeestoque.usuarios.UsuariosServico;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

@Configuration
@EnableScheduling
public class ConfiguracaoSeguranca {
    @Bean
    PasswordEncoder encoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    PoliticaLogin politicaLogin(EventosLogin eventos) {
        return new PoliticaLogin(eventos);
    }

    @Bean
    DaoAuthenticationProvider provedorLogin(UsuariosServico usuarios, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(login -> {
            var conta = usuarios.loadUserByUsername(login);
            // O provedor também verifica um hash fictício no caminho de usuário ausente.
            if (!conta.isEnabled()) throw new UsernameNotFoundException("Credenciais inválidas");
            return conta;
        });
        provider.setPasswordEncoder(encoder);
        return provider;
    }

    @Bean
    SecurityFilterChain filtros(HttpSecurity http, UsuariosServico usuarios, PoliticaLogin politica) throws Exception {
        return http
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/api/saude", "/api/autenticacao/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/autenticacao/login").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/autenticacao/eu").authenticated()
                .requestMatchers("/api/admin/**").hasRole("ADMINISTRADOR")
                .requestMatchers(HttpMethod.GET, "/api/relatorios", "/api/relatorios/movimentacoes.csv", "/api/relatorios/movimentacoes.xlsx").hasAnyRole("ADMINISTRADOR","GESTOR")
                .requestMatchers(HttpMethod.GET, "/api/produtos", "/api/categorias", "/api/fornecedores", "/api/movimentacoes", "/api/painel").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/movimentacoes").hasAnyRole("ADMINISTRADOR","GESTOR","OPERADOR")
                .requestMatchers(HttpMethod.DELETE,"/api/categorias/*").hasRole("ADMINISTRADOR")
                .requestMatchers("/api/produtos/**", "/api/categorias/**", "/api/fornecedores/**").hasAnyRole("ADMINISTRADOR","GESTOR")
                .anyRequest().denyAll())
            .requestCache(cache -> cache.disable())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req,res,ex) -> res.setStatus(401))
                .accessDeniedHandler((req,res,ex) -> res.setStatus(403)))
            .formLogin(login -> login.loginPage("/api/autenticacao/login")
                .loginProcessingUrl("/api/autenticacao/login")
                .successHandler((req,res,auth) -> {
                    req.getSession().setAttribute("estoque.loginEm",System.currentTimeMillis());
                    LimiteLogin.resultado(req, PoliticaLogin.Resultado.SUCESSO);
                    res.setStatus(204);
                })
                .failureHandler((req,res,ex) -> {
                    boolean indisponivel = ex instanceof AuthenticationServiceException;
                    LimiteLogin.resultado(req, indisponivel ? PoliticaLogin.Resultado.INDETERMINADO
                        : PoliticaLogin.Resultado.CREDENCIAL_RECUSADA);
                    res.setStatus(indisponivel ? 503 : 401);
                }))
            .logout(logout -> logout.logoutUrl("/api/autenticacao/sair")
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler((req,res,auth) -> res.setStatus(204)))
            .sessionManagement(s -> s.sessionFixation(f -> f.changeSessionId()))
            .headers(h -> h.contentSecurityPolicy(c -> c.policyDirectives("default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")))
            .addFilterBefore(new LimitesApi(), org.springframework.security.web.csrf.CsrfFilter.class)
            .addFilterBefore(new LimiteLogin(politica), UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(new VerificarSessao(usuarios), AnonymousAuthenticationFilter.class)
            .build();
    }
}
