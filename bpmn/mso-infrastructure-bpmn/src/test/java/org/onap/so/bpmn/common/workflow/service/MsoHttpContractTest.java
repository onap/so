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

package org.onap.so.bpmn.common.workflow.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Pins what bpmn-infra serves under /mso besides the recorded calls: the callback WSDL, the OpenAPI document (its info,
 * servers and paths when it is served, otherwise the error), the health endpoint, and the authentication in front of
 * /mso.
 */
public class MsoHttpContractTest extends MsoContractTestSupport {

    private static final String CALLBACK = "/mso/SDNCAdapterCallbackService";

    @Test
    public void servesTheCallbackWsdlWithTheRequestAddress() throws Exception {
        assertRecordedXml("SDNCAdapterCallbackService.wsdl.response.xml", CALLBACK + "?wsdl");
    }

    @Test
    public void servesThePortTypeWsdlTheCallbackWsdlImports() throws Exception {
        assertRecordedXml("SDNCCallbackAdapterPortType.wsdl.response.xml",
                CALLBACK + "?wsdl=SDNCCallbackAdapterPortType.wsdl");
    }

    @Test
    public void getWithoutWsdlMatchesRecordedResponse() throws Exception {
        assertRecordedXml("SDNCAdapterCallbackService.get.response.xml", CALLBACK);
    }

    private void assertRecordedXml(String file, String path) throws Exception {
        HttpResponse<String> response = send("GET", path, Map.of(), null, true);

        String status = response.statusCode() + " " + contentType(response);
        String body = response.body().replace("http://localhost:" + port + "/", "http://localhost:PORT/");
        String[] recorded = recordedOrWrite(file, status + "\n" + body).split("\n", 2);
        assertEquals(recorded[0].trim(), status);
        assertSimilar(recorded[1], body);
    }

    @Test
    public void openApiDocumentMatchesRecordedResponse() throws Exception {
        HttpResponse<String> response = send("GET", "/mso/openapi.json", Map.of(), null, true);

        ObjectNode summary = JSON.createObjectNode();
        summary.put("status", response.statusCode());
        summary.put("contentType", contentType(response));
        JsonNode document = JSON.readTree(withoutErrorTimestamp(response.body()));
        if (response.statusCode() == 200) {
            summary.set("info", document.get("info"));
            summary.set("servers", document.get("servers"));
            List<String> paths = new ArrayList<>();
            document.get("paths").fieldNames().forEachRemaining(paths::add);
            Collections.sort(paths);
            summary.set("paths", JSON.valueToTree(paths));
        } else {
            summary.set("body", document);
        }
        assertJsonEquals(recordedOrWrite("openapi.summary.json",
                JSON.writerWithDefaultPrettyPrinter().writeValueAsString(summary)), summary);
    }

    @Test
    public void healthIsServedWithoutCredentials() throws Exception {
        assertEquals(200, send("GET", "/manage/health", Map.of(), null, false).statusCode());
    }

    @Test
    public void msoRequiresCredentials() throws Exception {
        String envelope = resource("soap-01-sdncResponse.request.xml").replace("contract-soap-01-sdncResponse",
                "contract-anonymous-soap");
        Map<String, String> xml = Map.of("Content-Type", "text/xml; charset=UTF-8", "SOAPAction", "\"\"");
        Map<String, String> text = Map.of("Content-Type", "text/plain");
        Map<String, String> json = Map.of("Content-Type", "application/json");
        assertEquals(401, send("POST", CALLBACK, xml, envelope, false).statusCode());
        assertEquals(401, send("GET", CALLBACK + "?wsdl", Map.of(), null, false).statusCode());
        assertEquals(401,
                send("POST", "/mso/WorkflowMessage/SDNCAResponse/contract-anonymous", text, "x", false).statusCode());
        assertEquals(401, send("POST", "/mso/async/services/contractAsyncProcess", json, "{}", false).statusCode());
        assertEquals(401, send("POST", "/mso/workflow/services/contractSyncProcess", json, "{}", false).statusCode());
        assertEquals(401, send("GET", "/mso/openapi.json", Map.of(), null, false).statusCode());
        assertNull(RecordingCallbackHandlerService.take("contract-anonymous-soap"));
        assertNull(RecordingCallbackHandlerService.take("contract-anonymous"));
    }
}
