package ai.rhaf.portal.tests;

import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.openapitools.client.ApiClient;
import org.openapitools.client.ApiException;
import org.openapitools.client.ApiResponse;
import org.openapitools.client.api.CatalogApi;
import org.openapitools.client.api.LifecycleApi;
import org.openapitools.client.model.CatalogStatus;
import org.openapitools.client.model.ErrorResponse;
import org.openapitools.client.model.ForwardRequest;
import org.openapitools.client.model.LifecycleState;
import org.openapitools.client.model.ResponseForward;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Timeout(90)
class CoreGeneratedClientIT {

    @Test
    void generatedOperationsDecodeLiveSuccessAndErrorEnvelopes() throws Exception {
        try (var harness = new CoreHarness("generated-client");
                HttpClient httpClient = HttpClient.newBuilder()
                        .proxy(ProxySelector.of(null))
                        .connectTimeout(Duration.ofSeconds(2))
                        .build()) {
            var fixture = harness.startFixture();
            harness.startCore();
            var client = new ApiClient() {
                @Override
                public HttpClient getHttpClient() {
                    return httpClient;
                }
            };
            client.updateBaseUri(harness.management("").toString());
            client.setReadTimeout(Duration.ofSeconds(15));
            var lifecycle = new LifecycleApi(client);
            var catalog = new CatalogApi(client).readCatalog();
            assertNull(catalog.getError());
            assertEquals(CatalogStatus.ABSENT, catalog.getData().getStatus());
            assertEquals(List.of(), catalog.getData().getProducts());

            String name = "generated-client";
            ApiException missing = assertThrows(ApiException.class, () -> lifecycle.readForward(name));
            assertEquals(404, missing.getCode());
            ErrorResponse error = client.getObjectMapper().readValue(missing.getResponseBody(), ErrorResponse.class);
            assertNull(error.getData());
            assertNotNull(error.getError());
            assertFalse(error.getError().isBlank());

            var request = new ForwardRequest().name(name).namespaceBase(name).address(fixture.resolve("/mcp"));
            ApiResponse<ResponseForward> creation = lifecycle.createForwardWithHttpInfo(request);
            assertEquals(201, creation.getStatusCode());
            assertNull(creation.getData().getError());
            var created = creation.getData().getData();
            assertEquals(name, created.getName());
            assertEquals(LifecycleState.ACTIVE, created.getState());
            assertEquals(Boolean.TRUE, created.getAvailable());
            assertNotNull(created.getRegistrationId());
            assertFalse(created.getRegistrationId().isBlank());
            assertEquals(created, lifecycle.readForward(name).getData());
            assertEquals(List.of(created), lifecycle.listForwards().getData());

            request.putLabelsItem("version", "replacement");
            var replaced = lifecycle.replaceForward(name, request).getData();
            assertEquals(request.getLabels(), replaced.getLabels());
            assertEquals(created.getRegistrationId(), replaced.getRegistrationId());

            var deletion = lifecycle.deleteForwardWithHttpInfo(name);
            assertEquals(200, deletion.getStatusCode());
            assertEquals(LifecycleState.DELETED, deletion.getData().getData().getState());
            assertEquals(
                    created.getRegistrationId(), deletion.getData().getData().getRegistrationId());
        }
    }
}
