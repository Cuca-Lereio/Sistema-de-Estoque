package br.com.sistemadeestoque.seguranca;

import br.com.sistemadeestoque.usuarios.UsuariosServico;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

@Configuration
public class ConfiguracaoSeguranca {
    @Bean
    PasswordEncoder encoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain filtros(HttpSecurity http, UsuariosServico usuarios, PasswordEncoder encoder) throws Exception {
        var provider = new DaoAuthenticationProvider(usuarios);
        provider.setPasswordEncoder(encoder);
        return http
            .authenticationProvider(provider)
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/api/saude", "/api/autenticacao/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/autenticacao/login").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/autenticacao/eu").authenticated()
                .requestMatchers("/api/admin/**").hasRole("ADMINISTRADOR")
                .requestMatchers(HttpMethod.GET, "/api/relatorios", "/api/relatorios/movimentacoes.csv", "/api/relatorios/movimentacoes.xlsx").hasAnyRole("ADMINISTRADOR","GESTOR")
                .requestMatchers(HttpMethod.GET, "/api/produtos", "/api/categorias", "/api/fornecedores", "/api/movimentacoes", "/api/painel").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/movimentacoes").hasAnyRole("ADMINISTRADOR","GESTOR","OPERADOR")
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
                    res.setStatus(204);
                })
                .failureHandler((req,res,ex) -> res.setStatus(ex instanceof org.springframework.security.authentication.AuthenticationServiceException ? 503 : 401)))
            .logout(logout -> logout.logoutUrl("/api/autenticacao/sair")
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler((req,res,auth) -> res.setStatus(204)))
            .sessionManagement(s -> s.sessionFixation(f -> f.changeSessionId()))
            .headers(h -> h.contentSecurityPolicy(c -> c.policyDirectives("default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")))
            .addFilterBefore(new LimitesApi(), org.springframework.security.web.csrf.CsrfFilter.class)
            .addFilterBefore(new LimiteLogin(), UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(new VerificarSessao(usuarios), AnonymousAuthenticationFilter.class)
            .build();
    }
}
