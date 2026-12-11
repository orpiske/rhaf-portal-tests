package ai.rhaf.portal.tests;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import static ai.rhaf.portal.tests.CoreHarness.json;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(150)
class CoreForwardDeletionIT {

    private static final String COLLECTION = "/api/rhaf/v1/forwards";
    private static final String ITEM = COLLECTION + "/cleanup-fixture";
    private static final String ITEM_TEMPLATE = COLLECTION + "/{name}";
    private static final String RAW_COLLECTION = "/api/v1/forwards";
    private static final String RAW_ITEM = RAW_COLLECTION + "/cleanup-fixture";

    @Test
    void retainsReservationDuringCleanupAndAssignsNewIdentityAfterDurableDeletion() throws Exception {
        try (var harness = new CoreHarness("deletion-contract")) {
            Path failureSwitch = harness.evidencePath("fail-final-save");
            Map<String, String> persistenceFault = Map.of(
                    "LD_PRELOAD", compilePersistenceFault(harness).toString(),
                    "RHAF_TEST_FAIL_FINAL_SAVE", failureSwitch.toString());
            var address = harness.startFixture().resolve("/mcp");
            harness.startCore();
            var contract = new CoreRouteContract(harness);
            ObjectNode request = (ObjectNode) json(
                    """
                    {"name":"cleanup-fixture","namespaceBase":"cleanup","address":"%s","labels":{"scenario":"delete"}}
                    """
                            .formatted(address));
            JsonNode created = contract.request("POST", COLLECTION, request, 201);
            JsonNode identity = created.path("registrationId");
            assertTrue(identity.isTextual() && !identity.asText().isBlank());
            assertRawReads(harness, created);

            // An unrelated tool prevents removal of the conventional namespace.
            harness.stopCore();
            JsonNode snapshot = harness.registrySnapshot();
            ((ArrayNode) snapshot.path("tools"))
                    .add(json(
                            """
                    {"name":"cleanup-blocker","description":"Cleanup fixture","type":"mcp-forward",
                     "uri":"%s","inputSchema":{},"namespace":"cleanup-all"}
                    """
                                    .formatted(address)));
            harness.seedStoppedRegistry(snapshot);
            harness.startCore();

            JsonNode pending = contract.request("DELETE", ITEM, ITEM_TEMPLATE, null, 202);
            assertEquals("deleting", pending.path("state").asText());
            assertEquals(identity, pending.path("registrationId"));
            assertPendingReads(contract, request, identity);
            assertEquals(
                    "deleting",
                    contract.request("DELETE", ITEM, ITEM_TEMPLATE, null, 202)
                            .path("state")
                            .asText());

            harness.restartCore(persistenceFault);
            assertPendingReads(contract, request, identity);
            harness.request("DELETE", harness.management("/api/v1/tools/cleanup-blocker?namespace=cleanup-all"), null);

            assertFinalWriteFailure(harness, contract, failureSwitch, request, identity);

            JsonNode deleted = contract.request("DELETE", ITEM, ITEM_TEMPLATE, null, 200);
            assertEquals("deleted", deleted.path("state").asText());
            assertEquals(identity, deleted.path("registrationId"));
            assertTrue(deleted.path("available").isNull());
            assertCleanupRemoved(harness.registrySnapshot());

            contract.request("GET", ITEM, ITEM_TEMPLATE, null, 404);
            contract.request("DELETE", ITEM, ITEM_TEMPLATE, null, 404);
            assertEquals(json("[]"), contract.request("GET", COLLECTION, null, 200));
            assertEquals(
                    json("[]"),
                    harness.request("GET", harness.management(RAW_COLLECTION), null)
                            .path("data"));
            JsonNode rawMissing = harness.request("GET", harness.management(RAW_ITEM), null, 404);
            assertTrue(rawMissing.path("data").isNull(), rawMissing::toString);
            assertTrue(
                    rawMissing.path("error").isTextual()
                            && !rawMissing.path("error").asText().isBlank(),
                    rawMissing::toString);

            harness.restartCore();
            contract.request("GET", ITEM, ITEM_TEMPLATE, null, 404);
            JsonNode recreated = contract.request("POST", COLLECTION, request, 201);
            assertEquals("active", recreated.path("state").asText());
            JsonNode newIdentity = recreated.path("registrationId");
            assertTrue(newIdentity.isTextual() && !newIdentity.asText().isBlank());
            assertFalse(identity.equals(newIdentity), "Recreation must assign a new registration ID");
        }
    }

