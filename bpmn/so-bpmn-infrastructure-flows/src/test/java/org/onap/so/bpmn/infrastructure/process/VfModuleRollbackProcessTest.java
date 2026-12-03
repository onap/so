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
import java.util.HashMap;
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
import org.onap.so.bpmn.core.RollbackData;

public class VfModuleRollbackProcessTest {
    private static final String PARENT = "DoCreateVfModuleRollback";

    private ProcessEngine engine;

    @Before
    public void deployProductionRollback() throws Exception {
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName("VfModuleRollbackProcessTest-" + UUID.randomUUID());
        configuration.setJdbcUrl("jdbc:h2:mem:" + UUID.randomUUID())
                .setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP)
                .setHistory(ProcessEngineConfiguration.HISTORY_FULL).setJobExecutorActivate(false);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setJavaSerializationFormatEnabled(true);
        engine = configuration.buildProcessEngine();
        try (InputStream flow = getClass().getClassLoader().getResourceAsStream("subprocess/" + PARENT + ".bpmn")) {
            assertNotNull(flow);
            engine.getRepositoryService().createDeployment().addInputStream(PARENT + ".bpmn", flow).deploy();
        }
        deployInventoryStub("PrepareUpdateAAIVfModule");
        deployInventoryStub("UpdateAAIVfModule");
    }

    @After
    public void closeProcessEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void skippingWithoutRollbackDataLeavesRollbackStatusUndetermined() {
        ProcessInstance parent = start(false, null);
        assertEquals(true, variable(parent.getId(), "skipRollback"));
        assertNull(variable(parent.getId(), "rolledBack"));
        assertNull(child(parent, "PrepareUpdateAAIVfModule"));
        assertNull(child(parent, "UpdateAAIVfModule"));
    }

    @Test
    public void alacarteAssignmentRollbackUpdatesInventoryToAssigned() {
        ProcessInstance parent = start(true, rollbackData(true));
        assertNull(child(parent, "PrepareUpdateAAIVfModule"));
        String update = child(parent, "UpdateAAIVfModule");
        assertNotNull(update);
        String request = (String) variable(update, "UpdateAAIVfModuleRequest");
        assertTrue(request, request.contains("<vnf-id>vnf&amp;1</vnf-id>"));
        assertTrue(request, request.contains("<vf-module-id>module-1</vf-module-id>"));
        assertTrue(request, request.contains("<orchestration-status>Assigned</orchestration-status>"));
        assertEquals(true, variable(parent.getId(), "rolledBack"));
        assertNull(variable(parent.getId(), "rollbackError"));
    }

    @Test
    public void ordinaryRollbackPreparesInventoryForDeletion() {
        ProcessInstance parent = start(false, rollbackData(false));
        String prepare = child(parent, "PrepareUpdateAAIVfModule");
        assertNotNull(prepare);
        String request = (String) variable(prepare, "PrepareUpdateAAIVfModuleRequest");
        assertTrue(request, request.contains("<orchestration-status>pending-delete</orchestration-status>"));
        assertNull(child(parent, "UpdateAAIVfModule"));
        assertEquals(true, variable(parent.getId(), "rolledBack"));
    }

    private ProcessInstance start(boolean alacarte, RollbackData rollbackData) {
        Map<String, Object> input = new HashMap<>();
        input.put("aLaCarte", alacarte);
        input.put("disableRollback", "false");
        input.put("rollbackData", rollbackData);
        ProcessInstance parent = engine.getRuntimeService().startProcessInstanceByKey(PARENT, input);
        assertTrue(parent.isEnded());
        return parent;
    }

    private static RollbackData rollbackData(boolean assignment) {
        RollbackData data = new RollbackData();
        data.put("VFMODULE", "vnfid", "vnf&1");
        data.put("VFMODULE", "vfmoduleid", "module-1");
        data.put("VFMODULE", "rollbackPrepareUpdateVfModule", "true");
        data.put("VFMODULE", "rollbackSDNCRequestAssign", String.valueOf(assignment));
        return data;
    }

    private String child(ProcessInstance parent, String key) {
        return engine.getHistoryService().createHistoricProcessInstanceQuery().superProcessInstanceId(parent.getId())
                .processDefinitionKey(key).list().stream().findFirst().map(child -> child.getId()).orElse(null);
    }

    private Object variable(String processId, String name) {
        HistoricVariableInstance var = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(processId).variableName(name).singleResult();
        return var == null ? null : var.getValue();
    }

    private void deployInventoryStub(String key) {
        engine.getRepositoryService().createDeployment()
                .addModelInstance(key + ".bpmn", Bpmn.createExecutableProcess(key).startEvent().endEvent().done())
                .deploy();
    }
}
