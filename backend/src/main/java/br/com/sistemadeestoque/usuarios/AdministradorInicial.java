package br.com.sistemadeestoque.usuarios;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class AdministradorInicial implements ApplicationRunner {
    private final Environment ambiente;
    private final UsuariosServico usuarios;

    public AdministradorInicial(Environment ambiente, UsuariosServico usuarios) {
        this.ambiente = ambiente;
        this.usuarios = usuarios;
    }

    @Override
    public void run(ApplicationArguments args) {
        String login = ambiente.getProperty("ESTOQUE_ADMIN_LOGIN");
        String senha = ambiente.getProperty("ESTOQUE_ADMIN_SENHA");
        if ((login == null || login.isBlank()) && (senha == null || senha.isEmpty())) return;
        if (login == null || login.isBlank() || senha == null || senha.isEmpty()) {
            throw new IllegalStateException("Provisionamento inicial incompleto");
        }
        usuarios.inicializarAdministrador(login,
            ambiente.getProperty("ESTOQUE_ADMIN_NOME", "Administrador"), senha);
    }
}