    private static void assertFinalWriteFailure(
            CoreHarness harness, CoreRouteContract contract, Path failureSwitch, ObjectNode request, JsonNode identity)
            throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Files.createFile(failureSwitch);
            var deletion = executor.submit(() -> contract.request("DELETE", ITEM, ITEM_TEMPLATE, null, 500));
            try {
                long deadline = System.nanoTime() + Duration.ofSeconds(8).toNanos();
                while (Files.size(failureSwitch) == 0 && !deletion.isDone() && System.nanoTime() < deadline) {
                    Thread.sleep(10);
                }
                assertTrue(Files.size(failureSwitch) > 0, "Core did not attempt the final registry write");
                assertFalse(deletion.isDone(), "Core responded before the final registry write finished");
                assertCleanupRemoved(json(Files.readString(harness.evidencePath("data/registry.json.tmp"))));
                JsonNode persisted = harness.registrySnapshot();
                assertTrue(
                        persisted
                                .path("namespaces")
                                .valueStream()
                                .anyMatch(namespace -> "cleanup-all"
                                                .equals(namespace.path("name").asText())
                                        && "deleting"
                                                .equals(namespace
                                                        .at("/labels/rhaf.lifecycle~1state")
                                                        .asText())),
                        persisted::toString);
                assertPendingReads(contract, request, identity);
                assertEquals(
                        "deleting",
                        contract.request("DELETE", ITEM, ITEM_TEMPLATE, null, 202)
                                .path("state")
                                .asText());
                harness.request(
                        "POST",
                        harness.management("/api/v1/namespaces"),
                        json("""
                        {"name":"cleanup-all"}
                        """),
                        409);
            } finally {
                Files.delete(failureSwitch);
            }
            deletion.get(15, TimeUnit.SECONDS);
        }
        assertPendingReads(contract, request, identity);
    }

    private static Path compilePersistenceFault(CoreHarness harness) throws Exception {
        Path library = harness.evidencePath("fail-final-registry-save.so");
        Process compiler = new ProcessBuilder(
                        "cc",
                        "-shared",
                        "-fPIC",
                        "-Wall",
                        "-Wextra",
                        "-Werror",
                        "src/test/c/fail-final-registry-save.c",
                        "-o",
                        library.toString(),
                        "-ldl")
                .inheritIO()
                .start();
        try {
            assertEquals(0, compiler.waitFor(), "Could not compile the registry persistence fault");
        } finally {
            if (compiler.isAlive()) {
                compiler.destroyForcibly();
            }
        }
        return library;
    }

    private static void assertCleanupRemoved(JsonNode snapshot) throws Exception {
        assertEquals(json("[]"), snapshot.path("forwards"));
        assertTrue(snapshot.path("namespaces").isArray(), snapshot::toString);
        for (JsonNode namespace : snapshot.path("namespaces")) {
            String name = namespace.path("name").asText();
            assertFalse("cleanup-all".equals(name) || "cleanup-progressive".equals(name), namespace::toString);
        }
    }

    private static void assertPendingReads(CoreRouteContract contract, ObjectNode request, JsonNode identity)
            throws Exception {
        JsonNode pending = contract.request("GET", ITEM, ITEM_TEMPLATE, null, 200);
        assertEquals("deleting", pending.path("state").asText());
        assertEquals(identity, pending.path("registrationId"));
        assertEquals(json("[" + pending + "]"), contract.request("GET", COLLECTION, null, 200));
        contract.request("POST", COLLECTION, request.deepCopy().put("name", "other-forward"), 409);
    }

    private static void assertRawReads(CoreHarness harness, JsonNode created) throws Exception {
        JsonNode document = harness.request("GET", harness.management("/openapi.json"), null);
        assertFalse(document.path("paths").has(COLLECTION));
        JsonNode item = rawRead(harness, document, RAW_ITEM, RAW_COLLECTION + "/{name}");
        JsonNode list = rawRead(harness, document, RAW_COLLECTION, RAW_COLLECTION);
        assertEquals(json("[" + item + "]"), list);
        assertEquals(created.path("name"), item.path("name"));
        assertEquals(created.path("address"), item.path("address"));
        assertEquals(created.path("conventionalNamespace"), item.path("namespace"));
        assertEquals(created.path("available"), item.path("available"));
    }

    private static JsonNode rawRead(CoreHarness harness, JsonNode document, String path, String template)
            throws Exception {
        JsonNode envelope = harness.request("GET", harness.management(path), null);
        assertTrue(envelope.path("error").isNull(), envelope::toString);
        // Wanaku documents the payload schema, while its handler wraps it in data/error.
        CoreRouteContract.validate(
                document,
                CoreRouteContract.operation(document, "GET", template).at("/responses/200"),
                envelope.path("data"),
                "GET " + template + " data");
        return envelope.path("data");
    }
}
