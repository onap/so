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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.springframework.test.context.junit4.rules.SpringClassRule;
import org.springframework.test.context.junit4.rules.SpringMethodRule;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Replays REST requests against /mso/WorkflowMessage, /mso/async/services and /mso/workflow/services. A case is a
 * {@code rest-*.request.txt} file holding the request line, the headers, a blank line and the body (no blank line means
 * no body). The response status, content type, logging headers and body are compared with the recorded
 * {@code .response.txt}, and what reached the callback handler or the workflow processor with the recorded
 * {@code .received.json}.
 */
@RunWith(Parameterized.class)
public class MsoRestContractTest extends MsoContractTestSupport {

    static final String SYNC_PROCESS = "contractSyncProcess";

    private static final List<String> RECORDED_HEADERS = List.of("X-ECOMP-RequestID", "X-InvocationID",
            "X-ONAP-PartnerName", "X-ONAP-RequestID", "X-RequestID", "X-TransactionID");
    private static final Pattern UUID_PATTERN =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    @ClassRule
    public static final SpringClassRule SPRING_CLASS_RULE = new SpringClassRule();
    @Rule
    public final SpringMethodRule springMethodRule = new SpringMethodRule();

    @Parameterized.Parameters(name = "{0}")
    public static List<String> cases() throws Exception {
        return cases("rest-", ".request.txt");
    }

    @Parameterized.Parameter
    public String name;

    @Before
    public void deploySyncProcess() {
        processEngine.getRepositoryService().createDeployment().name(SYNC_PROCESS).enableDuplicateFiltering(true)
                .addModelInstance(SYNC_PROCESS + ".bpmn", Bpmn.createExecutableProcess(SYNC_PROCESS)
                        .camundaHistoryTimeToLive(1).startEvent().endEvent().done())
                .deploy();
    }

    @Test
    public void matchesRecordedContract() throws Exception {
        String[] request = resource(name + ".request.txt").split("\n\n", 2);
        String[] head = request[0].split("\n");
        String[] requestLine = head[0].split(" ", 2);
        Map<String, String> headers = new LinkedHashMap<>();
        for (int i = 1; i < head.length; i++) {
            String[] header = head[i].split(":", 2);
            headers.put(header[0].trim(), header[1].trim());
        }
        headers.put("X-ONAP-RequestID", "contract-" + name);
        headers.put("X-InvocationID", "invocation-" + name);
        headers.put("X-ONAP-PartnerName", "contract-partner");
        HttpResponse<String> response =
                send(requestLine[0], requestLine[1], headers, request.length > 1 ? request[1] : null, true);

        String actual = describe(response);
        String[] recorded = recordedOrWrite(name + ".response.txt", actual).split("\n\n", 2);
        String[] actualParts = actual.split("\n\n", 2);
        assertEquals(recorded[0], actualParts[0]);
        if (recorded[0].startsWith(response.statusCode() + " application/json") && !recorded[1].isEmpty()) {
            assertJsonEquals(recorded[1], actualParts[1]);
        } else {
            assertEquals(recorded[1], actualParts[1]);
        }

        // Each case uses "contract-<case name>" as its correlator or mso-request-id.
        JsonNode received = received("contract-" + name);
        String recordedReceived = resourceOrNull(name + ".received.json");
        if (recordedReceived == null) {
            if (received != null) {
                recordedOrWrite(name + ".received.json",
                        JSON.writerWithDefaultPrettyPrinter().writeValueAsString(received));
            }
            assertNull("the request reached the callback handler or the workflow processor", received);
        } else {
            assertNotNull("the request reached neither the callback handler nor the workflow processor", received);
            assertJsonEquals(recordedReceived, received);
        }
    }

    private static String describe(HttpResponse<String> response) {
        StringBuilder out = new StringBuilder().append(response.statusCode()).append(' ').append(contentType(response));
        for (String header : RECORDED_HEADERS) {
            List<String> values = response.headers().allValues(header);
            if (!values.isEmpty()) {
                out.append('\n').append(header).append(": ").append(String.join(", ", values));
            }
        }
        return UUID_PATTERN.matcher(withoutErrorTimestamp(out.append("\n\n").append(response.body()).toString()))
                .replaceAll("UUID");
    }

    private static JsonNode received(String key) {
        RecordingCallbackHandlerService.Call call = RecordingCallbackHandlerService.take(key);
        if (call != null) {
            ObjectNode node = JSON.createObjectNode();
            node.put("method", call.method);
            node.put("message", String.valueOf(call.message));
            node.put("messageEventName", call.messageEventName);
            node.put("messageVariable", call.messageVariable);
            node.put("correlationVariable", call.correlationVariable);
            node.put("correlationValue", call.correlationValue);
            node.put("logMarker", call.logMarker);
            node.set("injectedVariables",
                    JSON.valueToTree(call.injectedVariables == null ? null : new TreeMap<>(call.injectedVariables)));
            return node;
        }
        RecordingWorkflowProcessor.Start start = RecordingWorkflowProcessor.take(key);
        if (start != null) {
            ObjectNode node = JSON.createObjectNode();
            node.put("processKey", start.processKey);
            node.put("variableMapType", start.variableMap.getClass().getName());
            node.set("variableMap", JSON.valueToTree(start.variableMap));
            return node;
        }
        return null;
    }
}
