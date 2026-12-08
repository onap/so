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
import java.util.Map;
import java.util.TreeMap;
import org.junit.Test;
import org.onap.logging.ref.slf4j.ONAPLogConstants;

/**
 * Checks that the ONAP logging headers of a call under /mso reach the logging context of the code that handles it.
 */
public class MsoLoggingContextTest extends MsoContractTestSupport {

    private static final String[] KEYS = {ONAPLogConstants.MDCs.REQUEST_ID, ONAPLogConstants.MDCs.INVOCATION_ID,
            ONAPLogConstants.MDCs.PARTNER_NAME, ONAPLogConstants.MDCs.SERVICE_NAME};

    @Test
    public void soapCallbackHeadersReachTheCallbackHandler() throws Exception {
        String envelope = resource("soap-01-sdncResponse.request.xml").replace("contract-soap-01-sdncResponse",
                "contract-mdc-soap");
        Map<String, String> headers = onapHeaders("soap");
        headers.put("Content-Type", "text/xml; charset=UTF-8");
        headers.put("SOAPAction", "\"\"");

        assertEquals(200, send("POST", "/mso/SDNCAdapterCallbackService", headers, envelope, true).statusCode());

        RecordingCallbackHandlerService.Call call = RecordingCallbackHandlerService.take("contract-mdc-soap");
        assertNotNull(call);
        assertEquals(
                "{InvocationID=mdc-invocation-soap, PartnerName=mdc-partner-soap, RequestID=mdc-request-soap, ServiceName=/mso/SDNCAdapterCallbackService}",
                logContext(call.mdc).toString());
    }

    @Test
    public void workflowMessageHeadersReachTheCallbackHandler() throws Exception {
        Map<String, String> headers = onapHeaders("rest");
        headers.put("Content-Type", "text/plain");

        assertEquals(204, send("POST", "/mso/WorkflowMessage/SDNCAResponse/contract-mdc-rest", headers, "<x/>", true)
                .statusCode());

        RecordingCallbackHandlerService.Call call = RecordingCallbackHandlerService.take("contract-mdc-rest");
        assertNotNull(call);
        assertEquals(
                "{InvocationID=mdc-invocation-rest, PartnerName=test, RequestID=mdc-request-rest, ServiceName=WorkflowMessage/SDNCAResponse/contract-mdc-rest}",
                logContext(call.mdc).toString());
    }

    @Test
    public void asyncStartHeadersReachTheWorkflowProcessor() throws Exception {
        Map<String, String> headers = onapHeaders("async");
        headers.put("Content-Type", "application/json");

        assertEquals(202,
                send("POST", "/mso/async/services/contractAsyncProcess", headers,
                        "{\"variables\":{\"mso-request-id\":{\"value\":\"contract-mdc-async\",\"type\":\"String\"}}}",
                        true).statusCode());

        RecordingWorkflowProcessor.Start start = RecordingWorkflowProcessor.take("contract-mdc-async");
        assertNotNull(start);
        assertEquals(
                "{InvocationID=mdc-invocation-async, PartnerName=test, RequestID=contract-mdc-async, ServiceName=async/services/contractAsyncProcess}",
                logContext(start.mdc).toString());
    }

    private static Map<String, String> onapHeaders(String kind) {
        Map<String, String> headers = new TreeMap<>();
        headers.put(ONAPLogConstants.Headers.REQUEST_ID, "mdc-request-" + kind);
        headers.put(ONAPLogConstants.Headers.INVOCATION_ID, "mdc-invocation-" + kind);
        headers.put(ONAPLogConstants.Headers.PARTNER_NAME, "mdc-partner-" + kind);
        return headers;
    }

    private static Map<String, String> logContext(Map<String, String> mdc) {
        Map<String, String> context = new TreeMap<>();
        for (String key : KEYS) {
            context.put(key, mdc.get(key));
        }
        return context;
    }
}
