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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import org.onap.logging.ref.slf4j.ONAPLogConstants;
import org.onap.so.adapters.sdnc.BaseTest;
import org.onap.so.adapters.sdnc.SDNCAdapterPortType;
import org.onap.so.adapters.sdnc.SDNCAdapterResponse;
import org.slf4j.MDC;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

public class SdncAdapterSoapLoggingContextTest extends BaseTest {

    @MockitoSpyBean
    private SDNCAdapterPortType port;

    @LocalServerPort
    private int serverPort;

    @Test
    public void onapHeadersReachTheLoggingContextOfTheImplementation() throws Exception {
        Map<String, String> seen = new HashMap<>();
        doAnswer(invocation -> {
            for (String key : new String[] {ONAPLogConstants.MDCs.REQUEST_ID, ONAPLogConstants.MDCs.INVOCATION_ID,
                    ONAPLogConstants.MDCs.PARTNER_NAME, ONAPLogConstants.MDCs.SERVICE_NAME}) {
                seen.put(key, MDC.get(key));
            }
            return new SDNCAdapterResponse();
        }).when(port).sdncAdapter(any());

        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth("test", "test");
        headers.set(HttpHeaders.CONTENT_TYPE, "application/soap+xml");
        headers.set(ONAPLogConstants.Headers.REQUEST_ID, "mdc-request");
        headers.set(ONAPLogConstants.Headers.INVOCATION_ID, "mdc-invocation");
        headers.set(ONAPLogConstants.Headers.PARTNER_NAME, "mdc-partner");
        ResponseEntity<String> response = restTemplate.postForEntity(
                "http://localhost:" + serverPort + "/adapters/SDNCAdapter",
                new HttpEntity<>(SdncAdapterSoapContractTest.resource("02-sdncAdapter-assign.request.xml"), headers),
                String.class);

        assertEquals(200, response.getStatusCode().value());
        assertEquals("mdc-request", seen.get(ONAPLogConstants.MDCs.REQUEST_ID));
        assertEquals("mdc-invocation", seen.get(ONAPLogConstants.MDCs.INVOCATION_ID));
        assertEquals("test", seen.get(ONAPLogConstants.MDCs.PARTNER_NAME));
        assertEquals("/adapters/SDNCAdapter", seen.get(ONAPLogConstants.MDCs.SERVICE_NAME));
    }
}
