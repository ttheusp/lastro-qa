package com.example.payments.uat.base;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lê uat.properties, trocando ${VAR} pela variável de ambiente do pipeline. */
public final class Config {

    private static final Pattern VAR = Pattern.compile("\\$\\{([A-Z0-9_]+)}");
    private static final Properties PROPS = load();

    private Config() { }

    public static String get(String key) {
        String raw = PROPS.getProperty(key);
        if (raw == null) {
            throw new IllegalStateException("uat.properties sem a chave " + key);
        }
        Matcher m = VAR.matcher(raw);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String value = System.getenv(m.group(1));
            if (value == null) {
                throw new IllegalStateException("variável " + m.group(1) + " não definida no pipeline");
            }
            m.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        m.appendTail(out);
        return out.toString();
    }

    public static int getInt(String key) {
        return Integer.parseInt(get(key));
    }

    private static Properties load() {
        Properties p = new Properties();
        try (InputStream in = Config.class.getResourceAsStream("/uat.properties")) {
            p.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return p;
    }
}
