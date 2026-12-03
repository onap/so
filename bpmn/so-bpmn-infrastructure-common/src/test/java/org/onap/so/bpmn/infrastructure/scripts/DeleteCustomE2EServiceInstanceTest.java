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


import com.github.tomakehurst.wiremock.junit.WireMockRule;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.mockito.MockitoAnnotations;
import org.onap.so.bpmn.mock.FileUtil;
import org.onap.so.bpmn.vcpe.scripts.GroovyTestBase;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class DeleteCustomE2EServiceInstanceTest extends GroovyTestBase {

    private static final String request =
            "{\"globalSubscriberId\":\"38829939920000\",\"serviceType\":\"VoLTE\",\"source\":\"CCD\",\"operationId\":\"59960003992\"}";

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(GroovyTestBase.getPORT());

    String Prefix = "CVRCS_";
    String RbType = "DCRENI_";

    @Before
    public void init() {
        MockitoAnnotations.initMocks(this);
    }

    public DeleteCustomE2EServiceInstanceTest() {
        super("DeleteCustomE2EServiceInstance");
    }

    @Test
    public void preProcessRequestTest() {
        ExecutionEntity mex = setupMock();
        var map = setupMap(mex);
        initPreProcess(mex);
        DeleteCustomE2EServiceInstance instance = new DeleteCustomE2EServiceInstance();
        mex.setVariable("isDebugLogEnabled", "true");
        instance.preProcessRequest(mex);

        verify(mex).getVariable("bpmnRequest");

        verify(mex).setVariable("prefix", "DELSI_");
        verify(mex).setVariable("msoRequestId", "mri");
        verify(mex).setVariable("source", "CCD");
        verify(mex).setVariable("operationType", "DELETE");
        verify(mex).setVariable("globalSubscriberId", "38829939920000");
        verify(mex).setVariable("subscriptionServiceType", "VoLTE");
        verify(mex).setVariable("operationId", "59960003992");
    }

    @Test
    public void sendSyncResponseTest() throws Exception {
        ExecutionEntity mex = setupMock();
        var map = setupMap(mex);
        initPreProcess(mex);
        DeleteCustomE2EServiceInstance instance = new DeleteCustomE2EServiceInstance();
        instance.sendSyncResponse(mex);
        verify(mex).setVariable("DeleteCustomE2EServiceInstanceWorkflowResponseSent", "true");
    }

    @Test
    public void prepareCompletionRequestTest() throws Exception {
        ExecutionEntity mex = setupMock();
        var map = setupMap(mex);
        initPreProcess(mex);
        DeleteCustomE2EServiceInstance instance = new DeleteCustomE2EServiceInstance();
        instance.prepareCompletionRequest(mex);
        String msoComplitionRequest = FileUtil.readResourceFile("__files/GenericFlows/MsoCompletionRequest.xml");
        // verify(mex).setVariable("completionRequest", msoComplitionRequest)
    }

    @Test
    public void sendSyncErrorTest() throws Exception {
        ExecutionEntity mex = setupMock();
        var map = setupMap(mex);
        initPreProcess(mex);
        DeleteCustomE2EServiceInstance instance = new DeleteCustomE2EServiceInstance();
        instance.sendSyncError(mex);

    }

    @Test
    public void prepareFalloutRequest() throws Exception {
        ExecutionEntity mex = setupMock();
        var map = setupMap(mex);
        initPreProcess(mex);
        DeleteCustomE2EServiceInstance instance = new DeleteCustomE2EServiceInstance();
        instance.prepareFalloutRequest(mex);
        String requestInfo = ("<request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                + "					<request-id>null</request-id>\n" + "					<action>DELETE</action>\n"
                + "					<source>null</source>\n" + "				   </request-info>");
        // verify(mex).setVariable("falloutRequest", requestInfo)
    }

    @Test
    public void processJavaExceptionTest() throws Exception {
        ExecutionEntity mex = setupMock();
        var map = setupMap(mex);
        initPreProcess(mex);
        DeleteCustomE2EServiceInstance instance = new DeleteCustomE2EServiceInstance();
        instance.processJavaException(null);
    }


    private void initPreProcess(ExecutionEntity mex) {

        when(mex.getVariable("bpmnRequest")).thenReturn(request);
        when(mex.getVariable("mso-request-id")).thenReturn("mri");

        when(mex.getVariable("serviceInstanceId")).thenReturn("sii");

        when(mex.getVariable("operationId")).thenReturn("59960003992");
    }
}
