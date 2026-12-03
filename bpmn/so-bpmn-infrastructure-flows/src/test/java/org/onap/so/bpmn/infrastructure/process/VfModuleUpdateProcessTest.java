/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

package org.onap.so.bpmn.infrastructure.process;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.history.HistoricVariableInstance;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.onap.so.bpmn.core.WorkflowException;

public class VfModuleUpdateProcessTest {
    private static final String PARENT = "UpdateVfModuleInfra";
    private static final String UPDATE = "DoUpdateVfModule";
    private static final String COMPLETE = "CompleteMsoProcess";
    private static final String FALLOUT = "FalloutHandler";

    private ProcessEngine engine;

    @Before
    public void deployProductionUpdateWorkflow() throws Exception {
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName("VfModuleUpdateProcessTest-" + UUID.randomUUID());
        configuration.setJdbcUrl("jdbc:h2:mem:" + UUID.randomUUID())
                .setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP)
                .setHistory(ProcessEngineConfiguration.HISTORY_FULL).setJobExecutorActivate(false);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setJavaSerializationFormatEnabled(true);
        engine = configuration.buildProcessEngine();
        try (InputStream flow = getClass().getClassLoader().getResourceAsStream("process/" + PARENT + ".bpmn")) {
            assertNotNull(flow);
            engine.getRepositoryService().createDeployment().addInputStream(PARENT + ".bpmn", flow).deploy();
        }
        deployBoundary(UPDATE);
        deployBoundary(COMPLETE);
        deployBoundary(FALLOUT);
    }

    @After
    public void closeProcessEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void validVidRequestPassesModuleIdentityAndCompletes() throws Exception {
        String request;
        try (InputStream json = getClass().getClassLoader()
                .getResourceAsStream("__files/InfrastructureFlows/UpdateVfModule_VID_request.json")) {
            assertNotNull(json);
            request = new String(json.readAllBytes(), StandardCharsets.UTF_8);
        }
        String parent = start(request);
        String update = child(parent, UPDATE);
        assertNotNull(update);
        assertEquals("module-1", variable(update, "vfModuleId"));
        assertEquals("vnf-1", variable(update, "vnfId"));
        assertEquals("true", variable(update, "isVidRequest"));
        assertEquals("1702", variable(update, "sdncVersion"));
        assertEquals("200", variable(parent, PARENT + "ResponseCode"));
        assertEquals("{\"requestReferences\":{\"instanceId\":\"module-1\",\"requestId\":\"request-1\"}}",
                variable(parent, "WorkflowResponse"));
        String complete = child(parent, COMPLETE);
        assertNotNull(complete);
        String payload = (String) variable(complete, "CompleteMsoProcessRequest");
        assertTrue(payload, payload.contains("<action>UPDATE</action>"));
        assertTrue(payload, payload.contains("<request-id>request-1</request-id>"));
        assertEquals(true, variable(parent, "UpdateVfModuleInfraSuccessIndicator"));
        assertNull(child(parent, FALLOUT));
    }

    @Test
    public void malformedVidRequestRunsFalloutWithoutAnUpdate() {
        String parent = start("{");
        assertNull(child(parent, UPDATE));
        assertNull(child(parent, COMPLETE));
        String fallout = child(parent, FALLOUT);
        assertNotNull(fallout);
        WorkflowException details = (WorkflowException) variable(parent, "WorkflowException");
        assertEquals(5000, details.getErrorCode());
        assertEquals("Invalid request format", details.getErrorMessage());
        String payload = (String) variable(fallout, "FalloutHandlerRequest");
        assertTrue(payload, payload.contains("<sdncadapterworkflow:ErrorCode>5000</sdncadapterworkflow:ErrorCode>"));
    }

    private String start(String request) {
        ProcessInstance parent = engine.getRuntimeService().startProcessInstanceByKey(PARENT,
                Map.of("bpmnRequest", request, "mso-request-id", "request-1", "mso-service-instance-id", "service-1",
                        "vnfId", "vnf-1", "vfModuleId", "module-1", "isAsyncProcess", true, "isDebugLogEnabled",
                        "false"));
        assertTrue(parent.isEnded());
        return parent.getId();
    }

    private String child(String parent, String key) {
        return engine.getHistoryService().createHistoricProcessInstanceQuery().superProcessInstanceId(parent)
                .processDefinitionKey(key).list().stream().findFirst().map(child -> child.getId()).orElse(null);
    }

    private Object variable(String processId, String name) {
        HistoricVariableInstance var = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(processId).variableName(name).singleResult();
        return var == null ? null : var.getValue();
    }

    private void deployBoundary(String key) {
        engine.getRepositoryService().createDeployment()
                .addModelInstance(key + ".bpmn", Bpmn.createExecutableProcess(key).startEvent().endEvent().done())
                .deploy();
    }
}
