/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.bpmn.infrastructure.scripts;


import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.mockito.MockitoAnnotations;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import com.github.tomakehurst.wiremock.junit.WireMockRule;

public class DeleteGenericAlaCarteServiceInstanceTest {

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(8090);

    String Prefix = "DELSI_";
    MsoUtils utils = new MsoUtils();
    JsonUtils jsonUtil = new JsonUtils();
    VidUtils vidUtils = new VidUtils(null);

    String jsonIncomingRequest = ("{\n" + "        \"requestDetails\": {\n" + "        \"modelInfo\": {\n"
            + "        \"modelType\": \"service\",\n"
            + "        \"modelInvariantId\": \"1de901ed-17af-4b03-bc1f-41659cfa27cb\",\n"
            + "        \"modelVersionId\": \"ace39141-09ec-4068-b06d-ac6b23bdc6e0\",\n"
            + "        \"modelName\": \"demoVLB\",\n" + "        \"modelVersion\": \"1.0\"\n" + "        },\n"
            + "        \"cloudConfiguration\" : {\n" + "        \"lcpCloudRegionId\": \"RegionOne\",\n"
            + "        \"tenantId\": \"onap\"\n" + "        },\n" + "        \"subscriberInfo\": {\n"
            + "        \"globalSubscriberId\": \"Demonstration\",\n" + "        \"subscriberName\": \"Demonstration\"\n"
            + "        },\n" + "        \"requestInfo\": {\n" + "        \"instanceName\": \"sample-instance-2\",\n"
            + "        \"productFamilyId\": \"a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb\",\n"
            + "        \"source\": \"VID\",\n" + "        \"requestorId\":\"1234\",\n"
            + "        \"suppressRollback\": \"false\"\n" + "        },\n" + "        \"requestParameters\": {\n"
            + "        \"subscriptionServiceType\": \"vLB\"\n" + "        }\n" + "        }\n" + "        }");

    @Before
    public void init() {
        MockitoAnnotations.initMocks(this);

    }

    public void initializeVariables(DelegateExecution mockExecution) {

        verify(mockExecution).setVariable(Prefix + "Success", false);

        verify(mockExecution).setVariable(Prefix + "CompleteMsoProcessRequest", "");
        verify(mockExecution).setVariable(Prefix + "FalloutHandlerRequest", "");
        verify(mockExecution).setVariable(Prefix + "isSilentSuccess", false);

    }

    @Test
    // @Ignore
    public void preProcessRequest() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(jsonIncomingRequest);

        try {
            // preProcessRequest(DelegateExecution execution)
            DeleteGenericALaCarteServiceInstance deleteGenericALaCarteServiceInstance =
                    new DeleteGenericALaCarteServiceInstance();
            deleteGenericALaCarteServiceInstance.preProcessRequest(mockExecution);

            verify(mockExecution).getVariable("isDebugLogEnabled");
            verify(mockExecution).setVariable("prefix", Prefix);

            initializeVariables(mockExecution);
            // verify(mockExecution).setVariable(Prefix + "Success", false)
        } catch (Exception e) {
            // ignore
        }

    }
}
