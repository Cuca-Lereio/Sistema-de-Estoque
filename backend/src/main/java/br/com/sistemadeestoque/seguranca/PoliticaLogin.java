package br.com.sistemadeestoque.seguranca;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import org.springframework.scheduling.annotation.Scheduled;

final class PoliticaLogin {
    static final int MAX_CHAVES = 10_000;
    private static final long MINUTO = 60_000;
    private static final int POR_IP = 20;
    private static final int POR_CONTA = 5;

    enum Resultado { SUCESSO, CREDENCIAL_RECUSADA, INDETERMINADO }
    enum Evento { IP, CONTA, PROGRESSAO, CAPACIDADE }

    private static class Janela {
        long fim;
        int usadas;

        void consumir(long agora, long duracao) {
            if (agora >= fim) {
                fim = agora + duracao;
                usadas = 0;
            }
            usadas++;
        }

        long impedimento(long agora, int limite) {
            return usadas >= limite && fim > agora ? fim : 0;
        }
    }

    private static final class Conta extends Janela {
        final ArrayDeque<Tentativa> pendentes = new ArrayDeque<>(POR_CONTA);
        int falhas;
        long falhasAte;
        int nivel;
        long historicoAte;
        long bloqueadaAte;

        boolean expirou(long agora) {
            return pendentes.isEmpty() && agora >= fim && agora >= historicoAte
                && agora >= falhasAte && agora >= bloqueadaAte;
        }
    }

    static final class Tentativa {
        private final Conta conta;
        private final long admitidaEm;
        private Resultado resultado;

        private Tentativa(Conta conta, long agora) {
            this.conta = conta;
            this.admitidaEm = agora;
        }
    }

    record Decisao(Tentativa tentativa, int status, long segundos) {}

    private final Map<String, Janela> ips = new HashMap<>();
    private final Map<String, Conta> contas = new HashMap<>();
    private final LongSupplier milissegundos;
    private final EventosLogin eventos;
    private long proximaLimpeza;

    PoliticaLogin(EventosLogin eventos) {
        long origem = System.nanoTime();
        this(() -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - origem), eventos);
    }

    PoliticaLogin(LongSupplier milissegundos, EventosLogin eventos) {
        this.milissegundos = milissegundos;
        this.eventos = eventos;
    }

    @Scheduled(fixedDelay = MINUTO)
    synchronized void limparExpirados() {
        limparSeNecessario(milissegundos.getAsLong());
    }

    private void limparSeNecessario(long agora) {
        if (agora < proximaLimpeza) return;
        ips.values().removeIf(ip -> agora >= ip.fim);
        contas.values().removeIf(conta -> conta.expirou(agora));
        proximaLimpeza = agora + MINUTO;
    }

    synchronized Decisao admitir(String endereco, String login) {
        long agora = milissegundos.getAsLong();
        limparSeNecessario(agora);
        Janela ip = ips.get(endereco);
        Conta conta = contas.get(login);
        long fimConta = conta == null ? 0 :
            Math.max(conta.impedimento(agora, POR_CONTA), conta.bloqueadaAte);
        long fimIp = ip == null ? 0 : ip.impedimento(agora, POR_IP);
        if (fimIp > agora) {
            return negar(Evento.IP, 429, Math.max(fimIp, fimConta) - agora);
        }
        if (ip == null) {
            if (ips.size() >= MAX_CHAVES) return negar(Evento.CAPACIDADE, 503, proximaLimpeza - agora);
            ip = new Janela();
            ips.put(endereco, ip);
        }
        // A cota de origem inclui pedidos recusados por conta.
        ip.consumir(agora, MINUTO);
        if (fimConta > agora) {
            return negar(Evento.CONTA, 429, Math.max(fimConta, ip.impedimento(agora, POR_IP)) - agora);
        }
        if (conta == null) {
            if (contas.size() >= MAX_CHAVES) return negar(Evento.CAPACIDADE, 503, proximaLimpeza - agora);
            conta = new Conta();
            contas.put(login, conta);
        }
        // Uma verificação lenta de uma janela anterior nunca forma uma fila ilimitada.
        if (conta.pendentes.size() >= POR_CONTA) return negar(Evento.CAPACIDADE, 503, 1000);
        conta.consumir(agora, 5 * MINUTO);
        var tentativa = new Tentativa(conta, agora);
        conta.pendentes.addLast(tentativa);
        return new Decisao(tentativa, 0, 0);
    }

    private Decisao negar(Evento evento, int status, long espera) {
        eventos.contar(evento);
        return new Decisao(null, status, Math.max(1, Math.ceilDiv(espera, 1000)));
    }

    synchronized void concluir(Tentativa tentativa, Resultado resultado) {
        if (tentativa.resultado != null) return;
        tentativa.resultado = resultado;
        Conta conta = tentativa.conta;
        long agora = milissegundos.getAsLong();
        // O BCrypt ocorre fora do monitor. Aplicar resultados em ordem de admissão
        // impede que a ordem de término das threads altere a progressão.
        while (!conta.pendentes.isEmpty() && conta.pendentes.getFirst().resultado != null) {
            Tentativa pronta = conta.pendentes.removeFirst();
            if (pronta.resultado == Resultado.SUCESSO) {
                conta.falhas = conta.nivel = 0;
                conta.falhasAte = conta.historicoAte = 0;
            } else if (pronta.resultado == Resultado.CREDENCIAL_RECUSADA) {
                if (pronta.admitidaEm >= conta.falhasAte) {
                    conta.falhas = 0;
                    conta.falhasAte = pronta.admitidaEm + 5 * MINUTO;
                }
                if (++conta.falhas == POR_CONTA) {
                    if (agora >= conta.historicoAte) {
                        conta.nivel = 0;
                        conta.historicoAte = agora + 60 * MINUTO;
                    }
                    conta.nivel = Math.min(3, conta.nivel + 1);
                    conta.bloqueadaAte = agora + conta.nivel * 5 * MINUTO;
                    conta.falhas = 0;
                    conta.falhasAte = 0;
                    eventos.contar(Evento.PROGRESSAO);
                }
            }
        }
    }
}
