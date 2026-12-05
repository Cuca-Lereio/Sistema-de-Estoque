package br.com.sistemadeestoque.seguranca;

import java.util.Arrays;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
final class EventosLogin {
    private static final Logger LOG = LoggerFactory.getLogger(EventosLogin.class);
    private final JdbcTemplate banco;
    private final long[] contagens = new long[PoliticaLogin.Evento.values().length];
    private long perdasAcumuladas;

    EventosLogin(DataSource fonte) {
        banco = new JdbcTemplate(fonte);
        banco.setQueryTimeout(5);
    }

    synchronized void contar(PoliticaLogin.Evento motivo) {
        contagens[motivo.ordinal()]++;
    }

    private synchronized long[] retirar() {
        long[] lote = contagens.clone();
        Arrays.fill(contagens, 0);
        return lote;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    void persistir() {
        long[] lote = retirar();
        long total = Arrays.stream(lote).sum();
        if (total > 0) {
            try {
                banco.update("""
                    INSERT INTO eventos_login AS e (minuto, por_ip, por_conta, progressoes, capacidade)
                    VALUES (date_trunc('minute', CURRENT_TIMESTAMP), ?, ?, ?, ?)
                    ON CONFLICT (minuto) DO UPDATE SET por_ip=e.por_ip+excluded.por_ip,
                        por_conta=e.por_conta+excluded.por_conta, progressoes=e.progressoes+excluded.progressoes,
                        capacidade=e.capacidade+excluded.capacidade
                    """, lote[PoliticaLogin.Evento.IP.ordinal()], lote[PoliticaLogin.Evento.CONTA.ordinal()],
                    lote[PoliticaLogin.Evento.PROGRESSAO.ordinal()], lote[PoliticaLogin.Evento.CAPACIDADE.ordinal()]);
            } catch (DataAccessException falha) {
                perdasAcumuladas += total;
                LOG.warn("Persistência de eventos de login indisponível. Contagem sem confirmação desde o início: {}", perdasAcumuladas);
            }
        }
        try {
            banco.update("DELETE FROM eventos_login WHERE minuto < CURRENT_TIMESTAMP - INTERVAL '30 days'");
        } catch (DataAccessException falha) {
            LOG.warn("Retenção de eventos de login pendente até o próximo ciclo.");
        }
    }
}
