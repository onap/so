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
import static org.junit.Assert.assertNotNull;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.onap.so.bpmn.common.adapter.sdnc.SDNCAdapterCallbackRequest;
import org.springframework.test.context.junit4.rules.SpringClassRule;
import org.springframework.test.context.junit4.rules.SpringMethodRule;
import org.w3c.dom.Element;

/**
 * Replays SOAP envelopes against /mso/SDNCAdapterCallbackService, the endpoint the sdnc-adapter posts its callbacks to.
 * Each response is compared with the one recorded in src/test/resources/mso-contract, and so is the
 * {@link SDNCAdapterCallbackRequest} that reaches {@link CallbackHandlerService#handleCallback}, because the waiting
 * process receives that object marshalled back to XML.
 */
@RunWith(Parameterized.class)
public class MsoSoapCallbackContractTest extends MsoContractTestSupport {

    @ClassRule
    public static final SpringClassRule SPRING_CLASS_RULE = new SpringClassRule();
    @Rule
    public final SpringMethodRule springMethodRule = new SpringMethodRule();

    @Parameterized.Parameters(name = "{0}")
    public static List<String> cases() throws Exception {
        return cases("soap-", ".request.xml");
    }

    @Parameterized.Parameter
    public String name;

    @Test
    public void matchesRecordedContract() throws Exception {
        HttpResponse<String> response =
                send("POST", "/mso/SDNCAdapterCallbackService", headers(), resource(name + ".request.xml"), true);

        String status = response.statusCode() + " " + contentType(response);
        String recorded = recordedOrWrite(name + ".response.xml", status + "\n" + response.body());
        String[] expected = recorded.split("\n", 2);
        assertEquals(expected[0].trim(), status);
        if (expected[1].isBlank()) {
            assertEquals("", response.body().trim());
        } else {
            assertSimilar(expected[1], response.body());
        }

        // Every envelope carries "contract-<case name>" as its RequestId, the correlation value.
        RecordingCallbackHandlerService.Call call = RecordingCallbackHandlerService.take("contract-" + name);
        String recordedCall = resourceOrNull(name + ".received.xml");
        if (recordedCall == null) {
            if (call != null) {
                recordedOrWrite(name + ".received.xml", describe(call));
            }
            assertNull("handleCallback was called", call);
        } else {
            assertNotNull("handleCallback was not called", call);
            assertSimilar(recordedCall, describe(call));
        }
    }

    private Map<String, String> headers() {
        Map<String, String> headers = new LinkedHashMap<>();
        if (name.endsWith("-soap12")) {
            headers.put("Content-Type", "application/soap+xml; charset=UTF-8");
        } else if (name.endsWith("-soapXmlContentType")) {
            headers.put("Content-Type", "application/soap+xml");
        } else {
            headers.put("Content-Type", "text/xml; charset=UTF-8");
            if (!name.endsWith("-noSoapAction")) {
                headers.put("SOAPAction", "\"\"");
            }
        }
        headers.put("Accept", "*/*");
        headers.put("X-ONAP-RequestID", "contract-" + name);
        return headers;
    }

    private static String describe(RecordingCallbackHandlerService.Call call) {
        StringBuilder out = new StringBuilder("<received");
        attribute(out, "method", call.method);
        attribute(out, "messageEventName", call.messageEventName);
        attribute(out, "messageVariable", call.messageVariable);
        attribute(out, "correlationVariable", call.correlationVariable);
        attribute(out, "correlationValue", call.correlationValue);
        attribute(out, "logMarker", call.logMarker);
        attribute(out, "injectedVariables", String.valueOf(call.injectedVariables));
        out.append(">");
        out.append("<messageType>").append(call.message == null ? "null" : call.message.getClass().getName())
                .append("</messageType>");
        if (call.message instanceof SDNCAdapterCallbackRequest) {
            Object data = ((SDNCAdapterCallbackRequest) call.message).getRequestData();
            String type = data == null ? "null"
                    : data instanceof Element ? Element.class.getName() : data.getClass().getName();
            out.append("<requestDataType>").append(type).append("</requestDataType>");
        }
        out.append(String.valueOf(call.message).replaceFirst("^<\\?xml[^>]*\\?>", ""));
        return out.append("</received>").toString();
    }

    private static void attribute(StringBuilder out, String name, String value) {
        out.append(' ').append(name).append("=\"")
                .append(value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;"))
                .append('"');
    }
}
