package ai.rhaf.portal.tests;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(95)
class CoreForwardReconnectIT {

    private static final String FORWARD = "/api/rhaf/v1/forwards/reconnect-probe";

    private static final String CREDENTIAL_HEADER = "X-Test-Credential";

    @TempDir
    Path tlsDirectory;

    @Test
    void backsOffAcrossChangingFailures() throws Exception {
        try (var target = new FailingTarget(502, 502, 503, 502, 401);
                var harness = new CoreHarness("forward-reconnect-backoff")) {
            startCore(harness, target, "1");

            target.nextAttempt(); // Startup discovery.
            long firstRetry = target.nextAttempt().time();
            long repeatedFailure = target.nextAttempt().time();
            long changedFailure = target.nextAttempt().time();
            long denied = target.nextAttempt().time();
            assertDelay(firstRetry, repeatedFailure, 2);
            assertDelay(repeatedFailure, changedFailure, 4);
            assertDelay(changedFailure, denied, 8);
            target.assertQuiet(18);

            assertUnavailable(harness);
        }
    }

    @Test
    void logsRepeatedTransportFailureOnlyAtDebug() throws Exception {
        try (var target = new FailingTarget(502, 502, 401);
                var harness = new CoreHarness("forward-reconnect-logging")) {
            startCore(harness, target, "1");
            target.nextAttempt();
            target.nextAttempt();
            target.nextAttempt();
            target.assertQuiet(6);

            List<String> log = harness.coreLog().lines().toList();
            Assertions.assertEquals(
                    1,
                    log.stream()
                            .filter(line -> line.contains("rmcp::transport::worker") && line.contains("ERROR"))
                            .count(),
                    "Only startup discovery should emit a raw transport error");
            for (String diagnostic :
                    List.of("forward discovery transport failed", "published forward with status message")) {
                List<String> levels = log.stream()
                        .filter(line -> line.contains("reconnect-probe")
                                && line.contains(diagnostic)
                                && line.contains("MCP handshake failed"))
                        .map(line -> line.split("\\s+", 3)[1])
                        .toList();
                List<String> expectedLevels =
                        diagnostic.startsWith("published") ? List.of("WARN", "DEBUG") : List.of("DEBUG");
                Assertions.assertEquals(expectedLevels, levels, diagnostic);
            }
            assertUnavailable(harness);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403})
    void authenticationDenialPausesReconnectUntilReplacement(int status) throws Exception {
        try (var target = new FailingTarget(status);
                var harness = new CoreHarness("forward-reconnect-auth-" + status)) {
            URI healthyTarget = harness.startFixture().resolve("/mcp");
            harness.startCore(reconnectEnvironment("1"));
            harness.request("POST", harness.management("/api/rhaf/v1/forwards"), registration(target.address()), 201);
            target.nextAttempt();
            assertUnavailable(harness);
            target.assertQuiet(6);

            var replacement = registration(healthyTarget);
            var available = harness.request("PUT", harness.management(FORWARD), replacement)
                    .at("/data/available");
            Assertions.assertTrue(available.asBoolean());
        }
    }

