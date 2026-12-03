/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG. All rights reserved.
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
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.onap.aai.domain.yang.GenericVnf;

public class VfModuleVolumeCreateProcessTest {
    private static final String PROCESS = "DoCreateVfModuleVolumeV2";
    private ProcessEngine engine;

    @Before
    public void deployProcesses() {
        var config = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        config.setProcessEngineName("VfModuleVolumeCreateProcessTest-" + UUID.randomUUID());
        config.setJdbcUrl("jdbc:h2:mem:volume_create_" + UUID.randomUUID() + ";DB_CLOSE_ON_EXIT=FALSE");
        config.setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP);
        config.setEnforceHistoryTimeToLive(false);
        config.setHistory(ProcessEngineConfiguration.HISTORY_FULL);
        engine = config.buildProcessEngine();
        engine.getRepositoryService().createDeployment().addClasspathResource("subprocess/" + PROCESS + ".bpmn")
                .addModelInstance("openstackAdapterTask.bpmn", Bpmn.createExecutableProcess("openstackAdapterTask")
                        .startEvent().userTask("inspect").endEvent().done())
                .deploy();
    }

    @After
    public void closeProcessEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void adapterReceivesTheVolumeIdentityAndEscapedInputParameters() {
        GenericVnf vnf = new GenericVnf();
        vnf.setVnfId("vnf-1");
        vnf.setVnfName("VNF One");
        engine.getRuntimeService().createProcessInstanceByKey(PROCESS)
                .startBeforeActivity("ScriptTask_prepareVnfAdapterCreate")
                .setVariables(Map.of("DCVFMODVOLV2_AAIQueryGenericVfnResponse", vnf, "msoRequestId", "request-1",
                        "serviceInstanceId", "service-1", "mso.workflow.message.endpoint", "http://localhost/messages",
                        "volumeGroupId", "volume-1", "vfModuleInputParams", Map.of("param", "A & B"),
                        "isDebugLogEnabled", false))
                .execute();

        var task =
                engine.getTaskService().createTaskQuery().processDefinitionKey("openstackAdapterTask").singleResult();
        assertNotNull(task);
        String payload =
                (String) engine.getRuntimeService().getVariable(task.getExecutionId(), "openstackAdapterTaskRequest");
        assertTrue(payload.contains("<volumeGroupId>volume-1</volumeGroupId>"));
        assertTrue(payload.contains("<vnfId>vnf-1</vnfId>"));
        assertTrue(payload.contains("<value>A &amp; B</value>"));
    }

    @Test
    public void duplicateVolumeBranchCompletesWithoutReplacingTheWorkflowException() {
        var process = engine.getRuntimeService().createProcessInstanceByKey(PROCESS)
                .startBeforeActivity("ScriptTask_createVolGrpExistsException").setVariable("isDebugLogEnabled", false)
                .execute();
        assertEquals(1L, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(process.getId()).activityId("EndEvent_6").finished().count());
        assertNull(engine.getHistoryService().createHistoricVariableInstanceQuery().processInstanceId(process.getId())
                .variableName("WorkflowException").singleResult());
    }
}
