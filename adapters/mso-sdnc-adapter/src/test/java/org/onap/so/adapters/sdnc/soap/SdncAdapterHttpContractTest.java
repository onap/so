/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG
 * ================================================================================
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.adapters.sdnc.soap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.onap.so.adapters.sdnc.soap.SdncAdapterSoapContractTest.assertSimilar;
import static org.onap.so.adapters.sdnc.soap.SdncAdapterSoapContractTest.recordedOrWrite;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.onap.so.adapters.sdnc.BaseTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Pins what the sdnc-adapter serves besides SOAP calls: the WSDL, the SNIRO notification REST endpoint and its OpenAPI
 * document, and the authentication in front of both servlets.
 */
public class SdncAdapterHttpContractTest extends BaseTest {

    @LocalServerPort
    private int port;

    @Test
    public void servesTheWsdlWithTheRequestAddress() throws Exception {
        ResponseEntity<String> response =
                exchange(restTemplate, HttpMethod.GET, "/adapters/SDNCAdapter?wsdl", null, null);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(MediaType.TEXT_XML, withoutParameters(response));
        String wsdl = response.getBody().replace("http://localhost:" + port + "/", "http://localhost:PORT/");
        assertSimilar(recordedOrWrite("SDNCAdapter.wsdl", wsdl), wsdl);
    }

    @Test
    public void getWithoutWsdlReturnsAnEmptyEnvelope() {
        ResponseEntity<String> response = exchange(restTemplate, HttpMethod.GET, "/adapters/SDNCAdapter", null, null);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(MediaType.TEXT_XML, withoutParameters(response));
        assertSimilar("<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body/>"
                + "</soap:Envelope>", response.getBody());
    }

    @Test
    public void sniroNotificationIsAcceptedWithAnyContentType() {
        for (String type : new String[] {MediaType.TEXT_PLAIN_VALUE, MediaType.APPLICATION_JSON_VALUE, null}) {
            ResponseEntity<String> response = exchange(restTemplate, HttpMethod.POST,
                    "/adapters/rest/SDNCNotify/SNIROResponse/corr-1", type == null ? null : "{\"a\":1}", type);

            assertEquals(String.valueOf(type), 204, response.getStatusCode().value());
            assertNull(response.getBody());
        }
    }

    @Test
    public void unknownRestRequestsAreRejected() {
        assertEquals(405,
                exchange(restTemplate, HttpMethod.GET, "/adapters/rest/SDNCNotify/SNIROResponse/corr-1", null, null)
                        .getStatusCode().value());
        assertEquals(404,
                exchange(restTemplate, HttpMethod.POST, "/adapters/rest/Unknown", "x", MediaType.TEXT_PLAIN_VALUE)
                        .getStatusCode().value());
    }

    @Test
    public void servesTheOpenApiDocument() throws Exception {
        ResponseEntity<String> response =
                exchange(restTemplate, HttpMethod.GET, "/adapters/rest/openapi.json", null, null);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(MediaType.APPLICATION_JSON, withoutParameters(response));
        JsonNode document = new ObjectMapper().readTree(response.getBody());
        assertEquals("SO Orchestration Application", document.at("/info/title").asText());
        assertEquals("1.0.0", document.at("/info/version").asText());
        assertEquals("/adapters/rest", document.at("/servers/0/url").asText());
        List<String> paths = new ArrayList<>();
        document.get("paths").fieldNames().forEachRemaining(paths::add);
        assertEquals(List.of("/SDNCNotify/SNIROResponse/{correlator}"), paths);
        JsonNode post = document.at("/paths/~1SDNCNotify~1SNIROResponse~1{correlator}/post");
        assertEquals("correlator", post.at("/parameters/0/name").asText());
        assertEquals("path", post.at("/parameters/0/in").asText());
        assertEquals("string", post.at("/requestBody/content/*~1*/schema/type").asText());
    }

    @Test
    public void bothServletsRequireCredentials() {
        TestRestTemplate anonymous = new TestRestTemplate();
        assertEquals(401, exchange(anonymous, HttpMethod.POST, "/adapters/SDNCAdapter", "<x/>", "application/soap+xml")
                .getStatusCode().value());
        assertEquals(401, exchange(anonymous, HttpMethod.POST, "/adapters/rest/SDNCNotify/SNIROResponse/corr-1", "x",
                MediaType.TEXT_PLAIN_VALUE).getStatusCode().value());
        assertEquals(401,
                exchange(anonymous, HttpMethod.GET, "/adapters/SDNCAdapter?wsdl", null, null).getStatusCode().value());
    }

    private ResponseEntity<String> exchange(TestRestTemplate template, HttpMethod method, String path, String body,
            String type) {
        HttpHeaders headers = new HttpHeaders();
        if (type != null) {
            headers.set(HttpHeaders.CONTENT_TYPE, type);
        }
        return template.exchange("http://localhost:" + port + path, method, new HttpEntity<>(body, headers),
                String.class);
    }

    private static MediaType withoutParameters(ResponseEntity<?> response) {
        MediaType type = response.getHeaders().getContentType();
        return type == null ? null : new MediaType(type.getType(), type.getSubtype());
    }
}
