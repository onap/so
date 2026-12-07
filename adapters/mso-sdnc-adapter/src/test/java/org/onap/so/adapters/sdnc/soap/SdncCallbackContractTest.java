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

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.Assert.assertEquals;
import static org.onap.so.adapters.sdnc.soap.SdncAdapterSoapContractTest.assertSimilar;
import static org.onap.so.adapters.sdnc.soap.SdncAdapterSoapContractTest.recordedOrWrite;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;
import org.onap.so.adapters.sdnc.BaseTest;
import org.onap.so.adapters.sdnc.impl.SDNCResponse;
import org.onap.so.adapters.sdnc.impl.SDNCRestClient;
import org.springframework.beans.factory.annotation.Autowired;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;

/**
 * Pins the SOAP request {@link SDNCRestClient#sendRespToBpel} posts to the BPMN callback endpoint: the envelope and the
 * headers BPMN's SDNCAdapterCallbackService sees.
 */
public class SdncCallbackContractTest extends BaseTest {

    private static final List<String> HEADERS = List.of("Accept", "Authorization", "Content-Type", "SOAPAction");

    @Autowired
    private SDNCRestClient client;

    @Test
    public void callbackWithSdncResponse() throws Exception {
        SDNCResponse response = new SDNCResponse("contract-request-1");
        response.setRespCode(200);
        response.setRespMsg("OK");
        response.setSdncRespXml("<output xmlns=\"org:onap:sdnc:northbound:generic-resource\"><svc-request-id>"
                + "contract-request-1</svc-request-id><response-code>200</response-code><ack-final-indicator>Y"
                + "</ack-final-indicator><note>a &amp; b</note></output>");

        assertCallback("callback-sdncResponse", response);
    }

    @Test
    public void callbackWithError() throws Exception {
        SDNCResponse response = new SDNCResponse("contract-request-2");
        response.setRespCode(500);
        response.setRespMsg("Error processing request to SDNC. Connection refused <&>");

        assertCallback("callback-error", response);
    }

    private void assertCallback(String name, SDNCResponse response) throws Exception {
        String path = "/mso/SDNCAdapterCallbackService/" + name;
        wireMockServer.stubFor(post(urlEqualTo(path))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "text/xml;charset=UTF-8")
                        .withBody("<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body>"
                                + "<SDNCAdapterResponse xmlns=\"http://org.onap/workflow/sdnc/adapter/schema/v1\"/>"
                                + "</soap:Body></soap:Envelope>")));

        client.sendRespToBpel("http://localhost:" + wireMockServer.port() + path, response);

        List<LoggedRequest> requests = wireMockServer.findAll(postRequestedFor(urlEqualTo(path)));
        assertEquals(1, requests.size());
        LoggedRequest request = requests.get(0);
        String headers = HEADERS.stream().map(h -> h + ": " + request.getHeader(h)).collect(Collectors.joining("\n"));
        assertEquals(recordedOrWrite(name + ".headers.txt", headers).trim(), headers);
        assertSimilar(recordedOrWrite(name + ".callback.xml", request.getBodyAsString()), request.getBodyAsString());
    }
}
