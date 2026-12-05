package br.com.sistemadeestoque;

import org.flywaydb.core.Flyway;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class Aplicacao {
    public static void main(String[] args) {
        if (args.length == 1 && "migrar".equals(args[0])) {
            Flyway.configure()
                .dataSource(System.getenv("ESTOQUE_DB_URL"), System.getenv("ESTOQUE_DB_USUARIO"),
                    System.getenv("ESTOQUE_DB_SENHA"))
                .defaultSchema("public")
                .load().migrate();
            return;
        }
        SpringApplication.run(Aplicacao.class, args);
    }
}
