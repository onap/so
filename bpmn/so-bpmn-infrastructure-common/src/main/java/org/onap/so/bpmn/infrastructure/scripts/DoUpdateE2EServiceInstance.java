/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

import static org.apache.commons.lang3.StringUtils.containsIgnoreCase;
import static org.apache.commons.lang3.StringUtils.isBlank;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

/** Processes resource changes and updates the E2E service instance in AAI. */
public class DoUpdateE2EServiceInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoUpdateE2EServiceInstance.class);

    private String prefix = "DUPDSI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.info(" ***** Enter DoUpdateE2EServiceInstance preProcessRequest *****");

        String msg = "";

        try {
            execution.setVariable("prefix", prefix);
            // Inputs
            // for AAI GET & PUT & SDNC assignToplology
            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null); // globalCustomerId
            logger.info(" ***** globalSubscriberId *****" + globalSubscriberId);

            // for AAI PUT & SDNC assignTopology
            String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
            logger.info(" ***** serviceType *****" + serviceType);

            // for SDNC assignTopology

            if (isBlank(globalSubscriberId)) {
                msg = "Input globalSubscriberId is null";
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            if (isBlank(serviceType)) {
                msg = "Input serviceType is null";
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            // Generated in parent for AAI
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            if (isBlank(serviceInstanceId)) {
                msg = "Input serviceInstanceId is null";
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            // user params
            String uuiRequest = Objects.toString(execution.getVariable("uuiRequest"), null);

            // target model Invariant uuid
            String modelInvariantUuid = JsonUtils.getJsonValue(uuiRequest, "service.serviceInvariantUuid");
            execution.setVariable("modelInvariantUuid", modelInvariantUuid);
            logger.info("modelInvariantUuid: " + modelInvariantUuid);

            // target model uuid
            String modelUuid = JsonUtils.getJsonValue(uuiRequest, "service.serviceUuid");
            execution.setVariable("modelUuid", modelUuid);

            logger.info("modelUuid: " + modelUuid);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.info("======== COMPLETED preProcessRequest Process ======== ");
    }


    public void preInitResourcesOperStatus(DelegateExecution execution) {

        logger.info( " ======== STARTED preInitResourcesOperStatus Process ======== ");
        try {
            String serviceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            String operationId = Objects.toString(execution.getVariable("operationId"), null);
            String operationType = Objects.toString(execution.getVariable("operationType"), null);
            String resourceTemplateUUIDs = "";
            logger.info( "Generated new operation for Service Instance serviceId:" + serviceId + " operationId:" + operationId + " operationType:" + operationType);
            serviceId = UriUtils.encode(serviceId,"UTF-8");
            execution.setVariable("serviceInstanceId", serviceId);
            execution.setVariable("operationId", operationId);
            execution.setVariable("operationType", operationType);

            List<Resource> resourceList = new ArrayList<>();
            List<Resource> addResourceList = resources(execution, "addResourceList");
            List<Resource> delResourceList = resources(execution, "delResourceList");
            resourceList.addAll(addResourceList);
            resourceList.addAll(delResourceList);
            for (Resource resource : resourceList) {
                resourceTemplateUUIDs  = resourceTemplateUUIDs + resource.getModelInfo().getModelCustomizationUuid() + ":";
            }

            String dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
            execution.setVariable("CVFMI_dbAdapterEndpoint", dbAdapterEndpoint);
            logger.info( "DB Adapter Endpoint is: " + dbAdapterEndpoint);

            String payload =
                """
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                        xmlns:ns="http://org.onap.so/requestsdb">
                        <soapenv:Header/>
                        <soapenv:Body>
                            <ns:initResourceOperationStatus xmlns:ns="http://org.onap.so/requestsdb">
                                <serviceId>%s</serviceId>
                                <operationId>%s</operationId>
                                <operationType>%s</operationType>
                                <resourceTemplateUUIDs>%s</resourceTemplateUUIDs>
                            </ns:initResourceOperationStatus>
                        </soapenv:Body>
                    </soapenv:Envelope>
                    """.formatted(MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(operationId), MsoUtils.xmlEscape(operationType), MsoUtils.xmlEscape(resourceTemplateUUIDs));

            payload = utils.formatXml(payload);
            execution.setVariable("CVFMI_initResOperStatusRequest", payload);
            logger.info( "Outgoing initResourceOperationStatus: \n" + payload);

        } catch (Exception e) {
            logger.info( "Exception Occured Processing preInitResourcesOperStatus. Exception is:\n" + e);
            execution.setVariable("CVFMI_ErrorResponse", "Error Occurred during preInitResourcesOperStatus Method:\n" + e.getMessage());
        }
        logger.info( "======== COMPLETED preInitResourcesOperStatus Process ======== ");
    }


    public void preProcessForAddResource(DelegateExecution execution) {
        logger.info(" ***** preProcessForAddResource ***** ");

        execution.setVariable("operationType", "create");

        execution.setVariable("hasResourcetoAdd", false);
        List<Resource> addResourceList = resources(execution, "addResourceList");
        if (addResourceList != null && !addResourceList.isEmpty()) {
            execution.setVariable("hasResourcetoAdd", true);
        }

        logger.info(" *** Exit preProcessForAddResource *** ");
    }

    public void postProcessForAddResource(DelegateExecution execution) {
        logger.info(" ***** postProcessForAddResource ***** ");

        execution.setVariable("operationType", "update");

        logger.info(" *** Exit postProcessForAddResource *** ");
    }

    public void preProcessForDeleteResource(DelegateExecution execution) {
        logger.info(" ***** preProcessForDeleteResource ***** ");

        execution.setVariable("operationType", "delete");

        List<Resource> delResourceList = resources(execution, "delResourceList");
        boolean hasResourcetoDelete = delResourceList != null && !delResourceList.isEmpty();
        execution.setVariable("hasResourcetoDelete", hasResourcetoDelete);

        if (hasResourcetoDelete) {
            String relationship = Objects.toString(execution.getVariable("serviceRelationShip"), null);
            JSONArray relationships = new JSONArray(relationship);
            for (Resource resource : delResourceList) {
                // Replace the temporary ID assigned during decomposition with the inventory instance ID.
                resource.setResourceId("");
                for (int i = 0; i < relationships.length(); i++) {
                    JSONObject entry = relationships.getJSONObject(i);
                    if (containsIgnoreCase(entry.optString("resourceType", null),
                            resource.getModelInfo().getModelName())) {
                        resource.setResourceId(entry.optString("resourceInstanceId", null));
                    }
                }
            }
        }

        execution.setVariable("deleteResourceList", delResourceList);

        logger.info(" *** Exit preProcessForDeleteResource *** ");
    }

    public void postProcessForDeleteResource(DelegateExecution execution) {
        logger.info(" ***** postProcessForDeleteResource ***** ");

        execution.setVariable("operationType", "update");

        logger.info(" *** Exit postProcessForDeleteResource *** ");
    }

    public void preProcessAAIPUT(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preProcessRequest(execution=" + execution.getId() + ")";
        logger.info("Entered " + method);
        String msg = "";


        // requestDetails.modelInfo.for AAI PUT servieInstanceData
        // requestDetails.requestInfo. for AAI GET/PUT serviceInstanceData
        String serviceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), null);
        String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        // aai serviceType and Role can be setted as fixed value now.
        String aaiServiceType = "E2E Service";
        String aaiServiceRole = "E2E Service";
        String modelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);

        ServiceInstance si = new ServiceInstance();
        si.setServiceInstanceId(serviceInstanceId);
        si.setServiceInstanceName(serviceInstanceName);
        si.setServiceType(aaiServiceType);
        si.setServiceRole(aaiServiceRole);
        si.setModelInvariantId(modelInvariantUuid);
        si.setModelVersionId(modelUuid);

        execution.setVariable("serviceInstanceData", si);

        logger.info("Exited " + method);
    }

    public void updateServiceInstance(DelegateExecution execution) {
        logger.info(" ***** updateServiceInstance ***** ");
        String msg = "";
        String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        try {
            ServiceInstance si = (ServiceInstance) execution.getVariable("serviceInstanceData");

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));
            client.update(uri, si);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            RollbackData rollbackData = new RollbackData();
            Object disableRollback = execution.getVariable("disableRollback");
            rollbackData.put("SERVICEINSTANCE", "disableRollback", String.valueOf(disableRollback));
            rollbackData.put("SERVICEINSTANCE", "rollbackAAI", "true");
            rollbackData.put("SERVICEINSTANCE", "serviceInstanceId", serviceInstanceId);
            rollbackData.put("SERVICEINSTANCE", "serviceType",
                    Objects.toString(execution.getVariable("serviceType"), null));
            rollbackData.put("SERVICEINSTANCE", "globalSubscriberId",
                    Objects.toString(execution.getVariable("globalSubscriberId"), null));
            execution.setVariable("rollbackData", rollbackData);

            msg = "Exception in DoCreateServiceInstance.createServiceInstance. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.info(" *** Exit createServiceInstance *** ");
    }

    public void preProcessRollback(DelegateExecution execution) {
        logger.info(" ***** preProcessRollback ***** ");
        try {

            Object workflowException = execution.getVariable("WorkflowException");

            if (workflowException instanceof WorkflowException) {
                logger.info("Prev workflowException: " + ((WorkflowException) workflowException).getErrorMessage());
                execution.setVariable("prevWorkflowException", workflowException);
                // execution.setVariable("WorkflowException", null);
            }
        } catch (BpmnError e) {
            logger.info("BPMN Error during preProcessRollback");
        } catch (Exception ex) {
            String msg = "Exception in preProcessRollback. " + ex.getMessage();
            logger.info(msg);
        }
        logger.info(" *** Exit preProcessRollback *** ");
    }

    public void postProcessRollback(DelegateExecution execution) {
        logger.info(" ***** postProcessRollback ***** ");
        String msg = "";
        try {
            Object workflowException = execution.getVariable("prevWorkflowException");
            if (workflowException instanceof WorkflowException) {
                logger.info("Setting prevException to WorkflowException: ");
                execution.setVariable("WorkflowException", workflowException);
            }
            execution.setVariable("rollbackData", null);
        } catch (BpmnError b) {
            logger.info("BPMN Error during postProcessRollback");
            throw b;
        } catch (Exception ex) {
            msg = "Exception in postProcessRollback. " + ex.getMessage();
            logger.info(msg);
        }
        logger.info(" *** Exit postProcessRollback *** ");
    }


    public void postConfigRequest(Object execution) {
        // Kept as a no-op for deployed workflow definitions.
    }


    @SuppressWarnings("unchecked")
    private static List<Resource> resources(DelegateExecution execution, String name) {
        return (List<Resource>) execution.getVariable(name);
    }

    public static class Prepare implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static class PrepareStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().preInitResourcesOperStatus(execution);
        }
    }

    public static class PrepareAdd implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().preProcessForAddResource(execution);
        }
    }

    public static class CompleteAdd implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().postProcessForAddResource(execution);
        }
    }

    public static class PrepareDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().preProcessForDeleteResource(execution);
        }
    }

    public static class CompleteDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().postProcessForDeleteResource(execution);
        }
    }

    public static class PrepareInventoryUpdate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().preProcessAAIPUT(execution);
        }
    }

    public static class UpdateInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().updateServiceInstance(execution);
        }
    }

    public static class PrepareRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().preProcessRollback(execution);
        }
    }

    public static class CompleteRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().postProcessRollback(execution);
        }
    }

    public static class CompleteConfiguration implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateE2EServiceInstance().postConfigRequest(execution);
        }
    }

}
