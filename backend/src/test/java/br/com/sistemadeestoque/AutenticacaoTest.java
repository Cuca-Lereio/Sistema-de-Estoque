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
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AutenticacaoTest {
    @Value("${local.server.port}") int porta;
    @Autowired JdbcTemplate banco;
    @MockitoSpyBean PasswordEncoder encoder;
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
            return respostaLogin(usuario, senha, token).statusCode();
        }
        HttpResponse<String> respostaLogin(String usuario,String senha,boolean token) throws Exception {
            String form="username="+URLEncoder.encode(usuario,StandardCharsets.UTF_8)+"&password="+URLEncoder.encode(senha,StandardCharsets.UTF_8);
            return enviar("POST","/api/autenticacao/login",form,"application/x-www-form-urlencoded",token);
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
            for(int i=0;i<5;i++) assertThat(nav.login(login,UUID.randomUUID().toString(),true)).isEqualTo(401);
            assertThat(nav.login(login,UUID.randomUUID().toString(),true)).isEqualTo(429);
        }
    }

    @Test void bloqueioDeNovoLoginPreservaSessaoAdministrativaJaAutorizada() throws Exception {
        Conta admin = criar("ADMINISTRADOR");
        try (var sessao = new Navegador(); var visitante = new Navegador()) {
            sessao.entrar(admin);
            visitante.renovar();
            for (int i=0; i<4; i++) assertThat(visitante.login(admin.login(), "invalida", true)).isEqualTo(401);
            assertThat(visitante.login(admin.login(), admin.senha(), true)).isEqualTo(429);
            assertThat(sessao.enviar("GET", "/api/admin/usuarios", null, null, false).statusCode()).isEqualTo(200);
            assertThat(visitante.enviar("GET", "/api/admin/usuarios", null, null, false).statusCode()).isEqualTo(401);
        }
    }

    @Test void recusasEquivalentesParaAdministradorInativoEInexistente() throws Exception {
        Conta admin = criar("ADMINISTRADOR"), inativa = criar("OPERADOR");
        banco.update("UPDATE usuarios SET ativo=false WHERE id=?", inativa.id());
        String ausente = "ausente." + UUID.randomUUID();
        try (var nav = new Navegador()) {
            nav.renovar();
            for (String login : new String[]{admin.login(), inativa.login(), ausente}) {
                String senha = login.equals(inativa.login()) ? inativa.senha() : UUID.randomUUID().toString();
                for (int i=0; i<5; i++) {
                    clearInvocations(encoder);
                    var resposta = nav.respostaLogin(login, senha, true);
                    verify(encoder).matches(any(), anyString());
                    assertThat(resposta.statusCode()).isEqualTo(401);
                    assertThat(resposta.body()).isEmpty();
                    assertThat(resposta.headers().firstValue("Retry-After")).isEmpty();
                    assertThat(resposta.headers().firstValue("Location")).isEmpty();
                    assertThat(resposta.headers().firstValue("Set-Cookie")).isEmpty();
                }
                clearInvocations(encoder);
                var bloqueada = nav.respostaLogin(login.toUpperCase(java.util.Locale.ROOT), senha, true);
                verify(encoder, never()).matches(any(), anyString());
                assertThat(bloqueada.statusCode()).isEqualTo(429);
                assertThat(bloqueada.body()).isEmpty();
                assertThat(Integer.parseInt(bloqueada.headers().firstValue("Retry-After").orElseThrow()))
                    .isBetween(299,300);
                assertThat(bloqueada.headers().firstValue("Location")).isEmpty();
                assertThat(bloqueada.headers().firstValue("Set-Cookie")).isEmpty();
            }
        }
    }

    @Autowired br.com.sistemadeestoque.estoque.EstoqueServico estoque;
    @Autowired br.com.sistemadeestoque.usuarios.UsuariosServico usuarios;

    @Test void estoquePermissoesEIntegridade() throws Exception {
        Conta gestor=criar("GESTOR"), operador=criar("OPERADOR");
        var g=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(gestor.login());
        var o=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(operador.login());
        var cat=estoque.criarCadastro(g,false,"Categoria "+UUID.randomUUID());
        var produto=estoque.criarProduto(g,"T-"+UUID.randomUUID(),"Produto fictício",cat.id(),null,new java.math.BigDecimal("2.50"),2);
        long id=(Long)produto.get("id");
        var entrada=br.com.sistemadeestoque.estoque.EstoqueServico.Tipo.ENTRADA;
        var saida=br.com.sistemadeestoque.estoque.EstoqueServico.Tipo.SAIDA;
        UUID chave=UUID.randomUUID();
        var barreira = new java.util.concurrent.CyclicBarrier(2);
        java.util.concurrent.Callable<Long> repetirEntrada = () -> {
            barreira.await(10, java.util.concurrent.TimeUnit.SECONDS);
            return estoque.movimentar(o,chave,id,entrada,5,"Teste entrada").id();
        };
        long movimentoId;
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var primeira = pool.submit(repetirEntrada);
            var segunda = pool.submit(repetirEntrada);
            movimentoId = primeira.get(15, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(segunda.get(15, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(movimentoId);
        }
        assertThat(banco.queryForObject("SELECT count(*) FROM movimentacoes WHERE operacao_id=?", Long.class, chave))
            .isEqualTo(1L);
        assertThat(estoque.movimentar(o,chave,id,entrada,5,"Teste entrada").id()).isEqualTo(movimentoId);
        assertThatThrownBy(()->estoque.movimentar(o,chave,id,entrada,6,"Teste entrada")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(()->estoque.movimentar(o,UUID.randomUUID(),id,saida,6,"Sem saldo")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(()->estoque.movimentar(o,UUID.randomUUID(),id,entrada,0,"Quantidade inválida")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)){
            var tarefas=java.util.List.<java.util.concurrent.Callable<Boolean>>of(
                ()->{try{estoque.movimentar(o,UUID.randomUUID(),id,saida,4,"Concorrência");return true;}catch(org.springframework.web.server.ResponseStatusException e){return false;}},
                ()->{try{estoque.movimentar(o,UUID.randomUUID(),id,saida,4,"Concorrência");return true;}catch(org.springframework.web.server.ResponseStatusException e){return false;}});
            var resultados=pool.invokeAll(tarefas);
            assertThat(java.util.List.of(resultados.get(0).get(),resultados.get(1).get())).containsExactlyInAnyOrder(true,false);
        }
        assertThat(banco.queryForObject("SELECT saldo FROM produtos WHERE id=?",Integer.class,id)).isEqualTo(1);
        try(var n=new Navegador()){
            n.entrar(operador);
            assertThat(n.enviar("GET","/api/produtos",null,null,false).statusCode()).isEqualTo(200);
            assertThat(n.enviar("GET","/api/produtos",null,null,false).body()).doesNotContain("custoUnitario");
            assertThat(n.enviar("GET","/api/painel",null,null,false).body()).doesNotContain("valorEstoque");
            var hist=n.enviar("GET","/api/movimentacoes",null,null,false);
            assertThat(hist.statusCode()).isEqualTo(200);
            assertThat(hist.body()).contains("autorNome","Conta fictícia de teste").doesNotContain("senha_hash");
            String excesso="{\"operacaoId\":\"%s\",\"produtoId\":%d,\"tipo\":\"SAIDA\",\"quantidade\":10,\"justificativa\":\"Teste\"}".formatted(UUID.randomUUID(),id);
            var rejeicao=n.enviar("POST","/api/movimentacoes",excesso,"application/json",true);
            assertThat(rejeicao.statusCode()).isEqualTo(409);
            assertThat(rejeicao.body()).contains("SALDO_INSUFICIENTE").containsPattern("\"saldoDisponivel\"\\s*:\\s*1");
            assertThat(banco.queryForObject("SELECT saldo FROM produtos WHERE id=?",Integer.class,id)).isEqualTo(1);
            assertThat(n.enviar("GET","/api/admin/usuarios",null,null,false).statusCode()).isEqualTo(403);
            assertThat(n.enviar("POST","/api/fornecedores","{\"nome\":\"Negado\"}","application/json",true).statusCode()).isEqualTo(403);
            assertThat(n.enviar("POST","/api/produtos","{}","application/json",true).statusCode()).isEqualTo(403);
            assertThat(n.enviar("POST","/api/categorias","{\"nome\":\"Não permitido\"}","application/json",true).statusCode()).isEqualTo(403);
            String json="{\"operacaoId\":\"%s\",\"produtoId\":%d,\"tipo\":\"AJUSTE_ENTRADA\",\"quantidade\":1,\"justificativa\":\"Teste\"}".formatted(UUID.randomUUID(),id);
            assertThat(n.enviar("POST","/api/movimentacoes",json,"application/json",true).statusCode()).isEqualTo(403);
        }
    }

    @Test void relatoriosFiltradosEExportacaoSegura() throws Exception {
        Conta gestor=criar("GESTOR"), operador=criar("OPERADOR");
        var g=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(gestor.login());
        var cat=estoque.criarCadastro(g,false,"Relatório "+UUID.randomUUID());
        var prod=estoque.criarProduto(g,"R-"+UUID.randomUUID(),"=FORMULA",cat.id(),null,new java.math.BigDecimal("120.00"),5);
        long id=(Long)prod.get("id");
        estoque.movimentar(g,UUID.randomUUID(),id,br.com.sistemadeestoque.estoque.EstoqueServico.Tipo.ENTRADA,20,"Recebimento");
        estoque.movimentar(g,UUID.randomUUID(),id,br.com.sistemadeestoque.estoque.EstoqueServico.Tipo.SAIDA,16,"  =1+1");
        String hoje=java.time.LocalDate.now(java.time.ZoneId.of("America/Fortaleza")).toString();
        String q="?inicio="+hoje+"&fim="+hoje+"&produtoId="+id;
        try(var a=new Navegador();var o=new Navegador();var anon=new Navegador()){
            assertThat(anon.enviar("GET","/api/relatorios"+q,null,null,false).statusCode()).isEqualTo(401);
            a.entrar(gestor);o.entrar(operador);
            assertThat(o.enviar("GET","/api/relatorios"+q,null,null,false).statusCode()).isEqualTo(403);
            assertThat(o.enviar("GET","/api/relatorios/movimentacoes.csv"+q,null,null,false).statusCode()).isEqualTo(403);
            var r=a.enviar("GET","/api/relatorios"+q,null,null,false);
            assertThat(r.statusCode()).isEqualTo(200);
            assertThat(r.body()).containsPattern("\"entradas\"\\s*:\\s*20").containsPattern("\"saidas\"\\s*:\\s*16").containsPattern("\"registros\"\\s*:\\s*2").contains("480.00","=FORMULA").doesNotContain("senha_hash");
            var filtro=a.enviar("GET","/api/relatorios"+q+"&tipo=SAIDA",null,null,false);
            assertThat(filtro.statusCode()).isEqualTo(200);
            assertThat(filtro.body()).containsPattern("\"entradas\"\\s*:\\s*0").containsPattern("\"registros\"\\s*:\\s*1");
            var csv=a.enviar("GET","/api/relatorios/movimentacoes.csv"+q,null,null,false);
            assertThat(csv.statusCode()).isEqualTo(200);
            assertThat(csv.headers().firstValue("content-type").orElse("")).contains("text/csv");
            assertThat(csv.body()).contains("'=FORMULA","'=1+1","Saída","Entrada").doesNotContain("senha_hash");
            assertThat(o.enviar("GET","/api/relatorios/movimentacoes.xlsx"+q,null,null,false).statusCode()).isEqualTo(403);
            assertThat(anon.enviar("GET","/api/relatorios/movimentacoes.xlsx"+q,null,null,false).statusCode()).isEqualTo(401);
            var requisicao=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+porta+"/api/relatorios/movimentacoes.xlsx"+q+"&tipo=SAIDA")).GET().build();
            var xlsx=a.cliente.send(requisicao,HttpResponse.BodyHandlers.ofByteArray());
            assertThat(xlsx.statusCode()).isEqualTo(200);
            assertThat(xlsx.headers().firstValue("content-type").orElse("")).contains("spreadsheetml.sheet");
            var partes=new java.util.HashMap<String,String>();
            try(var zip=new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(xlsx.body()),StandardCharsets.UTF_8)){
                java.util.zip.ZipEntry parte;
                while((parte=zip.getNextEntry())!=null)partes.put(parte.getName(),new String(zip.readAllBytes(),StandardCharsets.UTF_8));
            }
            assertThat(partes).containsKeys("[Content_Types].xml","xl/workbook.xml","xl/styles.xml","xl/worksheets/sheet1.xml");
            var folha=partes.get("xl/worksheets/sheet1.xml");
            assertThat(folha).contains("autoFilter","inlineStr","=FORMULA","=1+1","1 registro","Saída").doesNotContain("<f>","<f ","Recebimento","senha_hash");
            var parser=javax.xml.parsers.DocumentBuilderFactory.newInstance();
            parser.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
            for(var parte:partes.values())parser.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(parte.getBytes(StandardCharsets.UTF_8)));
            assertThat(a.enviar("GET","/api/relatorios?inicio=2000-01-01&fim="+hoje,null,null,false).statusCode()).isEqualTo(400);
            assertThat(a.enviar("GET","/api/relatorios"+q+"&limite=101",null,null,false).statusCode()).isEqualTo(400);
        }
    }

    @Test void administradorExcluiCategoriaVaziaComAuditoriaImutavel() throws Exception {
        Conta admin=criar("ADMINISTRADOR");
        var identidade=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(admin.login());
        var categoria=estoque.criarCadastro(identidade,false,"Categoria excluível "+UUID.randomUUID());
        String rota="/api/categorias/"+categoria.id();
        try (var nav=new Navegador()) {
            nav.entrar(admin);
            assertThat(nav.enviar("DELETE",rota,null,null,false).statusCode()).isEqualTo(403);
            assertThat(nav.enviar("DELETE",rota,null,null,true).statusCode()).isEqualTo(204);
            assertThat(nav.enviar("DELETE",rota,null,null,true).statusCode()).isEqualTo(404);
            var auditoria=nav.enviar("GET","/api/admin/auditoria?entidade=CATEGORIA&acao=EXCLUIR&autor="+admin.login(),null,null,false);
            assertThat(auditoria.statusCode()).isEqualTo(200);
            assertThat(auditoria.body()).contains(categoria.nome(),"EXCLUIR");
        }
        assertThat(banco.queryForObject("SELECT count(*) FROM categorias WHERE id=?",Long.class,categoria.id())).isZero();
        String prova="""
            SELECT count(*) FROM auditoria
            WHERE entidade='CATEGORIA' AND entidade_id=? AND acao='EXCLUIR'
              AND autor_id=? AND antes->>'nome'=? AND antes->>'ativo'='true' AND depois IS NULL
            """;
        assertThat(banco.queryForObject(prova,Long.class,categoria.id(),admin.id(),categoria.nome())).isOne();
        assertThatThrownBy(()->banco.update("DELETE FROM auditoria WHERE entidade='CATEGORIA' AND entidade_id=?",categoria.id()))
            .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThat(banco.queryForObject(prova,Long.class,categoria.id(),admin.id(),categoria.nome())).isOne();
    }

    @Test void exclusaoProtegeVinculosAtuaisEHistoricos() throws Exception {
        Conta admin=criar("ADMINISTRADOR");
        var identidade=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(admin.login());
        var antiga=estoque.criarCadastro(identidade,false,"Categoria histórica "+UUID.randomUUID());
        var nova=estoque.criarCadastro(identidade,false,"Categoria atual "+UUID.randomUUID());
        var apenasInativos=estoque.criarCadastro(identidade,false,"Categoria com produto inativo "+UUID.randomUUID());
        String sku="CAT-"+UUID.randomUUID();
        var preco=new java.math.BigDecimal("3.00");
        String skuInativo="CAT-"+UUID.randomUUID();
        long inativo=(Long)estoque.criarProduto(identidade,skuInativo,"Produto inativo",apenasInativos.id(),null,preco,1).get("id");
        estoque.alterarProduto(identidade,inativo,skuInativo,"Produto inativo",apenasInativos.id(),null,preco,1,false);
        long produto=(Long)estoque.criarProduto(identidade,sku,"Produto fictício",antiga.id(),null,preco,1).get("id");
        estoque.movimentar(identidade,UUID.randomUUID(),produto,br.com.sistemadeestoque.estoque.EstoqueServico.Tipo.ENTRADA,4,"Teste");
        String rota="/api/categorias/"+antiga.id();
        try (var nav=new Navegador()) {
            nav.entrar(admin);
            var vinculoAtual=nav.enviar("DELETE",rota,null,null,true);
            assertThat(vinculoAtual.statusCode()).isEqualTo(409);
            assertThat(vinculoAtual.body()).contains("CATEGORIA_VINCULADA");
            estoque.alterarProduto(identidade,produto,sku,"Produto fictício",nova.id(),null,preco,1,true);
            assertThat(banco.queryForObject("SELECT count(*) FROM produtos WHERE categoria_id=?",Long.class,antiga.id())).isZero();
            var vinculoHistorico=nav.enviar("DELETE",rota,null,null,true);
            assertThat(vinculoHistorico.statusCode()).isEqualTo(409);
            assertThat(vinculoHistorico.body()).contains("CATEGORIA_VINCULADA");
            var vinculoInativo=nav.enviar("DELETE","/api/categorias/"+apenasInativos.id(),null,null,true);
            assertThat(vinculoInativo.statusCode()).isEqualTo(409);
            assertThat(vinculoInativo.body()).contains("CATEGORIA_VINCULADA");
        }
        estoque.alterarCadastro(identidade,false,antiga.id(),antiga.nome(),false);
        assertThat(banco.queryForObject("SELECT ativo FROM categorias WHERE id=?",Boolean.class,antiga.id())).isFalse();
        assertThat(banco.queryForObject("SELECT count(*) FROM movimentacoes WHERE produto_id=?",Long.class,produto)).isOne();
        assertThat(banco.queryForObject("SELECT count(*) FROM auditoria WHERE entidade='CATEGORIA' AND entidade_id=? AND acao='EXCLUIR'",Long.class,antiga.id())).isZero();
    }

    @Test void duasExclusoesConcorrentesGeramUmaUnicaAuditoria() throws Exception {
        Conta admin=criar("ADMINISTRADOR");
        var identidade=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(admin.login());
        var categoria=estoque.criarCadastro(identidade,false,"Categoria concorrente "+UUID.randomUUID());
        String rota="/api/categorias/"+categoria.id();
        var inicio = new CyclicBarrier(2);
        try (var a=new Navegador(); var b=new Navegador(); var pool=Executors.newFixedThreadPool(2)) {
            a.entrar(admin);
            b.entrar(admin);
            var primeira=pool.submit(() -> {
                inicio.await(10,TimeUnit.SECONDS);
                return a.enviar("DELETE",rota,null,null,true).statusCode();
            });
            var segunda=pool.submit(() -> {
                inicio.await(10,TimeUnit.SECONDS);
                return b.enviar("DELETE",rota,null,null,true).statusCode();
            });
            assertThat(java.util.List.of(primeira.get(15,TimeUnit.SECONDS),segunda.get(15,TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(204,404);
        }
        assertThat(banco.queryForObject("SELECT count(*) FROM categorias WHERE id=?",Long.class,categoria.id())).isZero();
        assertThat(banco.queryForObject("SELECT count(*) FROM auditoria WHERE entidade='CATEGORIA' AND entidade_id=? AND acao='EXCLUIR'",
            Long.class,categoria.id())).isOne();
    }

    @Test void exclusaoConcorrenteComNovoProdutoPreservaIntegridade() throws Exception {
        Conta admin=criar("ADMINISTRADOR"), gestor=criar("GESTOR");
        var identidade=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(admin.login());
        var categoria=estoque.criarCadastro(identidade,false,"Categoria para vínculo concorrente "+UUID.randomUUID());
        String sku="CAT-"+UUID.randomUUID();
        String produto="""
            {"sku":"%s","nome":"Produto concorrente","categoriaId":%d,"custoUnitario":3.00,"estoqueMinimo":1}
            """.formatted(sku,categoria.id());
        var inicio=new CyclicBarrier(2);
        try (var a=new Navegador(); var g=new Navegador(); var pool=Executors.newFixedThreadPool(2)) {
            a.entrar(admin);
            g.entrar(gestor);
            var exclusao=pool.submit(() -> {
                inicio.await(10,TimeUnit.SECONDS);
                return a.enviar("DELETE","/api/categorias/"+categoria.id(),null,null,true).statusCode();
            });
            var criacao=pool.submit(() -> {
                inicio.await(10,TimeUnit.SECONDS);
                return g.enviar("POST","/api/produtos",produto,"application/json",true).statusCode();
            });
            int exclusaoStatus=exclusao.get(15,TimeUnit.SECONDS);
            int criacaoStatus=criacao.get(15,TimeUnit.SECONDS);
            assertThat(java.util.List.of(exclusaoStatus,criacaoStatus))
                .isIn(java.util.List.of(204,400),java.util.List.of(409,201));
            long registrosPreservados=criacaoStatus==201?1:0;
            assertThat(banco.queryForObject("SELECT count(*) FROM categorias WHERE id=?",Long.class,categoria.id()))
                .isEqualTo(registrosPreservados);
            assertThat(banco.queryForObject("SELECT count(*) FROM produtos WHERE sku=? AND categoria_id=?",Long.class,sku,categoria.id()))
                .isEqualTo(registrosPreservados);
            assertThat(banco.queryForObject("SELECT count(*) FROM auditoria WHERE entidade='CATEGORIA' AND entidade_id=? AND acao='EXCLUIR'",
                Long.class,categoria.id())).isEqualTo(1-registrosPreservados);
        }
    }

    @Test void exclusaoDeCategoriaRequerAdministrador() throws Exception {
        Conta admin=criar("ADMINISTRADOR"), gestor=criar("GESTOR"), operador=criar("OPERADOR");
        var identidade=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(admin.login());
        var categoria=estoque.criarCadastro(identidade,false,"Categoria preservada "+UUID.randomUUID());
        String rota="/api/categorias/"+categoria.id();
        try (var anon=new Navegador();var g=new Navegador();var o=new Navegador()) {
            anon.renovar();
            assertThat(anon.enviar("DELETE",rota,null,null,true).statusCode()).isEqualTo(401);
            g.entrar(gestor);
            assertThat(g.enviar("DELETE",rota,null,null,true).statusCode()).isEqualTo(403);
            o.entrar(operador);
            assertThat(o.enviar("DELETE",rota,null,null,true).statusCode()).isEqualTo(403);
        }
        var gestorIdentidade=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(gestor.login());
        assertThatThrownBy(()->estoque.excluirCategoria(gestorIdentidade,categoria.id()))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(banco.queryForObject("SELECT count(*) FROM categorias WHERE id=?",Long.class,categoria.id())).isOne();
        assertThat(banco.queryForObject("SELECT count(*) FROM auditoria WHERE entidade='CATEGORIA' AND entidade_id=? AND acao='EXCLUIR'",Long.class,categoria.id())).isZero();
    }

    @Test void auditoriaAdministrativaTransacional() throws Exception {
        Conta admin=criar("ADMINISTRADOR"),gestor=criar("GESTOR"),operador=criar("OPERADOR");
        var a=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(admin.login());
        var g=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(gestor.login());
        String login="audit."+UUID.randomUUID().toString().substring(0,12), senha=UUID.randomUUID().toString();
        var alvo=usuarios.criar(a,login,"Alvo auditoria",senha,br.com.sistemadeestoque.usuarios.Perfil.OPERADOR);
        usuarios.alterar(a,alvo.id(),br.com.sistemadeestoque.usuarios.Perfil.GESTOR,true);
        String nova=UUID.randomUUID().toString();usuarios.redefinirSenha(a,alvo.id(),nova);
        var cat=estoque.criarCadastro(g,false,"Auditoria "+UUID.randomUUID());
        estoque.alterarCadastro(g,false,cat.id(),"Categoria alterada "+UUID.randomUUID(),true);
        long prod=(Long)estoque.criarProduto(g,"A-"+UUID.randomUUID(),"Produto auditado",cat.id(),null,new java.math.BigDecimal("2.50"),2).get("id");
        var tipo=br.com.sistemadeestoque.estoque.EstoqueServico.Tipo.AJUSTE_ENTRADA;UUID chave=UUID.randomUUID();
        var mov=estoque.movimentar(g,chave,prod,tipo,2,"Ajuste teste");
        estoque.movimentar(g,chave,prod,tipo,2,"Ajuste teste");
        assertThat(banco.queryForObject("SELECT count(*) FROM auditoria WHERE entidade='MOVIMENTACAO' AND entidade_id=?",Long.class,mov.id())).isEqualTo(1L);
        assertThat(banco.queryForObject("SELECT count(*) FROM auditoria WHERE entidade='PRODUTO' AND entidade_id=?",Long.class,prod)).isEqualTo(1L);
        assertThatThrownBy(()->estoque.movimentar(g,UUID.randomUUID(),prod,br.com.sistemadeestoque.estoque.EstoqueServico.Tipo.AJUSTE_SAIDA,3,"Falha")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(banco.queryForObject("SELECT count(*) FROM auditoria WHERE entidade='MOVIMENTACAO' AND autor_id=?",Long.class,gestor.id())).isEqualTo(1L);
        try(var nav=new Navegador();var ng=new Navegador();var no=new Navegador();var anon=new Navegador()){
            assertThat(anon.enviar("GET","/api/admin/auditoria",null,null,false).statusCode()).isEqualTo(401);
            nav.entrar(admin);ng.entrar(gestor);no.entrar(operador);
            assertThat(ng.enviar("GET","/api/admin/auditoria",null,null,false).statusCode()).isEqualTo(403);
            assertThat(no.enviar("GET","/api/admin/auditoria",null,null,false).statusCode()).isEqualTo(403);
            var eventos=nav.enviar("GET","/api/admin/auditoria?autor="+admin.login()+"&entidade=USUARIO",null,null,false);
            assertThat(eventos.statusCode()).isEqualTo(200);
            assertThat(eventos.body()).contains("CRIAR","ALTERAR","REDEFINIR_SENHA",login,admin.login(),"OPERADOR","GESTOR").doesNotContain(senha,nova,"senha_hash","versao_sessao");
            var pagina=nav.enviar("GET","/api/admin/auditoria?autor="+admin.login()+"&limite=1",null,null,false);
            assertThat(pagina.statusCode()).isEqualTo(200);
            assertThat(pagina.body()).containsPattern("\"proximo\"\\s*:\\s*[1-9]");
            assertThat(nav.enviar("GET","/api/admin/auditoria?limite=101",null,null,false).statusCode()).isEqualTo(400);
            assertThat(nav.enviar("DELETE","/api/admin/auditoria/1",null,null,true).statusCode()).isIn(403,404,405);
        }
        assertThatThrownBy(()->banco.update("DELETE FROM auditoria WHERE autor_id=?",admin.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
    }

    @Test void limitesDeEntradaEProtecaoDeCampos() throws Exception {
        Conta gestor=criar("GESTOR"), operador=criar("OPERADOR");
        var g=(br.com.sistemadeestoque.seguranca.Identidade)usuarios.loadUserByUsername(gestor.login());
        var cat=estoque.criarCadastro(g,false,"Segurança "+UUID.randomUUID());
        String sku="SEC-"+UUID.randomUUID(), nome="<script>alert('teste')</script>";
        long id=(Long)estoque.criarProduto(g,sku,nome,cat.id(),null,new java.math.BigDecimal("2.50"),2).get("id");
        try(var n=new Navegador();var o=new Navegador();var anon=new Navegador()){
            for(String rota:java.util.List.of("/api/produtos","/api/painel","/api/movimentacoes","/api/admin/auditoria","/api/admin/usuarios"))
                assertThat(anon.enviar("GET",rota,null,null,false).statusCode()).isEqualTo(401);
            n.entrar(gestor);o.entrar(operador);
            assertThat(n.enviar("POST","/api/categorias","{\"nome\":\""+"x".repeat(70000)+"\"}","application/json",true).statusCode()).isEqualTo(413);
            var chunk=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+porta+"/api/categorias"))
                .header("Content-Type","application/json").header("X-CSRF-TOKEN",n.csrf)
                .POST(HttpRequest.BodyPublishers.ofInputStream(()->new java.io.ByteArrayInputStream(("{"+" ".repeat(70000)+"}").getBytes(StandardCharsets.UTF_8)))).build();
            assertThat(n.cliente.send(chunk,HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(413);
            assertThat(n.enviar("POST","/api/categorias","nome=teste","application/x-www-form-urlencoded",true).statusCode()).isEqualTo(415);
            String adulterado="{\"sku\":\""+sku+"\",\"nome\":\"Alterado\",\"categoriaId\":"+cat.id()+",\"custoUnitario\":2.50,\"estoqueMinimo\":2,\"ativo\":true,\"saldo\":999}";
            assertThat(n.enviar("PUT","/api/produtos/"+id,adulterado,"application/json",true).statusCode()).isEqualTo(400);
            assertThat(banco.queryForObject("SELECT saldo FROM produtos WHERE id=?",Integer.class,id)).isZero();
            var pesquisa=o.enviar("GET","/api/produtos?busca="+URLEncoder.encode("' OR 1=1 --",StandardCharsets.UTF_8),null,null,false);
            assertThat(pesquisa.statusCode()).isEqualTo(200);
            assertThat(pesquisa.body()).isEqualTo("[]");
            var produto=o.enviar("GET","/api/produtos?busca="+sku,null,null,false);
            assertThat(produto.statusCode()).isEqualTo(200);
            assertThat(produto.body()).contains("script","alert").doesNotContain("custoUnitario","senha_hash");
            assertThat(produto.headers().firstValue("cache-control").orElse("")).contains("no-store");
            assertThat(produto.headers().firstValue("content-security-policy").orElse("")).contains("script-src 'self'","frame-ancestors 'none'");
            assertThat(o.enviar("GET","/api/admin/auditoria",null,null,false).statusCode()).isEqualTo(403);
            assertThat(n.enviar("GET","/api/produtos?limite=101",null,null,false).statusCode()).isEqualTo(400);
            anon.renovar();
            assertThat(anon.login(gestor.login(),"a".repeat(73),true)).isEqualTo(401);
            assertThat(anon.enviar("POST","/api/autenticacao/login?username=teste","password=teste","application/x-www-form-urlencoded",true).statusCode()).isEqualTo(400);
        }
    }
}
