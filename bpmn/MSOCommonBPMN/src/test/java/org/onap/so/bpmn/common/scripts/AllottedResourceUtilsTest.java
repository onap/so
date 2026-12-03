/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 - 2018 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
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
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import jakarta.ws.rs.core.UriBuilder;
import org.junit.Before;
import org.junit.Test;
import java.util.Optional;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;


public class AllottedResourceUtilsTest extends MsoGroovyTest {

    private static final String ALLOTTED_RESOURSE_URI =
            "/aai/v11/business/customers/customer/MSO-MUX-User/service-subscriptions/service-subscription/MSO-vCB/service-instances/service-instance/a1f53c6a-81a3-4e44-a900-d64f3b131d35/allotted-resources/allotted-resource/ID";

    AllottedResourceUtils allottedResourceUtils;

    @Before
    public void init() {
        super.init("AllottedResourceUtils");
        allottedResourceUtils = spy(new AllottedResourceUtils(mock(AbstractServiceTaskProcessor.class)));
        when(allottedResourceUtils.getAAIClient()).thenReturn(client);
    }

    @Test
    public void getARbyId() {
        String allottedResourceId = "allottedResourceId";
        AllottedResource expectedAllottedResource = new AllottedResource();
        expectedAllottedResource.setId("ID");
        expectedAllottedResource.setResourceVersion("1.2");
        when(client.get(any(AAIResourceUri.class))).thenReturn(new AAIResultWrapper(expectedAllottedResource));
        doNothing().when(allottedResourceUtils).setExecutionVariables(eq(mockExecution), any(AllottedResource.class),
                any(AAIResourceUri.class));
        boolean allottedResource = allottedResourceUtils.ifExistsAR(mockExecution, allottedResourceId);
        assertTrue(allottedResource);
    }

    @Test
    public void getARbyLink() {

        AllottedResource expectedAllottedResource = new AllottedResource();
        expectedAllottedResource.setId("ID");
        AAIResourceUri uri = AAIUriFactory.createResourceFromExistingURI(Types.ALLOTTED_RESOURCE,
                UriBuilder.fromPath(ALLOTTED_RESOURSE_URI).build());
        when(client.get(AllottedResource.class, uri)).thenReturn(Optional.of(expectedAllottedResource));
        Optional<AllottedResource> allottedResource =
                allottedResourceUtils.getARbyLink(mockExecution, ALLOTTED_RESOURSE_URI, "");
        assertEquals(expectedAllottedResource.getId(), allottedResource.get().getId());
    }

    @Test
    public void updateAROrchStatus() {
        allottedResourceUtils.updateAROrchStatus(mockExecution, "PENDING", ALLOTTED_RESOURSE_URI);
    }

    @Test
    public void deleteAR() {
        allottedResourceUtils.deleteAR(mockExecution, ALLOTTED_RESOURSE_URI);
        verify(mockExecution, atLeastOnce()).setVariable("wasDeleted", "true");
    }

}
