
/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 Huawei Technologies Co., Ltd. All rights reserved.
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
package org.onap.so.bpmn.infrastructure.scripts;

import static org.apache.commons.lang3.StringUtils.containsIgnoreCase;
import static org.apache.commons.lang3.StringUtils.isBlank;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONObject;
import org.onap.so.bpmn.common.recipe.BpmnRestClient;
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.domain.AllottedResource;
import org.onap.so.bpmn.core.domain.GroupResource;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.NetworkResource;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.domain.ResourceType;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoDeleteResourcesV1 extends ResourceRecipeProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoDeleteResourcesV1.class);
    private String prefix = "DDR_";

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    @SuppressWarnings("unchecked")
    public void preProcessRequest(DelegateExecution execution) {
        try {
            execution.setVariable("prefix", prefix);
            if (execution.getVariable("globalSubscriberId") == null) {
                execution.setVariable("globalSubscriberId", "");
            }
            if (execution.getVariable("serviceType") == null) {
                execution.setVariable("serviceType", "");
            }
            if (isBlank(value(execution, "serviceInstanceId"))) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input serviceInstanceId is null");
            }
            String callback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (isBlank(callback)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "URN_mso_workflow_sdncadapter_callback is null");
            }
            execution.setVariable("sdncCallbackUrl", callback);
            Map<String, String> parameters = (Map<String, String>) execution.getVariable("serviceInputParams");
            StringBuilder parametersXml = new StringBuilder();
            if (parameters != null) {
                parametersXml.append("<service-input-parameters>");
                for (Map.Entry<String, String> parameter : parameters.entrySet()) {
                    String parameterXml = ("\t<param>\n" + "\t\t\t\t\t\t\t<name>%s</name>\n"
                            + "\t\t\t\t\t\t\t<value>%s</value>\n" + "\t\t\t\t\t\t\t</param>\n" + "\t\t\t\t\t\t\t")
                                    .formatted(MsoUtils.xmlEscape(parameter.getKey()),
                                            MsoUtils.xmlEscape(parameter.getValue()));
                    parametersXml.append(parameterXml);
                }
                parametersXml.append("</service-input-parameters>");
            }
            execution.setVariable("siParamsXml", parametersXml.toString());
        } catch (BpmnError error) {
            throw error;
        } catch (Exception exception) {
            String message = "Exception in preProcessRequest " + exception.getMessage();
            logger.error(message, exception);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    @SuppressWarnings("unchecked")
    public void sequenceResource(DelegateExecution execution) {
        List<ImmutablePair<Resource, List<Resource>>> resources =
                (List<ImmutablePair<Resource, List<Resource>>>) execution.getVariable("deleteResourceList");
        if (resources == null) {
            resources = List.of();
        }
        ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        ModelInfo model = decomposition.getModelInfo();
        List<String> configuredSequence = resourceSequence(model.getModelName(), model.getModelUuid());
        List<Resource> ordered = new ArrayList<>();
        List<Resource> networks = new ArrayList<>();
        Map<String, Map<String, Object>> parentVnf = new HashMap<>();

        if (configuredSequence == null) {
            addDefaultSequence(resources, ordered, networks, parentVnf);
        } else {
            ListIterator<String> types = configuredSequence.listIterator(configuredSequence.size());
            while (types.hasPrevious()) {
                String type = types.previous();
                for (ImmutablePair<Resource, List<Resource>> entry : resources) {
                    Resource resource = entry.getKey();
                    if (containsIgnoreCase(resource.getModelInfo().getModelName(), type)) {
                        if (resource instanceof VnfResource) {
                            addGroups((VnfResource) resource, entry.getValue(), ordered, parentVnf);
                        }
                        ordered.add(resource);
                        if (resource instanceof NetworkResource) {
                            networks.add(resource);
                        }
                    }
                }
            }
        }

        publishSequence(execution, model.getModelName(), ordered, !networks.isEmpty());
        execution.setVariable("parentVNF", parentVnf);
        logger.debug("Delete resource sequence list: {}", ordered);
    }

    private static void addDefaultSequence(List<ImmutablePair<Resource, List<Resource>>> resources,
            List<Resource> ordered, List<Resource> networks, Map<String, Map<String, Object>> parentVnf) {
        List<Resource> vnfs = new ArrayList<>();
        List<Resource> allottedResources = new ArrayList<>();
        for (ImmutablePair<Resource, List<Resource>> entry : resources) {
            Resource resource = entry.getKey();
            if (resource instanceof VnfResource) {
                vnfs.add(resource);
                addGroups((VnfResource) resource, entry.getValue(), ordered, parentVnf);
            } else if (resource instanceof NetworkResource) {
                networks.add(resource);
            } else if (resource instanceof AllottedResource) {
                allottedResources.add(resource);
            }
        }
        ordered.addAll(allottedResources);
        ordered.addAll(networks);
        ordered.addAll(vnfs);
    }

    private static void addGroups(VnfResource vnf, List<Resource> groups, List<Resource> ordered,
            Map<String, Map<String, Object>> parentVnf) {
        String groupOrder = vnf.getGroupOrder();
        if (groupOrder == null || groupOrder.isEmpty() || groups == null) {
            return;
        }

        Map<String, Object> parent = new HashMap<>();
        parent.put("vfModelInfo", vnf.getModelInfo());
        parent.put("vnf-id", vnf.getResourceId());
        String[] types = groupOrder.split(",");
        for (int index = types.length - 1; index >= 0; index--) {
            for (Resource resource : groups) {
                GroupResource group = (GroupResource) resource;
                if (containsIgnoreCase(group.getModelInfo().getModelName(), types[index])) {
                    ordered.add(group);
                    parentVnf.put(group.getResourceId(), parent);
                }
            }
        }
    }

    public void preResourceDelete(DelegateExecution execution) {
        List<Resource> resources = sequencedResources(execution);
        int index = currentIndex(execution);
        if (resources != null && resources.size() > index) {
            Resource resource = resources.get(index);
            execution.setVariable("resourceInstanceId", resource.getResourceId());
            execution.setVariable("currentResource", resource);
        } else {
            execution.setVariable("resourceInstanceId", "");
        }
    }

    public void executeResourceDelete(DelegateExecution execution) {
        try {
            String requestId = value(execution, "msoRequestId");
            String serviceInstanceId = value(execution, "serviceInstanceId");
            String serviceType = value(execution, "serviceType");
            Resource resource = (Resource) execution.getVariable("currentResource");
            String action = "deleteInstance";
            JSONObject recipe =
                    catalogDbUtils.getResourceRecipe(execution, resource.getModelInfo().getModelUuid(), action);
            String recipeUri = recipe.getString("orchestrationUri");
            int timeout = recipe.getInt("recipeTimeout");
            String parameters = Objects.toString(recipe.get("paramXSD"), null);

            ResourceInput input = new ResourceInput();
            input.setServiceInstanceId(serviceInstanceId);
            input.setResourceInstanceName(resource.getResourceInstanceName());
            input.setResourceInstancenUuid(resource.getResourceId());
            input.setOperationId(value(execution, "operationId"));
            input.setOperationType(value(execution, "operationType"));
            input.setGlobalSubscriberId(value(execution, "globalSubscriberId"));
            input.setResourceModelInfo(resource.getModelInfo());
            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            input.setServiceModelInfo(decomposition.getModelInfo());
            input.setServiceType(serviceType);
            input.getResourceModelInfo().setModelType(resource.getResourceType().toString());
            if (resource.getResourceType() == ResourceType.GROUP) {
                addParentVnf(execution, resource, input);
            }

            new BpmnRestClient().post(recipeUrl(recipeUri), requestId, timeout, action, serviceInstanceId, serviceType,
                    input.toString(), parameters);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception exception) {
            logger.error("Error occurred within DoDeleteResourcesV1 executeResourceDelete", exception);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured during DoDeleteResourcesV1 executeResourceDelete Catalog");
        }
    }

    @SuppressWarnings("unchecked")
    private static void addParentVnf(DelegateExecution execution, Resource resource, ResourceInput input) {
        Map<String, Map<String, Object>> parentVnf =
                (Map<String, Map<String, Object>>) execution.getVariable("parentVNF");
        Map<String, Object> parent = parentVnf == null ? null : parentVnf.get(resource.getResourceId());
        if (parent != null) {
            input.setVfModelInfo((ModelInfo) parent.get("vfModelInfo"));
            input.setVnfId(Objects.toString(parent.get("vnf-id"), null));
        }
    }

    public void prepareFinishedProgressForResource(DelegateExecution execution) {
        Resource resource = (Resource) execution.getVariable("currentResource");
        String description = "The resource instance does not exist for " + resource.getModelInfo().getModelName();
        String body = ("\n"
                + "                <soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                        <soapenv:Header/>\n" + "                <soapenv:Body>\n"
                + "                    <ns:updateResourceOperationStatus>\n"
                + "                               <operType>%s</operType>\n"
                + "                               <operationId>%s</operationId>\n"
                + "                               <progress>%s</progress>\n"
                + "                               <resourceTemplateUUID>%s</resourceTemplateUUID>\n"
                + "                               <serviceId>%s</serviceId>\n"
                + "                               <status>%s</status>\n"
                + "                               <statusDescription>%s</statusDescription>\n"
                + "                    </ns:updateResourceOperationStatus>\n" + "                </soapenv:Body>\n"
                + "                </soapenv:Envelope>").formatted(escape(execution, "operationType"),
                        escape(execution, "operationId"), "100",
                        MsoUtils.xmlEscape(resource.getModelInfo().getModelCustomizationUuid()),
                        escape(execution, "serviceInstanceId"), "finished", MsoUtils.xmlEscape(description));
        String endpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
        execution.setVariable("CVFMI_dbAdapterEndpoint", endpoint);
        execution.setVariable("CVFMI_updateResOperStatusRequest", body);
    }

    public void prepareSDNCServiceDeactivateRequest(DelegateExecution execution) {
        prepareSDNCServiceRequest(execution, "deactivate");
    }

    public void prepareSDNCServiceDeleteRequest(DelegateExecution execution) {
        prepareSDNCServiceRequest(execution, "delete");
    }

    public void prepareSDNCServiceRequest(DelegateExecution execution, String action) {
        try {
            String requestId = escape(execution, "msoRequestId");
            String serviceInstanceId = escape(execution, "serviceInstanceId");
            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            ModelInfo model = decomposition.getModelInfo();
            String request =
                    ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                            + "                                                              xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\" \n"
                            + "                                                              xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                            + "                                 <sdncadapter:RequestHeader>\n"
                            + "                                    <sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                            + "                                    <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                            + "                                    <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                            + "                                    <sdncadapter:SvcOperation>service-topology-operation</sdncadapter:SvcOperation>\n"
                            + "                                    <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                            + "                                    <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                            + "                                 </sdncadapter:RequestHeader>\n"
                            + "                                 <sdncadapterworkflow:SDNCRequestData>\n"
                            + "                                     <request-information>\n"
                            + "                                        <request-id>%s</request-id>\n"
                            + "                                        <request-action>DeleteServiceInstance</request-action>\n"
                            + "                                        <source>%s</source>\n"
                            + "                                        <notification-url></notification-url>\n"
                            + "                                        <order-number></order-number>\n"
                            + "                                        <order-version></order-version>\n"
                            + "                                     </request-information>\n"
                            + "                                     <service-information>\n"
                            + "                                        <service-id>%s</service-id>\n"
                            + "                                        <subscription-service-type>%s</subscription-service-type>\n"
                            + "                                        <onap-model-information>\n"
                            + "                                             <model-invariant-uuid>%s</model-invariant-uuid>\n"
                            + "                                             <model-uuid>%s</model-uuid>\n"
                            + "                                             <model-version>%s</model-version>\n"
                            + "                                             <model-name>%s</model-name>\n"
                            + "                                        </onap-model-information>\n"
                            + "                                        <service-instance-id>%s</service-instance-id>\n"
                            + "                                        <global-customer-id>%s</global-customer-id>\n"
                            + "                                     </service-information>\n"
                            + "                                     <service-request-input>\n"
                            + "                                     </service-request-input>\n"
                            + "                                </sdncadapterworkflow:SDNCRequestData>\n"
                            + "                             </aetgt:SDNCAdapterWorkflowRequest>").formatted(requestId,
                                    serviceInstanceId, MsoUtils.xmlEscape(action), requestId,
                                    escape(execution, "source"), serviceInstanceId, escape(execution, "serviceType"),
                                    MsoUtils.xmlEscape(model.getModelInvariantUuid()),
                                    MsoUtils.xmlEscape(model.getModelUuid()),
                                    MsoUtils.xmlEscape(model.getModelVersion()),
                                    MsoUtils.xmlEscape(model.getModelName()), serviceInstanceId,
                                    escape(execution, "globalSubscriberId"));
            execution.setVariable("sdncAdapterWorkflowRequest", utils.formatXml(request.trim()));
        } catch (Exception exception) {
            String message = " Bpmn error encountered in DoDeleteResourcesV1 flow. prepareSDNCServiceRequest() - "
                    + exception.getMessage();
            logger.debug(message, exception);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    private static String escape(DelegateExecution execution, String name) {
        return MsoUtils.xmlEscape(value(execution, name));
    }

    public static final class PreResourceDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteResourcesV1().preResourceDelete(execution);
        }
    }

    public static final class ExecuteResourceDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteResourcesV1().executeResourceDelete(execution);
        }
    }

    public static final class ParseNextResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteResourcesV1().parseNextResource(execution);
        }
    }

    public static final class SequenceResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteResourcesV1().sequenceResource(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteResourcesV1().preProcessRequest(execution);
        }
    }

    public static final class PrepareFinishedProgressForResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteResourcesV1().prepareFinishedProgressForResource(execution);
        }
    }

    public static final class PrepareSDNCServiceDeactivateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteResourcesV1().prepareSDNCServiceDeactivateRequest(execution);
        }
    }

    public static final class PrepareSDNCServiceDeleteRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteResourcesV1().prepareSDNCServiceDeleteRequest(execution);
        }
    }
}
