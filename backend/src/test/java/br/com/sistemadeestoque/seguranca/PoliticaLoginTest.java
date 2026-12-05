package br.com.sistemadeestoque.seguranca;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import static br.com.sistemadeestoque.seguranca.PoliticaLogin.Resultado.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PoliticaLoginTest {
    @Test void chaveDeContaAcompanhaANormalizacaoDoFormulario() {
        for (char margem = 0; margem <= ' '; margem++) {
            assertThat(LimiteLogin.chaveDaConta(margem + "Conta.Exemplo" + margem)).isEqualTo("conta.exemplo");
        }
        assertThat(LimiteLogin.chaveDaConta(null)).isEqualTo(LimiteLogin.chaveDaConta(""));
    }

    private final AtomicLong tempo = new AtomicLong();
    private final EventosLogin eventos = new EventosLogin(mock(DataSource.class));
    private final PoliticaLogin politica = new PoliticaLogin(tempo::get, eventos);

    private void concluir(String ip, String login, PoliticaLogin.Resultado resultado) {
        var decisao = politica.admitir(ip, login);
        assertThat(decisao.status()).isZero();
        politica.concluir(decisao.tentativa(), resultado);
    }

    private void episodio() {
        for (int i = 0; i < 5; i++) concluir("ip", "admin", CREDENCIAL_RECUSADA);
    }

    @Test void progressoesComTetoNaoSaoProrrogadasPorPedidosBloqueados() {
        for (long segundos : new long[]{300, 600, 900, 900}) {
            episodio();
            var inicio = politica.admitir("outra-origem", "admin");
            assertThat(inicio.status()).isEqualTo(429);
            assertThat(inicio.segundos()).isEqualTo(segundos);
            tempo.addAndGet(segundos * 1000 - 1);
            assertThat(politica.admitir("outra-origem", "admin").segundos()).isOne();
            tempo.incrementAndGet();
        }
        tempo.set(3_600_000);
        episodio();
        assertThat(politica.admitir("ip", "admin").segundos()).isEqualTo(300);
    }

    @Test void sucessoZeraHistoricoMasMantemAmbasAsCotas() {
        episodio();
        tempo.set(300_000);
        concluir("ip", "admin", SUCESSO);
        for (int i = 0; i < 4; i++) concluir("ip", "admin", INDETERMINADO);
        assertThat(politica.admitir("ip", "admin").segundos()).isEqualTo(300);
        for (int i = 0; i < 14; i++) concluir("ip", "outra" + i, SUCESSO);
        assertThat(politica.admitir("ip", "ainda-outra").segundos()).isEqualTo(60);
        tempo.set(600_000);
        episodio();
        assertThat(politica.admitir("ip", "admin").segundos()).isEqualTo(300);
    }

    @Test void esperaConsideraContaEIpInclusiveNaVigesimaOrigemAdmitida() {
        for (int i = 0; i < 5; i++) concluir("origem1", "conta", SUCESSO);
        tempo.set(290_000);
        for (int i = 0; i < 19; i++) concluir("origem2", "outra" + i, SUCESSO);
        assertThat(politica.admitir("origem2", "conta").segundos()).isEqualTo(60);
        assertThat(politica.admitir("origem3", "conta").segundos()).isEqualTo(10);
        tempo.set(300_000);
        assertThat(politica.admitir("origem2", "conta").segundos()).isEqualTo(50);
        concluir("origem3", "conta", SUCESSO);
    }

    @Test void ordemDosResultadosSeguraNaViradaDaJanela() {
        var tentativas = new ArrayList<PoliticaLogin.Tentativa>();
        for (int i = 0; i < 5; i++) tentativas.add(politica.admitir("ip", "conta").tentativa());
        for (int i = 4; i > 0; i--) politica.concluir(tentativas.get(i), CREDENCIAL_RECUSADA);
        tempo.set(300_000);
        assertThat(politica.admitir("ip", "conta").status()).isEqualTo(503);
        politica.concluir(tentativas.getFirst(), SUCESSO);
        // As quatro falhas anteriores já caducaram. Uma conclusão duplicada é inócua.
        politica.concluir(tentativas.getFirst(), CREDENCIAL_RECUSADA);
        for (int i = 0; i < 5; i++) concluir("ip", "conta", CREDENCIAL_RECUSADA);
        assertThat(politica.admitir("ip", "conta").segundos()).isEqualTo(300);
    }

    @Test void conclusaoDeSucessoForaDeOrdemNaoApagaFalhasPosteriores() {
        concluir("ip", "conta", INDETERMINADO);
        tempo.set(200_000);
        var tentativas = new ArrayList<PoliticaLogin.Tentativa>();
        for (int i = 0; i < 4; i++) tentativas.add(politica.admitir("ip", "conta").tentativa());
        for (int i = 3; i > 0; i--) politica.concluir(tentativas.get(i), CREDENCIAL_RECUSADA);
        politica.concluir(tentativas.getFirst(), SUCESSO);
        tempo.set(300_000);
        concluir("ip", "conta", CREDENCIAL_RECUSADA);
        concluir("ip", "conta", CREDENCIAL_RECUSADA);
        assertThat(politica.admitir("ip", "conta").status()).isEqualTo(429);
    }

    private List<PoliticaLogin.Decisao> simultaneas(boolean mesmaConta) throws Exception {
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var inicio = new CountDownLatch(1);
            var tarefas = new ArrayList<java.util.concurrent.Future<PoliticaLogin.Decisao>>();
            for (int i = 0; i < 64; i++) {
                String chave = Integer.toString(i);
                Callable<PoliticaLogin.Decisao> tarefa = () -> {
                    inicio.await();
                    return politica.admitir(mesmaConta ? chave : "comum", mesmaConta ? "comum" : chave);
                };
                tarefas.add(pool.submit(tarefa));
            }
            inicio.countDown();
            var decisoes = new ArrayList<PoliticaLogin.Decisao>();
            for (var tarefa : tarefas) decisoes.add(tarefa.get());
            var finais = decisoes.stream().filter(d -> d.tentativa() != null)
                .map(d -> pool.submit(() -> politica.concluir(d.tentativa(), CREDENCIAL_RECUSADA))).toList();
            for (var futuro : finais) futuro.get();
            return decisoes;
        }
    }

    @Test void admissoesEConclusoesConcorrentesRespeitamContaEIp() throws Exception {
        var porConta = simultaneas(true);
        assertThat(porConta).filteredOn(d -> d.status() == 0).hasSize(5);
        assertThat(porConta).filteredOn(d -> d.status() == 429).hasSize(59);
        tempo.addAndGet(300_000);
        simultaneas(true);
        assertThat(politica.admitir("externa", "comum").segundos()).isEqualTo(600);
        tempo.addAndGet(3_600_000);
        var porIp = simultaneas(false);
        assertThat(porIp).filteredOn(d -> d.status() == 0).hasSize(20);
        assertThat(porIp).filteredOn(d -> d.status() == 429).hasSize(44);
    }

    @Test void capacidadeRealDezMilPorMapaPreservaChavesERecuperaAposExpiracao() {
        for (int i = 0; i < PoliticaLogin.MAX_CHAVES; i++) concluir("ip" + i, "conta" + i, SUCESSO);
        for (int i = 0; i < 50_000; i++) {
            assertThat(politica.admitir("ip-novo" + i, "conta-nova" + i).status()).isEqualTo(503);
        }
        for (int i = 0; i < 4; i++) concluir("ip0", "conta0", SUCESSO);
        assertThat(politica.admitir("ip0", "conta0").status()).isEqualTo(429);
        assertThat(politica.admitir("ip1", "conta-nova").status()).isEqualTo(503);
        tempo.set(60_000);
        for (int i = 0; i < 50_000; i++) {
            assertThat(politica.admitir("novo" + i % 10_000, "nova" + i).status()).isEqualTo(503);
        }
        for (String nome : List.of("ips", "contas")) {
            var tabela = (Map<?, ?>) org.springframework.test.util.ReflectionTestUtils.getField(politica, nome);
            assertThat(tabela).hasSize(PoliticaLogin.MAX_CHAVES);
        }
        tempo.set(300_000);
        concluir("origem-livre", "nova", SUCESSO);
        for (String nome : List.of("ips", "contas")) {
            var tabela = (Map<?, ?>) org.springframework.test.util.ReflectionTestUtils.getField(politica, nome);
            assertThat(tabela).hasSize(1);
        }
    }

    @Test void reinicioZeraEstadoEIncertezaDeServicoNaoElevaONivel() {
        for (int i = 0; i < 5; i++) concluir("ip", "conta", INDETERMINADO);
        tempo.set(300_000);
        for (int i = 0; i < 5; i++) concluir("ip", "conta", CREDENCIAL_RECUSADA);
        assertThat(politica.admitir("ip", "conta").segundos()).isEqualTo(300);
        assertThat(new PoliticaLogin(tempo::get, eventos).admitir("ip", "conta").status()).isZero();
    }
}
