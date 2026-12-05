package br.com.sistemadeestoque.seguranca;

import java.sql.SQLException;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class EventosLoginTest {
    @Autowired DataSource fonte;
    @Autowired JdbcTemplate banco;

    @Test @Transactional
    void persisteLotesEmUmaLinhaSemIdentificadoresEExpiraSomenteOsAntigos() throws Exception {
        var eventos = new EventosLogin(fonte);
        banco.update("""
            INSERT INTO eventos_login VALUES
            (CURRENT_TIMESTAMP - INTERVAL '31 days', 1, 1, 1, 1),
            (CURRENT_TIMESTAMP - INTERVAL '29 days', 1, 1, 1, 1)
            """);
        var colunas = banco.queryForList("""
            SELECT column_name FROM information_schema.columns
            WHERE table_schema=current_schema() AND table_name='eventos_login' ORDER BY ordinal_position
            """, String.class);
        assertThat(colunas).containsExactly("minuto", "por_ip", "por_conta", "progressoes", "capacidade");
        // Transação própria do teste: CURRENT_TIMESTAMP identifica o mesmo minuto nos dois envios.
        long valorAnterior = banco.queryForObject("""
            SELECT coalesce(sum(por_conta),0) FROM eventos_login WHERE minuto=date_trunc('minute',CURRENT_TIMESTAMP)
            """, Long.class);
        try (var pool = Executors.newFixedThreadPool(8)) {
            var tarefas = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 8; i++) tarefas.add(pool.submit(() -> {
                for (int j = 0; j < 1000; j++) eventos.contar(PoliticaLogin.Evento.CONTA);
            }));
            for (var tarefa : tarefas) tarefa.get();
        }
        eventos.persistir();
        eventos.contar(PoliticaLogin.Evento.CONTA);
        eventos.persistir();
        assertThat(banco.queryForObject("""
            SELECT por_conta FROM eventos_login WHERE minuto=date_trunc('minute',CURRENT_TIMESTAMP)
            """, Long.class)).isEqualTo(valorAnterior + 8001);
        assertThat(banco.queryForObject("""
            SELECT count(*) FROM eventos_login WHERE minuto < CURRENT_TIMESTAMP - INTERVAL '30 days'
            """, Long.class)).isZero();
        assertThat(banco.queryForObject("""
            SELECT count(*) FROM eventos_login WHERE minuto=CURRENT_TIMESTAMP - INTERVAL '29 days'
            """, Long.class)).isOne();
    }

    @Test void indisponibilidadeNaoAcumulaFilaNemConsultaOBancoPorRequisicao(CapturedOutput logs) throws Exception {
        DataSource indisponivel = mock(DataSource.class);
        when(indisponivel.getConnection()).thenThrow(new SQLException("marcador-que-nao-deve-ir-ao-log"));
        var eventos = new EventosLogin(indisponivel);
        for (int i = 0; i < 50_000; i++) eventos.contar(PoliticaLogin.Evento.IP);
        var politica = new PoliticaLogin(() -> 0L, eventos);
        for (int i = 0; i < 5; i++) {
            var admissao = politica.admitir("origem", "conta");
            politica.concluir(admissao.tentativa(), PoliticaLogin.Resultado.CREDENCIAL_RECUSADA);
        }
        verify(indisponivel, never()).getConnection();
        eventos.persistir();
        verify(indisponivel, times(2)).getConnection();
        assertThat(politica.admitir("origem", "conta").status()).isEqualTo(429);
        assertThat(logs.getOut()).contains("50001").doesNotContain("marcador-que-nao-deve-ir-ao-log");
        eventos.persistir();
        verify(indisponivel, times(4)).getConnection();
        assertThat(logs.getOut()).contains("50002");
    }

    @Test void mantemRetencaoQuandoSomenteAEscritaDoLoteFalha() throws Exception {
        var fonteParcial = mock(DataSource.class);
        var conexao = mock(java.sql.Connection.class);
        var comando = mock(java.sql.Statement.class);
        when(fonteParcial.getConnection()).thenThrow(new SQLException()).thenReturn(conexao);
        when(conexao.createStatement()).thenReturn(comando);
        var eventos = new EventosLogin(fonteParcial);
        eventos.contar(PoliticaLogin.Evento.IP);
        eventos.persistir();
        verify(comando).executeUpdate(startsWith("DELETE FROM eventos_login WHERE minuto <"));
    }
}
