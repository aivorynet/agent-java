package com.aivory.monitor.agent;

import com.aivory.monitor.agent.capture.ExceptionCapture;
import com.aivory.monitor.agent.connection.BackendConnection;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The one place that turns an error into a report. It never throws into the program.
 */
public final class ErrorReporter {

    private static final String[] LOG_PACKAGES = {
            "org.apache.logging.", "org.apache.log4j.", "org.apache.commons.logging.", "ch.qos.logback.", "org.slf4j.",
            "java.util.logging.", "org.jboss.logging.", "com.aivory.monitor.agent.", "java.lang.Thread"
    };

    /** Exceptions that were sent. The same one often passes a log call and then an outer handler. */
    private static final Set<Throwable> REPORTED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> false);

    private ErrorReporter() {
    }

    public static void report(Throwable thrown, String origin, Map<String, Object> context) {
        AgentConfig config = AIVoryAgent.getConfig();
        BackendConnection connection = AIVoryAgent.getConnection();
        if (thrown == null || config == null || connection == null || thrown instanceof ThreadDeath || ACTIVE.get()) {
            return;
        }
        ACTIVE.set(true);
        try {
            if (config.shouldSample() && isFirst(thrown)) {
                ExceptionCapture capture = new ExceptionCapture(config);
                capture.capture(thrown);
                connection.sendException(capture, with(context, "origin", origin));
            }
        } catch (Throwable e) {
            debug(config, e);
        } finally {
            ACTIVE.set(false);
        }
    }

    /**
     * Called for each event of Log4j 2 and Logback. The event comes from the class loader of the
     * program, so only reflection can read it.
     */
    public static void onLogEvent(Object event) {
        AgentConfig config = AIVoryAgent.getConfig();
        BackendConnection connection = AIVoryAgent.getConnection();
        if (event == null || config == null || connection == null || ACTIVE.get()) {
            return;
        }
        try {
            String level = String.valueOf(call(event, "getLevel"));
            if (!"ERROR".equals(level) && !"FATAL".equals(level)) {
                return;
            }
            boolean log4j = event.getClass().getName().startsWith("org.apache.");
            String message = String.valueOf(log4j ? call(call(event, "getMessage"), "getFormattedMessage") : call(event, "getFormattedMessage"));
            Object thrown = log4j ? call(event, "getThrown") : call(call(event, "getThrowableProxy"), "getThrowable");
            Map<String, Object> context = new HashMap<>();
            context.put("logger", String.valueOf(call(event, "getLoggerName")));
            context.put("level", level);
            if (thrown instanceof Throwable) {
                context.put("log_message", message);
                report((Throwable) thrown, "log", context);
                return;
            }
            ACTIVE.set(true);
            try {
                // With several loggers in a hierarchy, Log4j 2 shows the same event more than once.
                if (config.shouldSample() && LAST_EVENT.get().get() != event) {
                    LAST_EVENT.set(new java.lang.ref.WeakReference<>(event));
                    ExceptionCapture capture = new ExceptionCapture(config);
                    capture.captureLog(message, callerFrames());
                    connection.sendException(capture, with(context, "origin", "log"));
                }
            } finally {
                ACTIVE.set(false);
            }
        } catch (Throwable e) {
            debug(config, e);
        }
    }

    private static final ThreadLocal<java.lang.ref.WeakReference<Object>> LAST_EVENT =
            ThreadLocal.withInitial(() -> new java.lang.ref.WeakReference<>(null));

    /** False when this exception, or the cause of it, was already sent. */
    static boolean isFirst(Throwable thrown) {
        boolean first = true;
        Throwable current = thrown;
        for (int i = 0; current != null && i < 20; i++) {
            first &= !REPORTED.contains(current);
            current = current.getCause();
        }
        REPORTED.add(thrown);
        return first;
    }

    private static StackTraceElement[] callerFrames() {
        StackTraceElement[] all = Thread.currentThread().getStackTrace();
        int start = 0;
        while (start < all.length && isLogging(all[start].getClassName())) {
            start++;
        }
        return java.util.Arrays.copyOfRange(all, start, all.length);
    }

    private static boolean isLogging(String className) {
        for (String prefix : LOG_PACKAGES) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static Object call(Object target, String name) throws Exception {
        if (target == null) {
            return null;
        }
        Method method = null;
        // The class of the event can be hidden. Its interface is public.
        for (Class<?> type = target.getClass(); type != null && method == null; type = type.getSuperclass()) {
            for (Class<?> i : type.getInterfaces()) {
                try {
                    method = i.getMethod(name);
                    break;
                } catch (NoSuchMethodException ignored) {
                    // the next interface
                }
            }
        }
        if (method == null) {
            method = target.getClass().getMethod(name);
        }
        return method.invoke(target);
    }

    private static Map<String, Object> with(Map<String, Object> context, String key, Object value) {
        Map<String, Object> all = context == null ? new HashMap<>() : new HashMap<>(context);
        all.put(key, value);
        return all;
    }

    private static void debug(AgentConfig config, Throwable e) {
        if (config.isDebugEnabled()) {
            System.err.println("[AIVory Monitor] Error during capture: " + e);
        }
    }
}