    @Test
    void zeroIntervalDisablesReconnectAfterTransientFailure() throws Exception {
        try (var target = new FailingTarget(502);
                var harness = new CoreHarness("forward-reconnect-disabled")) {
            startCore(harness, target, "0");
            target.nextAttempt();
            assertUnavailable(harness);
            target.assertQuiet(6);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403})
    void credentialDenialPausesUntilReferencedBindingChanges(int status) throws Exception {
        // Use the full diagnostic as the synthetic credential so redaction removes its HTTP status.
        String diagnostic = status == 401
                ? "MCP server at [redacted] requires authentication (HTTP 401)"
                : "MCP server at [redacted] rejected the credential: insufficient scope (HTTP 403)";
        String rotatedCredential = "synthetic-rotated-credential";
        Map<String, String> environment = new HashMap<>(reconnectEnvironment("1"));
        environment.put("SSL_CERT_FILE", tlsDirectory.resolve("fixture.pem").toString());
        environment.put("RHAF_INITIAL_TEST_CREDENTIAL", diagnostic);
        environment.put("RHAF_ROTATED_TEST_CREDENTIAL", rotatedCredential);

        try (var target = new FailingTarget(httpsServer(), 502, status);
                var harness = new CoreHarness("forward-reconnect-bound-" + status)) {
            URI address = target.address();
            harness.configureCore(bindingConfig(address, "RHAF_INITIAL_TEST_CREDENTIAL"));
            harness.startCore(environment);
            ObjectNode request = registration(address);
            request.putObject("credentialBindings").put("discovery", "discovery");
            harness.request("POST", harness.management("/api/rhaf/v1/forwards"), request, 201);
            Assertions.assertEquals(diagnostic, target.nextAttempt().credential());
            Assertions.assertEquals(diagnostic, target.nextAttempt().credential());
            target.assertQuiet(6);
            assertUnavailable(harness);

            String log = harness.coreLog();
            Assertions.assertTrue(log.contains("Forward discovery denied: <redacted>"));
            Assertions.assertFalse(log.contains(diagnostic), "Credential leaked into Core logs");

            harness.restartCore(environment);
            target.assertQuiet(6);
            assertUnavailable(harness);

            harness.configureCore(bindingConfig(address, "RHAF_ROTATED_TEST_CREDENTIAL"));
            harness.restartCore(environment);
            Assertions.assertEquals(rotatedCredential, target.nextAttempt().credential());
        }
    }

    @Test
    void staleReconnectFailurePreservesSameAddressRefreshAfterRestart() throws Exception {
        var reconnectStarted = new CountDownLatch(1);
        var releaseFailure = new CountDownLatch(1);
        var failureResponseSent = new CompletableFuture<Void>();
        var attempts = new AtomicInteger();
        InetAddress loopback = InetAddress.getLoopbackAddress();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
                var barrier = new FailingTarget(502, 401);
                var harness = new CoreHarness("stale-reconnect-failure")) {
            var target = HttpServer.create(new InetSocketAddress(loopback, 0), 0);
            target.setExecutor(executor);
            target.createContext("/mcp", exchange -> {
                try (exchange) {
                    if (!"POST".equals(exchange.getRequestMethod())) {
                        exchange.sendResponseHeaders(405, -1);
                        return;
                    }
                    var request = CoreHarness.json(
                            new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    if (!request.has("id")) {
                        exchange.sendResponseHeaders(202, -1);
                        return;
                    }
                    String method = request.path("method").asText();
                    int attempt = "initialize".equals(method) ? attempts.incrementAndGet() : Integer.MAX_VALUE;
                    if (attempt == 3) {
                        reconnectStarted.countDown();
                        try {
                            if (!releaseFailure.await(12, TimeUnit.SECONDS)) {
                                throw new IOException("Timed out holding reconnect response");
                            }
                            exchange.sendResponseHeaders(502, -1);
                            failureResponseSent.complete(null);
                        } catch (InterruptedException failure) {
                            Thread.currentThread().interrupt();
                            failureResponseSent.completeExceptionally(failure);
                        } catch (IOException failure) {
                            failureResponseSent.completeExceptionally(failure);
                        }
                        return;
                    }
                    if (attempt <= 2) {
                        exchange.sendResponseHeaders(502, -1);
                        return;
                    }
                    String result =
                            switch (method) {
                                case "initialize" ->
                                    """
                                {"protocolVersion":"2025-03-26","capabilities":{"tools":{}},
                                 "serverInfo":{"name":"reconnect-target","version":"1"}}
                                """;
                                case "tools/list" ->
                                    """
                                {"tools":[{"name":"refreshed_tool","inputSchema":{"type":"object"}}]}
                                """;
                                case "resources/list" -> "{\"resources\":[]}";
                                case "resources/templates/list" -> "{\"resourceTemplates\":[]}";
                                case "prompts/list" -> "{\"prompts\":[]}";
                                default -> null;
                            };
                    if (result == null) {
                        exchange.sendResponseHeaders(400, -1);
                        return;
                    }
                    byte[] body =
                            """
                            {"jsonrpc":"2.0","id":%s,"result":%s}
                            """
                                    .formatted(request.get("id"), result)
                                    .getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                }
            });
            target.start();
            try {
                var address = new URI(
                        "http",
                        null,
                        loopback.getHostAddress(),
                        target.getAddress().getPort(),
                        "/mcp",
                        null,
                        null);
                harness.startCore(reconnectEnvironment("1"));
                URI collection = harness.management("/api/rhaf/v1/forwards");
                URI forward = harness.management(FORWARD);
                var request = registration(address);
                var created = harness.request("POST", collection, request, 201).path("data");
                Assertions.assertEquals(CoreHarness.json("false"), created.path("available"));
                Assertions.assertEquals(
                        "upstream discovery failed", created.path("message").asText());

                Assertions.assertTrue(
                        reconnectStarted.await(15, TimeUnit.SECONDS), "Core did not start the delayed reconnect");
                // The first reconnect failure must have been published before the next retry.
                Assertions.assertEquals(
                        2,
                        harness.coreLog()
                                .lines()
                                .filter(line -> line.contains("reconnect-probe")
                                        && line.contains("published forward with status message"))
                                .count());
                // This forward can only be probed in a later reconnect pass.
                harness.request(
                        "POST",
                        collection,
                        registration(barrier.address())
                                .put("name", "reconnect-barrier")
                                .put("namespaceBase", "reconnect-barrier"),
                        201);
                barrier.nextAttempt(); // Initial discovery.

                var refreshed = harness.request("PUT", forward, request).path("data");
                Assertions.assertEquals(created.path("address"), refreshed.path("address"));
                Assertions.assertEquals(created.path("conventionalNamespace"), refreshed.path("conventionalNamespace"));
                Assertions.assertEquals(created.path("registrationId"), refreshed.path("registrationId"));
                Assertions.assertEquals(CoreHarness.json("true"), refreshed.path("available"));
                Assertions.assertTrue(
                        refreshed.path("message").isMissingNode()
                                || refreshed.path("message").isNull(),
                        refreshed::toString);

                releaseFailure.countDown();
                failureResponseSent.get(5, TimeUnit.SECONDS);
                barrier.nextAttempt(); // The delayed failure has passed through publication.
                Assertions.assertEquals(
                        refreshed, harness.request("GET", forward, null).path("data"));

                var rawForward = harness.request("GET", harness.management("/api/v1/forwards/reconnect-probe"), null)
                        .path("data");
                // Wanaku versions with static forwards rebuild discovered inventory at startup.
                int expectedAttempts = rawForward.has("static") ? 5 : 4;
                Assertions.assertEquals(4, attempts.get(), "Unexpected discovery before reload");
                harness.restartCore(reconnectEnvironment("0"));
                Assertions.assertEquals(
                        refreshed, harness.request("GET", forward, null).path("data"));
                URI mcp = harness.mcp("/reconnect-all/mcp");
                harness.initialize(mcp);
                Assertions.assertEquals(Set.of("refreshed_tool"), harness.tools(mcp));
                Assertions.assertEquals(expectedAttempts, attempts.get(), "Unexpected discovery count after reload");
            } finally {
                releaseFailure.countDown();
                target.stop(0);
            }
        }
    }

