package br.com.sistemadeestoque;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FundacaoTest {
    @Value("${local.server.port}")
    int porta;
    @Autowired
    JdbcTemplate banco;

    private HttpResponse<String> consultar(String rota) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + rota)).GET().build();
        try (var cliente = HttpClient.newHttpClient()) {
            return cliente.send(req, HttpResponse.BodyHandlers.ofString());
        }
    }

    @Test
    void aplicacaoSemPrivilegiosDeMigracaoOuEscritaDiretaNaAuditoria() {
        assertThat(banco.queryForObject("SELECT current_user", String.class)).isEqualTo("estoque_app");
        assertThat(banco.queryForObject("""
            SELECT has_schema_privilege('public','CREATE')
                OR has_database_privilege(current_database(),'CREATE,TEMPORARY')
                OR pg_has_role('estoque_migracao','MEMBER')
                OR has_table_privilege('auditoria','INSERT,UPDATE,DELETE,TRUNCATE,TRIGGER')
                OR has_table_privilege('flyway_schema_history','INSERT,UPDATE,DELETE,TRUNCATE')
                OR has_function_privilege('auditar_alteracao()','EXECUTE')
            """, Boolean.class)).isFalse();
    }

    @Test
    void saudePublicaMinima() throws Exception {
        var resposta = consultar("/api/saude");
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).isEqualTo("{\"estado\":\"ativo\"}");
    }

    @Test
    void rotasNaoLiberadasBloqueadas() throws Exception {
        for (var rota : new String[]{"/api/admin/usuarios", "/api/produtos", "/.env", "/actuator/env"}) {
            assertThat(consultar(rota).statusCode()).isIn(401, 403);
        }
    }

    @Test
    @Transactional
    void bancoRejeitaSaldoNegativo() {
        Long categoria = banco.queryForObject("INSERT INTO categorias(nome) VALUES (?) RETURNING id", Long.class, "Teste saldo");
        assertThatThrownBy(() -> banco.update(
            "INSERT INTO produtos(sku,nome,categoria_id,custo_unitario,saldo) VALUES (?,?,?,?,?)",
            "TESTE-SALDO", "Produto fictício", categoria, 10, -1))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void bancoRejeitaCustoNegativo() {
        Long categoria = banco.queryForObject("INSERT INTO categorias(nome) VALUES (?) RETURNING id", Long.class, "Teste custo");
        assertThatThrownBy(() -> banco.update(
            "INSERT INTO produtos(sku,nome,categoria_id,custo_unitario) VALUES (?,?,?,?)",
            "TESTE-CUSTO", "Produto fictício", categoria, -1))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void bancoRejeitaMovimentacaoZero() {
        Long categoria = banco.queryForObject("INSERT INTO categorias(nome) VALUES (?) RETURNING id", Long.class, "Teste movimento");
        Long produto = banco.queryForObject("INSERT INTO produtos(sku,nome,categoria_id,custo_unitario) VALUES (?,?,?,?) RETURNING id",
            Long.class, "TESTE-MOV", "Produto fictício", categoria, 10);
        Long autor = banco.queryForObject("INSERT INTO usuarios(login,nome,senha_hash,perfil) VALUES (?,?,?,?) RETURNING id",
            Long.class, "teste.mov", "Teste", "hash-ficticio-sem-autenticacao", "OPERADOR");
        assertThatThrownBy(() -> banco.update(
            "INSERT INTO movimentacoes(operacao_id,produto_id,autor_id,tipo,quantidade,saldo_anterior,saldo_posterior,justificativa) VALUES (?,?,?,?,?,?,?,?)",
            java.util.UUID.randomUUID(), produto, autor, "ENTRADA", 0, 0, 0, "Teste"))
            .isInstanceOf(DataIntegrityViolationException.class);
    }
}
