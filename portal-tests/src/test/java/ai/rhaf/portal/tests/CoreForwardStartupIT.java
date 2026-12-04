package ai.rhaf.portal.tests;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.fasterxml.jackson.databind.node.BooleanNode;

import static ai.rhaf.portal.tests.CoreHarness.json;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Timeout(150)
class CoreForwardStartupIT {

    private static final Map<String, String> STARTUP_ONLY = Map.of("WANAKU_FORWARD_HEALTHCHECK_INTERVAL", "0");
    private static final String FORWARDS = "/api/v1/forwards";

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void startupRediscoversCurrentToolsAndPreservesDisabledCapabilities(boolean configured) throws Exception {
        try (var harness = new CoreHarness("forward-startup-" + configured)) {
            URI fixture = harness.startFixture();
            URI address = fixture.resolve("/mcp");
            if (configured) {
                harness.configureCore(configuredForward(address, "startup"));
            }
            harness.startCore(STARTUP_ONLY);
            if (!configured) {
                registerForward(harness, address);
            }

            URI mcp = harness.mcp("/startup/mcp");
            harness.initialize(mcp);
            assertEquals(Set.of("read_state", "set_state"), harness.tools(mcp));
            String tool = "/api/v1/tools/read_state";
            List<String> disabledCapabilities =
                    List.of(tool, "/api/v1/resources/fixture_resource", "/api/v1/prompts/fixture_prompt");
            for (String capability : disabledCapabilities) {
                harness.request("PUT", harness.management(capability + "/disable?namespace=startup"), null);
            }
            assertEquals(Set.of("set_state"), harness.tools(mcp));

            // Remove the enabled tool upstream while keeping the disabled tool discoverable.
            harness.request(
                    "POST",
                    fixture.resolve("/control/config"),
                    json(
                            """
                         {"enabledTools":["read_state"],"latencyMillis":0,"failureMode":"none"}
                         """));
            harness.restartCore(STARTUP_ONLY);

            var forward = harness.request("GET", harness.management(FORWARDS + "/startup-fixture"), null);
            assertEquals(json("true"), forward.at("/data/available"), forward::toString);
            assertEquals(BooleanNode.valueOf(configured), forward.at("/data/static"), forward::toString);
            for (String capability : disabledCapabilities) {
                var disabled = harness.request("GET", harness.management(capability + "?namespace=startup"), null);
                assertEquals(json("false"), disabled.at("/data/enabled"), disabled::toString);
            }
            harness.request("GET", harness.management("/api/v1/tools/set_state?namespace=startup"), null, 404);
            harness.initialize(mcp);
            assertEquals(Set.of(), harness.tools(mcp));

            harness.request("PUT", harness.management(tool + "/enable?namespace=startup"), null);
            assertEquals(Set.of("read_state"), harness.tools(mcp));
        }
    }

    @Test
    void configuredForwardReplacesRetainedAddressWithoutCarryingDisabledStateToNewNamespace() throws Exception {
        try (var harness = new CoreHarness("forward-configured-override")) {
            URI original = harness.startFixture().resolve("/mcp");
            URI replacement = harness.startFixture().resolve("/mcp");
            harness.startCore(STARTUP_ONLY);
            registerForward(harness, original);
            harness.request("PUT", harness.management("/api/v1/tools/read_state/disable?namespace=startup"), null);

            harness.configureCore(configuredForward(replacement, "replacement"));
            harness.restartCore(STARTUP_ONLY);

            var forward = harness.request("GET", harness.management(FORWARDS + "/startup-fixture"), null);
            assertEquals(replacement.toString(), forward.at("/data/address").asText(), forward::toString);
            assertEquals("replacement", forward.at("/data/namespace").asText(), forward::toString);
            harness.request("GET", harness.management("/api/v1/tools/read_state?namespace=startup"), null, 404);
            URI mcp = harness.mcp("/replacement/mcp");
            harness.initialize(mcp);
            assertEquals(Set.of("read_state", "set_state"), harness.tools(mcp));
        }
    }

    private static String configuredForward(URI address, String namespace) {
        return """
               forwards:
                 - name: startup-fixture
                   address: %s
                   namespace: %s
               """
                .formatted(address, namespace);
    }

    private static void registerForward(CoreHarness harness, URI address) throws Exception {
        harness.request(
                "POST",
                harness.management(FORWARDS),
                json(
                        """
                     {"name":"startup-fixture","address":"%s","namespace":"startup"}
                     """
                                .formatted(address)));
    }
}
