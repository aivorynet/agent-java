package com.aivory.monitor;

import java.lang.reflect.Method;
import java.util.Map;

/** The program of AgentEndToEndTest. It uses reflection, because it has no log library at compile time. */
public class Program {

    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "crash":
                throw new RuntimeException("early", new IllegalStateException("root"));
            case "handled":
                try {
                    fail("handled");
                } catch (IllegalArgumentException e) {
                    Integer.valueOf(1);
                }
                break;
            case "log4j":
                log(Class.forName("org.apache.logging.log4j.LogManager").getMethod("getLogger", String.class).invoke(null, "shop.cart"));
                break;
            case "logback":
                Object context = Class.forName("ch.qos.logback.classic.LoggerContext").getConstructor().newInstance();
                log(context.getClass().getMethod("getLogger", String.class).invoke(context, "shop.cart"));
                break;
            case "secret":
                report(new RuntimeException("postgres://u:hunter2@db/x"), Map.of("password", "hunter2", "shop", "berlin", "deep", Map.of("api_key", "hunter2")));
                break;
            case "wait":
                report(new RuntimeException("before the backend"), Map.of());
                Class.forName("com.aivory.monitor.agent.AIVoryAgent").getMethod("flush", long.class).invoke(null, 15000L);
                break;
            case "flood":
                report(at(1), Map.of());
                for (int i = 0; i < 500; i++) {
                    report(at(2), Map.of());
                }
                for (int n = 3; n < 60; n++) {
                    report(at(n), Map.of());
                }
                Class.forName("com.aivory.monitor.agent.AIVoryAgent").getMethod("flush", long.class).invoke(null, 15000L);
                break;
            default:
                throw new IllegalArgumentException(args[0]);
        }
    }

    private static void fail(String text) {
        throw new IllegalArgumentException(text);
    }

    private static Throwable at(int line) {
        Throwable t = new RuntimeException("flood " + line);
        t.setStackTrace(new StackTraceElement[] {new StackTraceElement("com.aivory.monitor.Shop", "sell", "Shop.java", line)});
        return t;
    }

    private static void report(Throwable t, Map<String, Object> context) throws Exception {
        Class.forName("com.aivory.monitor.agent.AIVoryAgent").getMethod("captureException", Throwable.class, Map.class).invoke(null, t, context);
    }

    private static void log(Object logger) throws Exception {
        Class<?> type = logger.getClass().getName().contains("logback") ? logger.getClass() : Class.forName("org.apache.logging.log4j.Logger");
        Method withError = type.getMethod("error", String.class, Throwable.class);
        Throwable e = new RuntimeException("with exception");
        withError.invoke(logger, "failed", e);
        withError.invoke(logger, "failed again", new RuntimeException("wrapper", e));
        type.getMethod("error", String.class).invoke(logger, "order 42 failed");
        type.getMethod("warn", String.class).invoke(logger, "not this one");
    }
}
