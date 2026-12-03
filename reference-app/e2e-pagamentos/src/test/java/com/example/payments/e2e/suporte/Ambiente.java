package com.example.payments.e2e.suporte;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Configuração do ambiente integrado em que as jornadas rodam ({@code -Pe2e.ambiente=local|uat}). Lê
 * {@code ambientes/<nome>.properties}; {@code ${VAR}} e {@code ${VAR:padrão}} vêm das variáveis de ambiente (as URLs de
 * uat ficam no pipeline, nunca no repositório). Um valor obrigatório sem definição falha com mensagem clara.
 */
public final class Ambiente {

    private static final Pattern VARIAVEL = Pattern.compile("\\$\\{([A-Z0-9_]+)(?::([^}]*))?}");
    private static final Ambiente ATUAL = carregar(System.getProperty("e2e.ambiente", "local"));

    private final String nome;
    private final Properties propriedades;

    private Ambiente(String nome, Properties propriedades) {
        this.nome = nome;
        this.propriedades = propriedades;
    }

    public static Ambiente atual() {
        return ATUAL;
    }

    public String nome() {
        return nome;
    }

    public String consentServiceUrl() {
        return obrigatoria("consent-service.url");
    }

    public String paymentInitiationUrl() {
        return obrigatoria("payment-initiation-service.url");
    }

    public String kafkaBootstrapServers() {
        return obrigatoria("kafka.bootstrap-servers");
    }

    /** Atraso do arranjo simulado; vazio quando o ambiente não permite controlar (uat). */
    public Optional<Duration> atrasoDoArranjo() {
        return duracao(obrigatoria("settlement-simulator.result-delay"));
    }

    public Duration esperaMaxima() {
        return duracao(obrigatoria("espera.maxima")).orElse(Duration.ofSeconds(60));
    }

    private String obrigatoria(String chave) {
        String valor = propriedades.getProperty(chave);
        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException("Ambiente '" + nome + "' sem a propriedade " + chave
                    + " (ambientes/" + nome + ".properties ou a variável de ambiente que ela cita).");
        }
        return valor;
    }

    private static Optional<Duration> duracao(String valor) {
        Matcher m = Pattern.compile("(\\d+)(ms|s|m)").matcher(valor.strip());
        if (!m.matches()) {
            return Optional.empty();
        }
        long n = Long.parseLong(m.group(1));
        return Optional.of(switch (m.group(2)) {
            case "ms" -> Duration.ofMillis(n);
            case "m" -> Duration.ofMinutes(n);
            default -> Duration.ofSeconds(n);
        });
    }

    private static Ambiente carregar(String nome) {
        var bruto = new Properties();
        try (InputStream in = Ambiente.class.getResourceAsStream("/ambientes/" + nome + ".properties")) {
            if (in == null) {
                throw new IllegalStateException("Ambiente desconhecido: " + nome + " (crie src/test/resources/ambientes/" + nome + ".properties)");
            }
            bruto.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        var resolvidas = new Properties();
        bruto.forEach((chave, valor) -> {
            Matcher m = VARIAVEL.matcher(valor.toString());
            var saida = new StringBuilder();
            while (m.find()) {
                String env = System.getenv(m.group(1));
                String substituto = env != null ? env : m.group(2) != null ? m.group(2) : "";
                m.appendReplacement(saida, Matcher.quoteReplacement(substituto));
            }
            m.appendTail(saida);
            resolvidas.setProperty(chave.toString(), saida.toString());
        });
        return new Ambiente(nome, resolvidas);
    }
}