    private HttpsServer httpsServer() throws Exception {
        Path store = tlsDirectory.resolve("fixture.p12");
        String password = "fixture-password";
        InetAddress loopback = InetAddress.getLoopbackAddress();
        Process keytool = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "keytool")
                                .toString(),
                        "-genkeypair",
                        "-alias",
                        "fixture",
                        "-keyalg",
                        "RSA",
                        "-dname",
                        "CN=localhost",
                        "-ext",
                        "SAN=IP:" + loopback.getHostAddress(),
                        "-validity",
                        "2",
                        "-storetype",
                        "PKCS12",
                        "-keystore",
                        store.toString(),
                        "-storepass",
                        password)
                .redirectErrorStream(true)
                .redirectOutput(tlsDirectory.resolve("keytool.log").toFile())
                .start();
        try {
            Assertions.assertTrue(keytool.waitFor(15, TimeUnit.SECONDS), "keytool did not finish");
            Assertions.assertEquals(0, keytool.exitValue(), () -> "See " + tlsDirectory.resolve("keytool.log"));
        } finally {
            keytool.destroyForcibly();
        }

        char[] storePassword = password.toCharArray();
        KeyStore keys = KeyStore.getInstance(store.toFile(), storePassword);
        String pem = Base64.getMimeEncoder(64, new byte[] {'\n'})
                .encodeToString(keys.getCertificate("fixture").getEncoded());
        Files.writeString(
                tlsDirectory.resolve("fixture.pem"),
                "-----BEGIN CERTIFICATE-----\n" + pem + "\n-----END CERTIFICATE-----\n");
        KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagers.init(keys, storePassword);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keyManagers.getKeyManagers(), null, null);
        HttpsServer server = HttpsServer.create(new InetSocketAddress(loopback, 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(context));
        return server;
    }

    private static String bindingConfig(URI address, String secretVariable) {
        return """
                bindings:
                  - id: discovery
                    forwardId: reconnect-probe
                    origin: %s
                    mechanism: {type: named_header, header: %s}
                    secretRefs: ['env:%s']
                    allowedPurposes: [discovery]
                """
                .formatted(address.getScheme() + "://" + address.getRawAuthority(), CREDENTIAL_HEADER, secretVariable);
    }

    private static void startCore(CoreHarness harness, FailingTarget target, String interval) throws Exception {
        harness.configureCore(
                """
                forwards:
                  - name: reconnect-probe
                    address: %s
                """
                        .formatted(target.address()));
        harness.startCore(reconnectEnvironment(interval));
    }

    private static Map<String, String> reconnectEnvironment(String interval) {
        return Map.of(
                "WANAKU_FORWARD_HEALTHCHECK_INTERVAL", interval,
                "RUST_LOG", "info,rmcp::transport::worker=debug,wanaku_server=debug",
                "NO_COLOR", "1");
    }

    private static ObjectNode registration(URI address) throws IOException {
        return (ObjectNode) CoreHarness.json(
                """
                {"name":"reconnect-probe","namespaceBase":"reconnect","address":"%s"}
                """
                        .formatted(address));
    }

    private static void assertUnavailable(CoreHarness harness) throws Exception {
        var available = harness.request("GET", harness.management("/api/v1/forwards/reconnect-probe"), null)
                .at("/data/available");
        Assertions.assertTrue(available.isBoolean());
        Assertions.assertFalse(available.asBoolean());
    }

    private static void assertDelay(long previous, long next, int seconds) {
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(next - previous);
        Assertions.assertTrue(
                elapsedMillis >= seconds * 1000L - 200 && elapsedMillis <= seconds * 1000L + 1500,
                () -> "Expected a retry delay near " + seconds + " seconds, got " + elapsedMillis + " ms");
    }

    private record Attempt(long time, String credential) {}

    private static final class FailingTarget implements AutoCloseable {
        private final HttpServer server;
        private final List<Integer> statuses;
        private final AtomicInteger requestIndex = new AtomicInteger();
        private final BlockingQueue<Attempt> attempts = new LinkedBlockingQueue<>();

        FailingTarget(Integer... statuses) throws IOException {
            this(HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0), statuses);
        }

        FailingTarget(HttpServer server, Integer... statuses) {
            this.statuses = List.of(statuses);
            this.server = server;
            server.createContext("/mcp", this::reject);
            server.start();
        }

        URI address() throws Exception {
            return new URI(
                    server instanceof HttpsServer ? "https" : "http",
                    null,
                    server.getAddress().getAddress().getHostAddress(),
                    server.getAddress().getPort(),
                    "/mcp",
                    null,
                    null);
        }

        Attempt nextAttempt() throws InterruptedException {
            Attempt attempt = attempts.poll(15, TimeUnit.SECONDS);
            Assertions.assertNotNull(attempt, "Core did not attempt forward discovery");
            return attempt;
        }

        void assertQuiet(int seconds) throws InterruptedException {
            Assertions.assertNull(attempts.poll(seconds, TimeUnit.SECONDS), "Core retried forward discovery");
        }

        private void reject(HttpExchange exchange) throws IOException {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                int status = statuses.get(Math.min(requestIndex.getAndIncrement(), statuses.size() - 1));
                if (status == 401) {
                    exchange.getResponseHeaders().set("WWW-Authenticate", "Bearer realm=\"fixture\"");
                } else if (status == 403) {
                    exchange.getResponseHeaders().set("WWW-Authenticate", "Bearer error=\"insufficient_scope\"");
                }
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                attempts.add(new Attempt(
                        System.nanoTime(), exchange.getRequestHeaders().getFirst(CREDENTIAL_HEADER)));
                exchange.sendResponseHeaders(status, -1);
            }
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
