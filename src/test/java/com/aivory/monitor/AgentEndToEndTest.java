package com.aivory.monitor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Starts small programs with the finished agent and looks at what arrives. */
class AgentEndToEndTest {

    static class Hub extends WebSocketServer {
        final List<JsonObject> errors = new CopyOnWriteArrayList<>();

        Hub(int port) {
            super(new InetSocketAddress("127.0.0.1", port));
            setReuseAddr(true);
        }

        @Override
        public void onMessage(WebSocket socket, String text) {
            JsonObject m = JsonParser.parseString(text).getAsJsonObject();
            if ("register".equals(m.get("type").getAsString())) {
                socket.send("{\"type\":\"registered\",\"payload\":{}}");
            } else if ("exception".equals(m.get("type").getAsString())) {
                errors.add(m.getAsJsonObject("payload"));
            }
        }

        List<String> messages() {
            return errors.stream().map(e -> e.get("message").getAsString()).collect(Collectors.toList());
        }

        @Override public void onOpen(WebSocket s, ClientHandshake h) { }
        @Override public void onClose(WebSocket s, int c, String r, boolean remote) { }
        @Override public void onError(WebSocket s, Exception e) { }
        @Override public void onStart() { }
    }

    private static int freePort() throws Exception {
        try (java.net.ServerSocket s = new java.net.ServerSocket(0)) {
            return s.getLocalPort();
        }
    }

    private static Process start(int port, String mode, String... options) throws Exception {
        List<String> command = new ArrayList<>(List.of(System.getProperty("java.home") + "/bin/java", "-Xmx128m",
                "-javaagent:" + System.getProperty("agent.jar"), "-Daivory.api.key=k", "-Daivory.backend.url=ws://127.0.0.1:" + port));
        command.addAll(List.of(options));
        command.addAll(List.of("-cp", System.getProperty("java.class.path"), "com.aivory.monitor.Program", mode));
        return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
    }

    private static int end(Process p) throws Exception {
        assertTrue(p.waitFor(20, TimeUnit.SECONDS), "the program did not end");
        return p.exitValue();
    }

    private static Hub run(String mode, String... options) throws Exception {
        Hub hub = new Hub(freePort());
        hub.start();
        end(start(hub.getPort() == 0 ? hub.getAddress().getPort() : hub.getPort(), mode, options));
        hub.stop();
        return hub;
    }

    @Test
    void crashAtTheFirstMomentArrives() throws Exception {
        Hub hub = run("crash");
        assertEquals(List.of("early"), hub.messages());
        JsonObject frame = hub.errors.get(0).getAsJsonArray("stack_trace").get(0).getAsJsonObject();
        assertEquals("com/aivory/monitor/Program.java", frame.get("file_path").getAsString());
        assertTrue(frame.get("line_number").getAsInt() > 0);
        assertTrue(hub.errors.get(0).toString().contains("IllegalStateException: root"));
    }

    @Test
    void handledExceptionsAreNotReported() throws Exception {
        assertEquals(List.of(), run("handled").messages());
        assertEquals(List.of("handled"), run("handled", "-Daivory.capture.thrown=true", "-Daivory.include=com.aivory.monitor.Program").messages());
    }

    @Test
    void log4jErrorsArriveOnce() throws Exception {
        assertEquals(List.of("with exception", "order 42 failed"), run("log4j").messages());
    }

    @Test
    void logbackErrorsArriveOnce() throws Exception {
        assertEquals(List.of("with exception", "order 42 failed"), run("logback").messages());
    }

    @Test
    void secretsStayInTheProcess() throws Exception {
        String all = run("secret").errors.toString();
        assertFalse(all.contains("hunter2"), all);
        assertTrue(all.contains("berlin"), all);
    }

    @Test
    void backendThatStartsLaterGetsTheError() throws Exception {
        int port = freePort();
        Process p = start(port, "wait");
        Thread.sleep(2500);
        Hub hub = new Hub(port);
        hub.start();
        end(p);
        hub.stop();
        assertEquals(List.of("before the backend"), hub.messages());
    }

    @Test
    void floodOfOneErrorHidesNoOtherError() throws Exception {
        int port = freePort();
        Process p = start(port, "flood");
        Thread.sleep(2500);
        Hub hub = new Hub(port);
        hub.start();
        end(p);
        hub.stop();
        assertEquals(59, hub.messages().stream().distinct().count());
    }

    @Test
    void deadBackendDoesNotKeepTheProgram() throws Exception {
        long start = System.nanoTime();
        assertEquals(1, end(start(freePort(), "crash")));
        assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(12));
    }
}
