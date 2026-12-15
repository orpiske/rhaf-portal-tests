package ai.rhaf.portal.tests;

import java.net.URI;
import java.util.Set;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import static ai.rhaf.portal.tests.CoreHarness.json;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(90)
class CoreProgressiveNamespacesIT {

    @Test
    void invokesJolokiaThroughBothNamespaces() throws Exception {
        try (var harness = new CoreHarness("progressive-jolokia")) {
            URI fixture = harness.startJolokiaFixture();
            harness.startCore();
            register(harness, fixture, "jolokia");

            URI all = harness.mcp("/jolokia-all/mcp");
            URI progressive = harness.mcp("/jolokia-progressive/mcp");
            assertCatalogs(
                    harness,
                    all,
                    progressive,
                    Set.of(
                            "listMBeans",
                            "listMBeanAttributes",
                            "readMBeanAttribute",
                            "writeMBeanAttribute",
                            "listMBeanOperations",
                            "executeMBeanOperation"));

            JsonNode result = assertEquivalentCall(harness, all, progressive, "listMBeans", json("{}"));
            String route = "";
            for (JsonNode item : result.path("content")) {
                String name = item.path("text").asText();
                if (name.startsWith("org.apache.camel:") && name.contains("type=routes,")) {
                    route = name;
                    break;
                }
            }
            assertFalse(route.isEmpty(), result::toString);
            ObjectNode read = (ObjectNode) json("{}");
            read.put("mbean", route).put("attribute", "State");
            JsonNode state = assertEquivalentCall(harness, all, progressive, "readMBeanAttribute", read);
            assertEquals("Started", state.at("/content/0/text").asText(), state::toString);
        }
    }

    @Test
    void discoversAndInvokesTypedToolsAndPreservesFixtureErrors() throws Exception {
        try (var harness = new CoreHarness("progressive-typed-tools")) {
            URI fixture = harness.startFixture();
            harness.startCore();
            register(harness, fixture.resolve("/mcp"), "controlled");

            URI all = harness.mcp("/controlled-all/mcp");
            URI progressive = harness.mcp("/controlled-progressive/mcp");
            assertCatalogs(harness, all, progressive, Set.of("read_state", "set_state"));

            JsonNode search = harness.call(
                            progressive,
                            "search",
                            json(
                                    """
                    {"query":"STATE","limit":1,"offset":1}
                    """))
                    .path("structuredContent");
            assertEquals(2, search.path("total").asInt(-1), search::toString);
            assertEquals(1, search.path("tools").size(), search::toString);
            assertEquals("set_state", search.at("/tools/0/name").asText(), search::toString);
            assertFalse(search.path("hasMore").asBoolean(true), search::toString);

            JsonNode description = harness.call(
                            progressive,
                            "describe",
                            json("""
                    {"name":"set_state"}
                    """))
                    .path("structuredContent");
            assertEquals("set_state", description.path("name").asText(), description::toString);
            assertEquals(
                    "integer",
                    description.at("/inputSchema/properties/value/type").asText());
            assertEquals(
                    "boolean",
                    description.at("/inputSchema/properties/enabled/type").asText());
            assertEquals(
                    "object",
                    description.at("/inputSchema/properties/metadata/type").asText());

            JsonNode write = json(
                    """
                    {"target":"sample","value":-17,"enabled":false,
                     "metadata":{"tags":["jolokia",true,3],"nested":{"present":null}}}
                    """);
            JsonNode written = assertEquivalentCall(harness, all, progressive, "set_state", write);
            assertEquals(write.path("value"), written.at("/structuredContent/state/value"));
            assertEquals(write.path("enabled"), written.at("/structuredContent/state/enabled"));
            assertEquals(write.path("metadata"), written.at("/structuredContent/state/metadata"));

            JsonNode read = json("""
                    {"target":"sample"}
                    """);
            JsonNode readResult = assertEquivalentCall(harness, all, progressive, "read_state", read);
            assertEquals(normalizeFixtureResult(written), normalizeFixtureResult(readResult));
            JsonNode snapshot = harness.request("GET", fixture.resolve("/control/state"), null);
            assertEquals(4, snapshot.path("callCount").asInt(-1), snapshot::toString);
            assertEquals(write, snapshot.at("/observations/0/arguments"));
            assertEquals(write, snapshot.at("/observations/1/arguments"));
            assertEquals(read, snapshot.at("/observations/2/arguments"));
            assertEquals(read, snapshot.at("/observations/3/arguments"));

            harness.request(
                    "POST",
                    fixture.resolve("/control/config"),
                    json(
                            """
                    {"enabledTools":["read_state","set_state"],"latencyMillis":0,"failureMode":"before"}
                    """));
            JsonNode directError = harness.call(all, "set_state", write);
            assertTrue(directError.path("isError").asBoolean(), directError::toString);
            assertEquals(directError, invoke(harness, progressive, "set_state", write));
            JsonNode afterFailure = harness.request("GET", fixture.resolve("/control/state"), null);
            assertEquals(6, afterFailure.path("callCount").asInt(-1), afterFailure::toString);
            assertEquals(
                    "failure_before", afterFailure.at("/observations/4/outcome").asText());
            assertEquals(
                    "failure_before", afterFailure.at("/observations/5/outcome").asText());
            assertEquals(snapshot.path("effects"), afterFailure.path("effects"));
        }
    }

    private static void register(CoreHarness harness, URI fixture, String namespaceBase) throws Exception {
        JsonNode registration = harness.request(
                "POST",
                harness.management("/api/rhaf/v1/forwards"),
                json("""
                {"name":"%s-fixture","namespaceBase":"%s","address":"%s"}
                """
                        .formatted(namespaceBase, namespaceBase, fixture)),
                201);
        assertEquals("active", registration.at("/data/state").asText(), registration::toString);
        assertEquals(
                namespaceBase + "-all",
                registration.at("/data/conventionalNamespace").asText());
        assertEquals(
                namespaceBase + "-progressive",
                registration.at("/data/progressiveNamespace").asText());
    }

    private static void assertCatalogs(CoreHarness harness, URI all, URI progressive, Set<String> expected)
            throws Exception {
        harness.initialize(all);
        harness.initialize(progressive);
        assertEquals(expected, harness.tools(all));
        assertEquals(Set.of("search", "describe", "invoke"), harness.tools(progressive));
    }

    private static JsonNode assertEquivalentCall(
            CoreHarness harness, URI all, URI progressive, String tool, JsonNode arguments) throws Exception {
        JsonNode direct = harness.call(all, tool, arguments);
        assertFalse(direct.path("isError").asBoolean(), direct::toString);
        assertEquals(
                normalizeFixtureResult(direct), normalizeFixtureResult(invoke(harness, progressive, tool, arguments)));
        return direct;
    }

    private static JsonNode normalizeFixtureResult(JsonNode result) throws Exception {
        if (!result.has("structuredContent")) {
            return result;
        }
        // The controlled fixture also serializes its structured payload as JSON text.
        // Compare the JSON value so nested object key order can differ.
        JsonNode copy = result.deepCopy();
        ObjectNode content = (ObjectNode) copy.at("/content/0");
        content.set("text", json(content.path("text").asText()));
        return copy;
    }

    private static JsonNode invoke(CoreHarness harness, URI progressive, String tool, JsonNode arguments)
            throws Exception {
        ObjectNode invocation = (ObjectNode) json("{}");
        invocation.put("name", tool).set("arguments", arguments);
        return harness.call(progressive, "invoke", invocation);
    }
}
