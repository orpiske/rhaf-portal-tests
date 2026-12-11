package ai.rhaf.portal.tests;

import java.util.Set;
import com.fasterxml.jackson.databind.JsonNode;

import static ai.rhaf.portal.tests.CoreHarness.json;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(150)
class CoreCatalogIT {

    private static final String CATALOG = "/api/rhaf/v1/catalog";
    private static final String FORWARDS = "/api/rhaf/v1/forwards";

    @Test
    void loadsCatalogWithoutRegisteringProductsAndRejectsInvalidCatalogAsAWhole() throws Exception {
        try (var harness = new CoreHarness("catalog-contract")) {
            var fixture = harness.startFixture();
            harness.startCore();
            var contract = new CoreRouteContract(harness);
            assertEquals(
                    json(
                            """
                    {"status":"absent","products":[],"message":null}
                    """),
                    contract.request("GET", CATALOG, null, 200));

            harness.configureCatalog(
                    """
                    products:
                      - id: fixture
                        displayName: Fixture
                        links:
                          - label: Documentation
                            url: https://docs.example.test/fixture
                    """);
            harness.restartCore();
            assertEquals(
                    json(
                            """
                    {"status":"loaded","message":null,"products":[
                      {"id":"fixture","displayName":"Fixture","links":[
                        {"label":"Documentation","url":"https://docs.example.test/fixture"}
                      ]}
                    ]}
                    """),
                    contract.request("GET", CATALOG, null, 200));
            assertEquals(json("[]"), contract.request("GET", FORWARDS, null, 200));

            harness.configureCatalog(
                    """
                    products:
                      - {id: valid, displayName: Valid}
                      - id: invalid
                        displayName: Invalid
                        links:
                          - label: Documentation
                            url: https://user:catalog-secret@example.test/
                    """);
            harness.restartCore();
            JsonNode invalid = contract.request("GET", CATALOG, null, 200);
            assertEquals("invalid", invalid.path("status").asText());
            assertEquals(json("[]"), invalid.path("products"));
            assertTrue(invalid.path("message").isTextual()
                    && !invalid.path("message").asText().isBlank());
            assertFalse(invalid.toString().contains("catalog-secret"));
            assertFalse(invalid.toString().contains("example.test"));

            contract.request(
                    "POST",
                    FORWARDS,
                    json(
                            """
                    {"name":"catalog-probe","namespaceBase":"catalog-probe","address":"%s"}
                    """
                                    .formatted(fixture.resolve("/mcp"))),
                    201);
            var mcp = harness.mcp("/catalog-probe-all/mcp");
            harness.initialize(mcp);
            assertEquals(Set.of("read_state", "set_state"), harness.tools(mcp));
        }
    }
}
