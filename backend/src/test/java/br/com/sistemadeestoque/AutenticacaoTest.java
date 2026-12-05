package br.com.sistemadeestoque;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class AutenticacaoTest {
    @Value("${local.server.port}") int porta;
    @Autowired JdbcTemplate banco;
    @Autowired PasswordEncoder encoder;
    record Conta(long id, String login, String senha) {}

    Conta criar(String perfil) {
        String login = "teste." + UUID.randomUUID().toString().substring(0,12);
        String senha = UUID.randomUUID().toString();
        Long id = banco.queryForObject("INSERT INTO usuarios(login,nome,senha_hash,perfil) VALUES (?,?,?,?) RETURNING id",
            Long.class, login, "Conta fictícia de teste", encoder.encode(senha), perfil);
        return new Conta(id, login, senha);
    }

    final class Navegador implements AutoCloseable {
        final HttpClient cliente = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        String csrf;
        HttpResponse<String> enviar(String metodo,String rota,String corpo,String tipo,boolean token) throws Exception {
            var b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+porta+rota));
            if (tipo != null) b.header("Content-Type", tipo);
            if (token) b.header("X-CSRF-TOKEN", csrf);
            return cliente.send(b.method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo)).build(),
                HttpResponse.BodyHandlers.ofString());
        }
        void renovar() throws Exception {
            var r=enviar("GET","/api/autenticacao/csrf",null,null,false);
            assertThat(r.statusCode()).isEqualTo(200);
            var m=Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"").matcher(r.body());
            assertThat(m.find()).isTrue();
            csrf=m.group(1);
        }
        int login(String usuario,String senha,boolean token) throws Exception {
            String form="username="+URLEncoder.encode(usuario,StandardCharsets.UTF_8)+"&password="+URLEncoder.encode(senha,StandardCharsets.UTF_8);
            return enviar("POST","/api/autenticacao/login",form,"application/x-www-form-urlencoded",token).statusCode();
        }
        void entrar(Conta c) throws Exception {
            renovar();
            assertThat(login(c.login(),c.senha(),true)).isEqualTo(204);
            renovar();
        }
        @Override public void close(){cliente.close();}
    }

    @Test void loginCsrfLogout() throws Exception {
        Conta conta=criar("OPERADOR");
        try(var nav=new Navegador()){
            assertThat(nav.enviar("GET","/api/autenticacao/eu",null,null,false).statusCode()).isEqualTo(401);
            nav.renovar();
            assertThat(nav.login(conta.login(),conta.senha(),false)).isEqualTo(403);
            nav.entrar(conta);
            assertThat(nav.enviar("GET","/api/autenticacao/eu",null,null,false).body()).contains(conta.login()).doesNotContain(conta.senha(),"senha_hash");
            assertThat(nav.enviar("GET","/api/admin/usuarios",null,null,false).statusCode()).isEqualTo(403);
            assertThat(nav.enviar("POST","/api/autenticacao/sair",null,null,true).statusCode()).isEqualTo(204);
            assertThat(nav.enviar("GET","/api/autenticacao/eu",null,null,false).statusCode()).isEqualTo(401);
        }
    }

    @Test void administracaoRevogaSessaoEImpedeAlteracaoPropria() throws Exception {
        Conta admin=criar("ADMINISTRADOR"), operador=criar("OPERADOR");
        try(var a=new Navegador();var o=new Navegador()){
            a.entrar(admin);o.entrar(operador);
            String json="{\"perfil\":\"GESTOR\",\"ativo\":true}";
            String tipo="application/json";
            assertThat(o.enviar("PATCH","/api/admin/usuarios/"+operador.id(),json,tipo,true).statusCode()).isEqualTo(403);
            assertThat(a.enviar("PATCH","/api/admin/usuarios/"+admin.id(),json,tipo,true).statusCode()).isEqualTo(403);
            assertThat(a.enviar("PATCH","/api/admin/usuarios/"+operador.id(),json,tipo,false).statusCode()).isEqualTo(403);
            assertThat(a.enviar("PATCH","/api/admin/usuarios/"+operador.id(),json,tipo,true).statusCode()).isEqualTo(204);
            assertThat(o.enviar("GET","/api/autenticacao/eu",null,null,false).statusCode()).isEqualTo(401);
            o.entrar(operador);
            assertThat(o.enviar("GET","/api/autenticacao/eu",null,null,false).body()).contains("GESTOR");
            var lista=a.enviar("GET","/api/admin/usuarios",null,null,false);
            assertThat(lista.statusCode()).isEqualTo(200);
            assertThat(lista.body()).doesNotContain("senha","hash","versao");
        }
    }

    @Test void criacaoRedefinicaoEDesativacao() throws Exception {
        Conta admin=criar("ADMINISTRADOR"), alvo=criar("OPERADOR");
        String novoLogin="teste."+UUID.randomUUID().toString().substring(0,12);
        String novaSenha=UUID.randomUUID().toString();
        try(var a=new Navegador();var o=new Navegador()){
            a.entrar(admin);o.entrar(alvo);
            String tipo="application/json";
            String criacao="{\"login\":\"%s\",\"nome\":\"Teste\",\"senha\":\"%s\",\"perfil\":\"OPERADOR\"}".formatted(novoLogin,novaSenha);
            assertThat(a.enviar("POST","/api/admin/usuarios",criacao,tipo,true).statusCode()).isEqualTo(201);
            assertThat(a.enviar("POST","/api/admin/usuarios",criacao,tipo,true).statusCode()).isEqualTo(409);
            String senha="{\"senha\":\""+novaSenha+"\"}";
            assertThat(a.enviar("PUT","/api/admin/usuarios/"+alvo.id()+"/senha",senha,tipo,true).statusCode()).isEqualTo(204);
            assertThat(o.enviar("GET","/api/autenticacao/eu",null,null,false).statusCode()).isEqualTo(401);
            o.renovar();
            assertThat(o.login(alvo.login(),alvo.senha(),true)).isEqualTo(401);
            o.entrar(new Conta(alvo.id(),alvo.login(),novaSenha));
            assertThat(a.enviar("PATCH","/api/admin/usuarios/"+alvo.id(),"{\"perfil\":\"OPERADOR\",\"ativo\":false}",tipo,true).statusCode()).isEqualTo(204);
            assertThat(o.enviar("GET","/api/autenticacao/eu",null,null,false).statusCode()).isEqualTo(401);
            o.renovar();
            assertThat(o.login(alvo.login(),novaSenha,true)).isEqualTo(401);
        }
    }

    @Test void limitaTentativasPorConta() throws Exception {
        String login="teste."+UUID.randomUUID().toString().substring(0,12);
        try(var nav=new Navegador()){
            nav.renovar();
            for(int i=0;i<10;i++) assertThat(nav.login(login,UUID.randomUUID().toString(),true)).isEqualTo(401);
            assertThat(nav.login(login,UUID.randomUUID().toString(),true)).isEqualTo(429);
        }
    }
}
