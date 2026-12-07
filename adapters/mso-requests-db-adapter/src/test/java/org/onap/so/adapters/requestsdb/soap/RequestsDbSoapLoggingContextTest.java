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

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import org.onap.logging.ref.slf4j.ONAPLogConstants;
import org.onap.so.adapters.requestsdb.MsoRequestsDbAdapter;
import org.onap.so.adapters.requestsdb.RequestsAdapterBase;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

public class RequestsDbSoapLoggingContextTest extends RequestsAdapterBase {

    private static final String GET_SITE_STATUS =
            "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\""
                    + " xmlns:ns=\"http://org.onap.so/requestsdb\"><soapenv:Body><ns:getSiteStatus>"
                    + "<siteName>testsite</siteName></ns:getSiteStatus></soapenv:Body></soapenv:Envelope>";

    @MockitoSpyBean
    private MsoRequestsDbAdapter adapter;

    @LocalServerPort
    private int port;

    @Value("${so.auth.username}")
    private String username;

    @Value("${so.auth.password}")
    private String password;

    @Test
    public void onapHeadersReachTheLoggingContextOfTheImplementation() {
        Map<String, String> seen = new HashMap<>();
        doAnswer(invocation -> {
            for (String key : new String[] {ONAPLogConstants.MDCs.REQUEST_ID, ONAPLogConstants.MDCs.INVOCATION_ID,
                    ONAPLogConstants.MDCs.PARTNER_NAME, ONAPLogConstants.MDCs.SERVICE_NAME}) {
                seen.put(key, MDC.get(key));
            }
            return invocation.callRealMethod();
        }).when(adapter).getSiteStatus(anyString());

        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(username, password);
        headers.set(HttpHeaders.CONTENT_TYPE, "text/xml; charset=UTF-8");
        headers.set(ONAPLogConstants.Headers.REQUEST_ID, "mdc-request");
        headers.set(ONAPLogConstants.Headers.INVOCATION_ID, "mdc-invocation");
        headers.set(ONAPLogConstants.Headers.PARTNER_NAME, "mdc-partner");
        ResponseEntity<String> response =
                new TestRestTemplate().postForEntity("http://localhost:" + port + "/services/RequestsDbAdapter",
                        new HttpEntity<>(GET_SITE_STATUS, headers), String.class);

        assertEquals(200, response.getStatusCode().value());
        assertEquals("mdc-request", seen.get(ONAPLogConstants.MDCs.REQUEST_ID));
        assertEquals("mdc-invocation", seen.get(ONAPLogConstants.MDCs.INVOCATION_ID));
        assertEquals(username, seen.get(ONAPLogConstants.MDCs.PARTNER_NAME));
        assertEquals("/services/RequestsDbAdapter", seen.get(ONAPLogConstants.MDCs.SERVICE_NAME));
    }
}
