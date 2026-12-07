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

package org.onap.so.adapters.requestsdb.soap;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;
import org.onap.so.adapters.requestsdb.RequestsAdapterBase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;
import org.xmlunit.builder.DiffBuilder;
import org.xmlunit.diff.Diff;

public class RequestsDbWsdlContractTest extends RequestsAdapterBase {

    private static final String WSDL = "wsdl/RequestsDbAdapter.wsdl";
    private static final String ADDRESS_PLACEHOLDER = "REQUESTS_DB_ADAPTER_ADDRESS";

    @LocalServerPort
    private int port;

    @Value("${so.auth.username}")
    private String username;

    @Value("${so.auth.password}")
    private String password;

    @Test
    public void servesTheWsdlWithTheRequestAddress() throws IOException {
        String address = "http://localhost:" + port + "/services/RequestsDbAdapter";
        ResponseEntity<String> response =
                new TestRestTemplate(username, password).getForEntity(address + "?wsdl", String.class);

        String recorded = recorded();
        if (recorded == null) {
            Path out = Paths.get("target/soap-contract/RequestsDbAdapter.wsdl");
            Files.createDirectories(out.getParent());
            Files.writeString(out, response.getBody().replace(address, ADDRESS_PLACEHOLDER));
            fail("No recorded WSDL; wrote " + out + ". Review it and copy it to src/main/resources/" + WSDL);
        }
        assertEquals(200, response.getStatusCode().value());
        Diff diff = DiffBuilder.compare(recorded.replace(ADDRESS_PLACEHOLDER, address)).withTest(response.getBody())
                .ignoreWhitespace().ignoreComments().checkForSimilar().build();
        assertFalse(diff.toString(), diff.hasDifferences());
    }

    @Test
    public void noOpenApiDocumentIsServed() {
        ResponseEntity<String> response = new TestRestTemplate(username, password)
                .getForEntity("http://localhost:" + port + "/services/openapi.json", String.class);

        assertEquals(404, response.getStatusCode().value());
    }

    private static String recorded() throws IOException {
        try (InputStream in = RequestsDbWsdlContractTest.class.getClassLoader().getResourceAsStream(WSDL)) {
            return in == null ? null : new String(in.readAllBytes(), UTF_8);
        }
    }
}
