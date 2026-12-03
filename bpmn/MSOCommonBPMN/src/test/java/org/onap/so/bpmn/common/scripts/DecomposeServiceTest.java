/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.Collections;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.NetworkResource;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.ServiceInstance;
import org.onap.so.bpmn.mock.FileUtil;

public class DecomposeServiceTest {
    @Test
    public void preprocessingUsesThePrefixSetByALegacyGroovyCaller() {
        DecomposeService processor = new DecomposeService();
        assertThat(InvokerHelper.getProperty(processor, "Prefix")).isEqualTo("DDS_");
        InvokerHelper.setProperty(processor, "Prefix", "LEGACY_");
        DelegateExecution execution = mock(DelegateExecution.class);
        when(execution.getVariable("so.auth.username")).thenReturn("test-user");
        when(execution.getVariable("so.auth.password")).thenReturn("test-password");
        when(execution.getVariable("serviceModelInfo")).thenReturn("{\"modelUuid\":\"testModelUuid\"}");

        processor.preProcessRequest(execution);

        verify(execution).setVariable("prefix", "LEGACY_");
    }

    @Test
    public void testDecomposeService() {
        String catalogDbResponse = FileUtil.readResourceFile("__files/decomposition/catalogDbResponse.json");
        DelegateExecution execution = mock(DelegateExecution.class);
        when(execution.getVariable("DDS_catalogDbResponse")).thenReturn(catalogDbResponse);
        when(execution.getVariable("serviceInstanceId")).thenReturn("serviceInstanceID");

        new DecomposeService().actuallyDecomposeService(execution);

        ArgumentCaptor<ServiceDecomposition> actual = ArgumentCaptor.forClass(ServiceDecomposition.class);
        verify(execution).setVariable(eq("serviceDecomposition"), actual.capture());
        verify(execution).setVariable("serviceDecompositionString", actual.getValue().toJsonString());

        ServiceDecomposition expected = new ServiceDecomposition();
        ServiceInstance serviceInstance = new ServiceInstance();
        serviceInstance.setInstanceId("serviceInstanceID");
        expected.setServiceType("");
        expected.setServiceRole("");
        expected.setServiceInstance(serviceInstance);

        NetworkResource networkResource = new NetworkResource();
        networkResource.setNetworkType("testNetworkType");
        networkResource.setNetworkRole("testNetworkRole");
        networkResource.setNetworkScope("testNetworkScope");
        networkResource.setToscaNodeType("testToscaModelType");
        networkResource.setNetworkTechnology("testNetworkTechnology");
        ModelInfo modelInfo = new ModelInfo();
        modelInfo.setModelName("testModleName");
        modelInfo.setModelUuid("testModelUuid");
        modelInfo.setModelInvariantUuid("testModelInvariantId");
        modelInfo.setModelVersion("testModelVersion");
        modelInfo.setModelCustomizationUuid("testModelCustomizationUuid");
        modelInfo.setModelInstanceName("testModelInstanceName");
        networkResource.setModelInfo(modelInfo);
        expected.setNetworkResources(Collections.singletonList(networkResource));

        assertThat(actual.getValue()).usingRecursiveComparison()
                .ignoringFields("modelInfo", "vnfResources", "allottedResources", "networkResources.resourceId")
                .isEqualTo(expected);
    }
}
