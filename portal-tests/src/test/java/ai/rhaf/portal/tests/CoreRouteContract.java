package ai.rhaf.portal.tests;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;

import static ai.rhaf.portal.tests.CoreHarness.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CoreRouteContract {

    private static final JsonSchemaFactory SCHEMAS = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);

    private final CoreHarness harness;
    private final JsonNode document;

    CoreRouteContract(CoreHarness harness) throws Exception {
        this.harness = harness;
        String snapshot = System.getProperty("core.openapi");
        assertTrue(snapshot != null && !snapshot.isBlank(), "Set -Dcore.openapi to Core's generated OpenAPI snapshot");
        document = harness.request("GET", harness.management("/api/rhaf/v1/openapi.json"), null);
        assertEquals(
                json(Files.readString(Path.of(snapshot))), document, "Served RHAF OpenAPI differs from the snapshot");
        assertTrue(document.path("openapi").asText().startsWith("3.1."), "Expected OpenAPI 3.1");
        assertFalse(document.path("paths").has("/api/v1/forwards"));
        assertEquals(json("true"), document.at("/components/schemas/Forward/properties/registrationId/readOnly"));
    }

    JsonNode request(String method, String path, JsonNode body, int status) throws Exception {
        return request(method, path, path, body, status);
    }

    JsonNode request(String method, String path, String template, JsonNode body, int status) throws Exception {
        return request(method, path, template, body, status, true);
    }

    void rejectInvalidBody(String method, String path, String template, JsonNode body) throws Exception {
        request(method, path, template, body, 400, false);
    }

    private JsonNode request(String method, String path, String template, JsonNode body, int status, boolean validBody)
            throws Exception {
        JsonNode operation = operation(document, method, template);
        if (body != null) {
            String context = method + " " + template + " request";
            var errors = validationErrors(document, operation.path("requestBody"), body, context);
            assertEquals(validBody, errors.isEmpty(), () -> context + ": " + errors + " in " + body);
        }
        JsonNode response = harness.request(method, harness.management(path), body, status);
        validate(
                document,
                operation.path("responses").path(Integer.toString(status)),
                response,
                method + " " + template + " HTTP " + status);
        if (status >= 400) {
            assertTrue(response.path("data").isNull(), response::toString);
            assertTrue(
                    response.path("error").isTextual()
                            && !response.path("error").asText().isBlank(),
                    response::toString);
        } else {
            assertTrue(response.path("error").isNull(), response::toString);
        }
        return response.path("data");
    }

    static JsonNode operation(JsonNode document, String method, String template) {
        JsonNode operation = document.path("paths").path(template).path(method.toLowerCase(Locale.ROOT));
        assertTrue(operation.isObject(), () -> "Missing OpenAPI operation " + method + " " + template);
        return operation;
    }

    static void validate(JsonNode document, JsonNode mediaOwner, JsonNode body, String context) {
        var errors = validationErrors(document, mediaOwner, body, context);
        assertTrue(errors.isEmpty(), () -> context + ": " + errors + " in " + body);
    }

    private static Set<ValidationMessage> validationErrors(
            JsonNode document, JsonNode mediaOwner, JsonNode body, String context) {
        JsonNode schema = mediaOwner.at("/content/application~1json/schema");
        assertTrue(schema.isObject(), () -> "Missing JSON schema for " + context);
        ObjectNode root = (ObjectNode) schema.deepCopy();
        root.set("components", document.path("components"));
        return SCHEMAS.getSchema(root).validate(body);
    }
}
