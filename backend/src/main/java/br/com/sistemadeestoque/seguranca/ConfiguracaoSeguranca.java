package br.com.sistemadeestoque.seguranca;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class ConfiguracaoSeguranca {
    @Bean
    UserDetailsService usuarios() {
        // Nenhuma conta padrão. O serviço de autenticação persistente será introduzido depois.
        return new InMemoryUserDetailsManager();
    }

    @Bean
    SecurityFilterChain filtros(HttpSecurity http) throws Exception {
        // CSRF permanece habilitado. Nenhuma rota de negócio é liberada nesta fase.
        return http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/saude").permitAll()
                .anyRequest().denyAll())
            .build();
    }
}
