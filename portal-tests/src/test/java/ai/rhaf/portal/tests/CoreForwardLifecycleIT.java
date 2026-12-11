package ai.rhaf.portal.tests;

import java.net.URI;
import java.util.HashSet;
import java.util.Set;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import static ai.rhaf.portal.tests.CoreHarness.json;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(150)
class CoreForwardLifecycleIT {

    private static final String COLLECTION = "/api/rhaf/v1/forwards";
    private static final String ITEM = COLLECTION + "/managed-fixture";
    private static final String ITEM_TEMPLATE = COLLECTION + "/{name}";

    @Test
    void failedReplacementPreservesRoutingAndSuccessfulReplacementSurvivesRestart() throws Exception {
        try (var harness = new CoreHarness("forward-replacement")) {
            URI originalFixture = harness.startFixture();
            URI replacementFixture = harness.startFixture();
            harness.request(
                    "POST",
                    replacementFixture.resolve("/control/config"),
                    json(
                            """
                         {"enabledTools":["read_state"],"latencyMillis":0,"failureMode":"none"}
                         """));
            harness.startCore();
            var contract = new CoreRouteContract(harness);

            ObjectNode original = forward(originalFixture.resolve("/mcp"), "initial");
            JsonNode created = contract.request("POST", COLLECTION, original, 201);
            assertPersisted(harness, original);
            assertRegistration(created, original, true);
            URI mcp = harness.mcp("/managed-all/mcp");
            harness.initialize(mcp);
            Set<String> originalTools = Set.of("read_state", "set_state");
            assertEquals(originalTools, harness.tools(mcp));

            ObjectNode replacement = forward(replacementFixture.resolve("/mcp"), "replacement");
            replacement.put("namespaceBase", "different");
            contract.request("POST", COLLECTION, replacement, 409);
            contract.request("PUT", ITEM, ITEM_TEMPLATE, replacement, 409);

            replacement.put("namespaceBase", "managed");
            contract.rejectInvalidBody(
                    "PUT", ITEM, ITEM_TEMPLATE, replacement.deepCopy().put("registrationId", "client-id"));
            contract.request("PUT", ITEM, ITEM_TEMPLATE, replacement.deepCopy().put("name", "other-forward"), 400);
            assertLifecycleReads(contract, created);
            assertPersisted(harness, original);

            ObjectNode unavailable = forward(originalFixture.resolve("/missing"), "failed");
            contract.request("PUT", ITEM, ITEM_TEMPLATE, unavailable, 502);
            assertPersisted(harness, original);
            assertLifecycleReads(contract, created);
            assertEquals(originalTools, harness.tools(mcp));

            JsonNode replaced = contract.request("PUT", ITEM, ITEM_TEMPLATE, replacement, 200);
            assertPersisted(harness, replacement);
            assertRegistration(replaced, replacement, true);
            assertEquals(created.path("registrationId"), replaced.path("registrationId"));
            assertEquals(Set.of("read_state"), harness.tools(mcp));

            harness.restartCore();
            assertLifecycleReads(contract, replaced);
            harness.initialize(mcp);
            assertEquals(Set.of("read_state"), harness.tools(mcp));
            JsonNode result = harness.call(mcp, "read_state", json("{\"target\":\"sample\"}"));
            assertFalse(result.path("isError").asBoolean(), result::toString);
            assertEquals(
                    0,
                    harness.request("GET", originalFixture.resolve("/control/state"), null)
                            .path("callCount")
                            .asInt(-1));
            assertEquals(
                    1,
                    harness.request("GET", replacementFixture.resolve("/control/state"), null)
                            .path("callCount")
                            .asInt(-1));
        }
    }

    @Test
    void unavailableCreateRetainsRegistrationAndRejectsClientRuntimeState() throws Exception {
        try (var harness = new CoreHarness("forward-unavailable")) {
            harness.startCore();
            var contract = new CoreRouteContract(harness);
            ObjectNode request = forward(harness.management("/missing"), "unavailable");
            contract.rejectInvalidBody(
                    "POST", COLLECTION, COLLECTION, request.deepCopy().put("available", true));
            contract.rejectInvalidBody(
                    "POST", COLLECTION, COLLECTION, request.deepCopy().put("registrationId", "client-id"));
            assertEquals(json("[]"), contract.request("GET", COLLECTION, null, 200));

            JsonNode created = contract.request("POST", COLLECTION, request, 201);
            assertPersisted(harness, request);
            assertRegistration(created, request, false);
            assertLifecycleReads(contract, created);

            harness.restartCore();
            assertLifecycleReads(contract, created);
        }
    }

    private static ObjectNode forward(URI address, String version) throws Exception {
        return (ObjectNode) json(
                """
                {"name":"managed-fixture","address":"%s","namespaceBase":"managed","labels":{"version":"%s"}}
                """
                        .formatted(address, version));
    }

    private static void assertRegistration(JsonNode registration, JsonNode request, boolean available) {
        assertEquals(request.path("name"), registration.path("name"), registration::toString);
        assertEquals(request.path("address"), registration.path("address"));
        assertEquals(request.path("labels"), registration.path("labels"));
        assertEquals("managed", registration.path("namespaceBase").asText());
        assertEquals("managed-all", registration.path("conventionalNamespace").asText());
        assertEquals(
                "managed-progressive", registration.path("progressiveNamespace").asText());
        assertEquals("active", registration.path("state").asText());
        assertTrue(
                registration.path("registrationId").isTextual()
                        && !registration.path("registrationId").asText().isBlank(),
                registration::toString);
        assertTrue(registration.path("available").isBoolean(), registration::toString);
        assertEquals(available, registration.path("available").asBoolean());
    }

    private static void assertPersisted(CoreHarness harness, JsonNode expected) throws Exception {
        JsonNode snapshot = harness.registrySnapshot();
        JsonNode forwards = snapshot.path("forwards");
        assertEquals(1, forwards.size(), forwards::toString);
        JsonNode forward = forwards.path(0);
        assertEquals(expected.path("name"), forward.path("name"));
        assertEquals(expected.path("address"), forward.path("address"));
        assertEquals(expected.at("/labels/version"), forward.at("/labels/version"));
        Set<String> namespaceNames = new HashSet<>();
        snapshot.path("namespaces")
                .forEach(namespace -> namespaceNames.add(namespace.path("name").asText()));
        assertTrue(namespaceNames.containsAll(Set.of("managed-all", "managed-progressive")), namespaceNames::toString);
    }

    private static void assertLifecycleReads(CoreRouteContract contract, JsonNode expected) throws Exception {
        assertEquals(expected, contract.request("GET", ITEM, ITEM_TEMPLATE, null, 200));
        assertEquals(json("[" + expected + "]"), contract.request("GET", COLLECTION, null, 200));
    }
}
