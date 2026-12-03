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
import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.xml.parsers.DocumentBuilderFactory;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.engine.task.Task;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.model.bpmn.instance.ScriptTask;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.onap.so.bpmn.common.workflow.context.WorkflowContext;
import org.onap.so.bpmn.common.workflow.context.WorkflowContextHolder;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.ServiceInstance;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

public class GenericALaCarteServiceProcessTest {
    private static final String CREATE = "CreateGenericALaCarteServiceInstance";
    private static final String DELETE = "DeleteGenericALaCarteServiceInstance";
    private static final String REQUEST = "{\"requestDetails\":{\"modelInfo\":{\"modelType\":\"service\"},"
            + "  \"requestInfo\":{\"source\":\"VID & co\",\"instanceName\":\"service name\",\"suppressRollback\":false},"
            + "  \"subscriberInfo\":{\"globalSubscriberId\":\"subscriber\"},"
            + "  \"requestParameters\":{\"subscriptionServiceType\":\"subscription\",\"userParams\":["
            + "    {\"name\":\"zero\",\"value\":0},{\"name\":\"enabled\",\"value\":false},"
            + "    {\"name\":\"Customer_Location\",\"value\":{\"site\":\"north\"}},"
            + "    {\"name\":\"Homing_Solution\",\"value\":\"oof\"},{\"name\":\"Orchestrator\",\"value\":\"SO\"}]}}}";

    private final String requestId = UUID.randomUUID().toString();
    private ProcessEngine engine;

