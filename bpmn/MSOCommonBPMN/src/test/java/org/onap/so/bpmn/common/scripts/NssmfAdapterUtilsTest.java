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

package org.onap.so.bpmn.common.scripts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import jakarta.ws.rs.core.Response;
import java.net.MalformedURLException;
import java.net.URL;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.Before;
import org.junit.Test;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.beans.nsmf.NssmfAdapterNBIRequest;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;

public class NssmfAdapterUtilsTest {
    private static final String BASE_URL = "http://localhost:8080";
    private static final String PATH = "/api/test";
    private static final String DEFAULT_AUTH = "Basic dGVzdDp0ZXN0";
    private static final String CUSTOM_AUTH = "Basic b3RoZXI6dGVzdA==";

    private final HttpClientFactory factory = mock(HttpClientFactory.class);
    private final HttpClient client = mock(HttpClient.class);
    private final Response response = mock(Response.class);
    private final DelegateExecution execution = mock(DelegateExecution.class);
    private final NssmfAdapterUtils adapter = new NssmfAdapterUtils(factory, new JsonUtils());

    @Before
    public void configureClient() throws MalformedURLException {
        when(execution.getVariable("mso.adapters.nssmf.endpoint")).thenReturn(BASE_URL);
        when(execution.getVariable("so.auth.username")).thenReturn("test");
        when(execution.getVariable("so.auth.password")).thenReturn("test");
        when(factory.newJsonClient(new URL(BASE_URL + PATH), ONAPComponents.EXTERNAL)).thenReturn(client);
    }

    @Test
    public void invalidEndpointFailsBeforePosting() {
        when(execution.getVariable("mso.adapters.nssmf.endpoint")).thenReturn(null);
        assertThrows(MalformedURLException.class, () -> adapter.sendPostRequestNSSMF(execution, PATH, "{}"));
    }

    @Test
    public void configuredAuthorizationTakesPrecedenceAndDefaultIsStored() throws MalformedURLException {
        when(execution.getVariable("BasicAuthHeaderValue")).thenReturn(CUSTOM_AUTH);
        when(client.post("{}")).thenReturn(response);
        when(response.getStatus()).thenReturn(200);
        when(response.readEntity(Integer.class)).thenReturn(42);

        assertEquals(Integer.valueOf(42), adapter.sendPostRequestNSSMF(execution, PATH, "{}", Integer.class));
        verify(client).addAdditionalHeader("Authorization", CUSTOM_AUTH);
        verify(execution).setVariable("BasicAuthHeaderValue", DEFAULT_AUTH);
    }

    @Test
    public void rejectedObjectRequestUsesTheDefaultAuthorizationAndReturnsNull() throws MalformedURLException {
        NssmfAdapterNBIRequest request = new NssmfAdapterNBIRequest();
        when(client.post(request)).thenReturn(response);
        when(response.getStatus()).thenReturn(400);
        when(response.readEntity(String.class)).thenReturn("rejected");

        assertNull(adapter.sendPostRequestNSSMF(execution, PATH, request));
        verify(client).addAdditionalHeader("Authorization", DEFAULT_AUTH);
        verify(response).readEntity(String.class);
    }
}