    @Before
    public void deployParentDefinitionsAndChildBoundaries() throws Exception {
        String database = "alacarte_" + UUID.randomUUID();
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName(database);
        configuration.setJdbcUrl("jdbc:h2:mem:" + database + ";DB_CLOSE_DELAY=-1");
        configuration.setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setJavaSerializationFormatEnabled(true);
        engine = configuration.buildProcessEngine();
        var deployment = engine.getRepositoryService().createDeployment();
        for (String parent : new String[] {CREATE, DELETE}) {
            String resource = "process/" + parent + ".bpmn";
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(resource, input);
                deployment.addInputStream(resource, input);
            }
        }
        for (String child : new String[] {"DecomposeService", "Homing", "DoCreateServiceInstance",
                "DoDeleteServiceInstance", "CompleteMsoProcess", "FalloutHandler"}) {
            deployment.addModelInstance(child + ".bpmn",
                    Bpmn.createExecutableProcess(child).startEvent().userTask("inspect").endEvent().done());
        }
        deployment.deploy();
    }

    @After
    public void closeProcessEngine() {
        WorkflowContextHolder contexts = WorkflowContextHolder.getInstance();
        WorkflowContext context = contexts.getWorkflowContext(requestId);
        if (context != null) {
            contexts.remove(context);
        }
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void bothParentDefinitionsDeployWithoutScriptTasks() throws Exception {
        for (String parent : new String[] {CREATE, DELETE}) {
            try (InputStream input = getClass().getResourceAsStream("/process/" + parent + ".bpmn")) {
                assertTrue(parent + " still contains script tasks",
                        Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
            }
        }
    }

    @Test
    public void createPassesTypedParametersThroughHomingAndCompletes() throws Exception {
        ProcessInstance parent = start(CREATE, "service/1");
        Task decompose = child("DecomposeService");
        assertEquals("service%2F1", variable(decompose, "serviceInstanceId"));
        assertEquals("{\"modelType\":\"service\"}", variable(decompose, "serviceModelInfo"));
        assertEquals("202", parentVariable(parent, CREATE + "ResponseCode"));
        assertEquals(Boolean.TRUE, parentVariable(parent, "sentSyncResponse"));
        ServiceDecomposition decomposition = new ServiceDecomposition();
        decomposition.setServiceInstance(new ServiceInstance());
        decomposition.setVnfResources(new ArrayList<>());
        engine.getTaskService().complete(decompose.getId(), Map.of("serviceDecomposition", decomposition));

        Task homing = child("Homing");
        assertEquals(Map.of("site", "north"), variable(homing, "customerLocation"));
        assertEquals(Integer.valueOf(0), parentVariable(parent, "CRESI_VNFsCount"));
        engine.getTaskService().complete(homing.getId());
        Task create = child("DoCreateServiceInstance");
        assertEquals(Map.of("zero", 0, "enabled", false, "site", "north", "Homing_Solution", "oof", "Orchestrator",
                "SO", "orchestrator", "SO"), variable(create, "serviceInputParams"));
        ServiceDecomposition prepared = (ServiceDecomposition) variable(create, "serviceDecomposition");
        assertEquals("service%2F1", prepared.getServiceInstance().getInstanceId());
        assertEquals("service name", prepared.getServiceInstance().getInstanceName());
        engine.getTaskService().complete(create.getId());
        assertCompletion("CREATE", "service%2F1", "created");
    }

    @Test
    public void deletePassesStringParametersAndCompletes() throws Exception {
        ProcessInstance parent = start(DELETE, "service/1");
        Task delete = child("DoDeleteServiceInstance");
        assertEquals("service/1", variable(delete, "serviceInstanceId"));
        assertEquals("202", parentVariable(parent, DELETE + "ResponseCode"));
        Map<?, ?> parameters = (Map<?, ?>) variable(delete, "serviceInputParams");
        assertEquals("0", parameters.get("zero"));
        assertEquals("false", parameters.get("enabled"));
        engine.getTaskService().complete(delete.getId());
        assertCompletion("DELETE", "service/1", "deleted");
    }

    @Test
    public void missingDeleteIdentityPreservesFalloutWithoutAnAcknowledgement() {
        ProcessInstance parent = start(DELETE, null);
        Task fallout = child("FalloutHandler");
        assertNull(parentVariable(parent, DELETE + "ResponseCode"));
        WorkflowException error = (WorkflowException) parentVariable(parent, "WorkflowException");
        assertEquals(500, error.getErrorCode());
        String request = (String) variable(fallout, "FalloutHandlerRequest");
        assertTrue(request.contains("<action>DELETE</action>"));
        assertTrue(request.contains("Input serviceInstanceId"));
    }

    @Test
    public void missingCreateSubscriberPreservesFalloutWithoutAnAcknowledgement() {
        String invalidRequest = REQUEST.replace("\"subscriber\"", "\"\"");
        ProcessInstance parent = start(CREATE, "service/1", invalidRequest);
        Task fallout = child("FalloutHandler");
        assertNull(parentVariable(parent, CREATE + "ResponseCode"));
        WorkflowException error = (WorkflowException) parentVariable(parent, "WorkflowException");
        assertEquals(500, error.getErrorCode());
        assertTrue(((String) variable(fallout, "FalloutHandlerRequest")).contains("Input globalSubscriberId"));
    }

    private void assertCompletion(String action, String instanceId, String pastTense) throws Exception {
        Task completion = child("CompleteMsoProcess");
        String xml = (String) variable(completion, "CompleteMsoProcessRequest");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document request = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        String requestNamespace = "http://org.onap/so/infra/vnf-request/v1";
        assertEquals(action, request.getElementsByTagNameNS(requestNamespace, "action").item(0).getTextContent());
        assertEquals("VID & co", request.getElementsByTagNameNS(requestNamespace, "source").item(0).getTextContent());
        assertEquals(instanceId, request.getElementsByTagName("serviceInstanceId").item(0).getTextContent());
        assertEquals("Service Instance was " + pastTense + " successfully.",
                request.getElementsByTagName("status-message").item(0).getTextContent());
    }

    private ProcessInstance start(String process, String instanceId) {
        return start(process, instanceId, REQUEST);
    }

    private ProcessInstance start(String process, String instanceId, String request) {
        Map<String, Object> input = new HashMap<>();
        input.put("bpmnRequest", request);
        input.put("mso-request-id", requestId);
        input.put("serviceInstanceId", instanceId);
        input.put("isAsyncProcess", true);
        return engine.getRuntimeService().startProcessInstanceByKey(process, input);
    }

    private Task child(String key) {
        Task child = engine.getTaskService().createTaskQuery().processDefinitionKey(key).singleResult();
        assertNotNull(key, child);
        return child;
    }

    private Object variable(Task task, String name) {
        return engine.getTaskService().getVariable(task.getId(), name);
    }

    private Object parentVariable(ProcessInstance parent, String name) {
        return engine.getRuntimeService().getVariable(parent.getId(), name);
    }
}
