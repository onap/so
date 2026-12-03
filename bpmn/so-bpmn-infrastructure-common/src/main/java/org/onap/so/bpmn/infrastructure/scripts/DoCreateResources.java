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
 * Licensed under the Apache License, Version 2.0 (the "License")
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
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.http.HttpResponse;
import org.apache.http.util.EntityUtils;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.camunda.bpm.engine.runtime.Execution;
import org.json.JSONObject;
import org.onap.so.bpmn.common.recipe.BpmnRestClient;
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.resource.InstanceResourceList;
import org.onap.so.bpmn.common.resource.ResourceRequestBuilder;
import org.onap.so.bpmn.core.domain.AllottedResource;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.NetworkResource;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.domain.ResourceType;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Sequences model resources and invokes their create recipes. */
public class DoCreateResources extends ResourceRecipeProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateResources.class);
    private static final String CREATE = "createInstance";
    private static final Type RECIPE_RESPONSE_TYPE = new TypeToken<Map<String, String>>() {}.getType();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        List<?> resources = (List<?>) execution.getVariable("addResourceList");
        if (resources == null) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input addResourceList is null");
        } else if (resources.isEmpty()) {
            logger.info("No resource in addResourceList");
        }
    }

    @SuppressWarnings("unchecked")
    public void sequenceResoure(DelegateExecution execution) {
        String request = value(execution, "uuiRequest");
        String modelUuid = JsonUtils.getJsonValue(request, "service.serviceUuid");
        String decomposition = value(execution, "serviceDecomposition");
        String modelName = JsonUtils.getJsonValue(decomposition, "serviceResources.modelInfo.modelName");

        List<Resource> additions = (List<Resource>) execution.getVariable("addResourceList");
        if (additions == null) {
            additions = List.of();
        }
        List<Resource> ordered = new ArrayList<>();
        List<NetworkResource> networks = new ArrayList<>();
        List<String> catalogSequence = resourceSequence(modelName, modelUuid);
        if (catalogSequence != null) {
            for (String resourceType : catalogSequence) {
                for (Resource resource : additions) {
                    if (containsIgnoreCase(resource.getModelInfo().getModelName(), resourceType)) {
                        if (resource.getResourceType() == ResourceType.VNF && resource instanceof VnfResource) {
                            ordered.addAll(
                                    InstanceResourceList.getInstanceResourceList((VnfResource) resource, request));
                        } else {
                            ordered.add(resource);
                        }
                        if (resource instanceof NetworkResource) {
                            networks.add((NetworkResource) resource);
                        }
                    }
                }
            }
        } else {
            List<AllottedResource> allotted = new ArrayList<>();
            for (Resource resource : additions) {
                if (resource instanceof VnfResource) {
                    ordered.addAll(InstanceResourceList.getInstanceResourceList((VnfResource) resource, request));
                } else if (resource instanceof NetworkResource) {
                    networks.add((NetworkResource) resource);
                } else if (resource instanceof AllottedResource) {
                    allotted.add((AllottedResource) resource);
                }
            }
            ordered.addAll(networks);
            ordered.addAll(allotted);
        }
        publishSequence(execution, modelName, ordered, !networks.isEmpty());
    }

    public void prepareServiceTopologyRequest(DelegateExecution execution) {
        String decomposition = value(execution, "serviceDecomposition");
        execution.setVariable("operationType", "create");
        execution.setVariable("resourceType", "");
        execution.setVariable("modelInvariantUuid",
                JsonUtils.getJsonValue(decomposition, "serviceResources.modelInfo.modelInvariantUuid"));
        execution.setVariable("modelUuid",
                JsonUtils.getJsonValue(decomposition, "serviceResources.modelInfo.modelUuid"));
        execution.setVariable("serviceModelName",
                JsonUtils.getJsonValue(decomposition, "serviceResources.modelInfo.modelName"));
    }

    public void getCurrentResoure(DelegateExecution execution) {
        Resource resource = sequencedResources(execution).get(currentIndex(execution));
        execution.setVariable("resourceType", resource.getModelInfo().getModelName());
    }

    @SuppressWarnings("unchecked")
    public void prepareResourceRecipeRequest(DelegateExecution execution) {
        ResourceInput input = new ResourceInput();
        input.setResourceInstanceName(value(execution, "resourceType") + "_" + value(execution, "serviceInstanceName"));
        input.setGlobalSubscriberId(value(execution, "globalSubscriberId"));
        input.setServiceType(value(execution, "serviceType"));
        input.setServiceInstanceId(value(execution, "serviceInstanceId"));
        input.setOperationId(value(execution, "operationId"));
        input.setOperationType(CREATE);

        Resource resource = sequencedResources(execution).get(currentIndex(execution));
        input.setResourceModelInfo(resource.getModelInfo());
        input.getResourceModelInfo().setModelType(resource.getResourceType().toString());
        if (resource.getResourceType() == ResourceType.VNF) {
            execution.setVariable("vfModelInfo", resource.getModelInfo());
        }
        input.setVfModelInfo((ModelInfo) execution.getVariable("vfModelInfo"));
        String vnfId = value(execution, "vnf-id");
        if (vnfId != null) {
            input.setVnfId(vnfId);
        }

        ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        input.setServiceModelInfo(decomposition.getModelInfo());
        String request = value(execution, "uuiRequest");
        String parameters = JsonUtils.getJsonValue(request, "service.parameters");
        Map<String, Object> current = (Map<String, Object>) execution.getVariable("currentVFData");
        if (current == null) {
            current = new HashMap<>();
        }
        input.setResourceParameters(ResourceRequestBuilder.buildResourceRequestParameters((Execution) execution,
                resource, parameters, current));
        input.setRequestsInputs(request);
        execution.setVariable("resourceInput", input.toString());
        execution.setVariable("resourceModelUUID", input.getResourceModelInfo().getModelUuid());
        execution.setVariable("currentVFData", current);
    }

    public void executeResourceRecipe(DelegateExecution execution) {
        try {
            String requestId = value(execution, "msoRequestId");
            String instanceId = value(execution, "serviceInstanceId");
            String serviceType = value(execution, "serviceType");
            String input = value(execution, "resourceInput");
            String modelUuid = value(execution, "resourceModelUUID");
            JSONObject recipe = catalogDbUtils.getResourceRecipe(execution, modelUuid, CREATE);
            if (recipe == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "Resource receipe is not found for resource modeluuid: " + modelUuid);
                return;
            }

            String uri = recipeUrl(recipe.getString("orchestrationUri"));
            int timeout = recipe.getInt("recipeTimeout");
            String xsd = Objects.toString(recipe.get("paramXSD"), null);
            HttpResponse response =
                    new BpmnRestClient().post(uri, requestId, timeout, CREATE, instanceId, serviceType, input, xsd);

            Resource resource = sequencedResources(execution).get(currentIndex(execution));
            if (resource.getResourceType() == ResourceType.VNF) {
                int status = response.getStatusLine().getStatusCode();
                if (status >= 200 && status < 300) {
                    String content = EntityUtils.toString(response.getEntity(), "UTF-8");
                    if (content != null) {
                        Gson gson = new Gson();
                        Map<String, String> envelope = gson.fromJson(content, RECIPE_RESPONSE_TYPE);
                        Map<String, String> result = gson.fromJson(envelope.get("response"), RECIPE_RESPONSE_TYPE);
                        execution.setVariable("vnf-id", result.get("vnf-id"));
                    }
                }
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            logger.debug("Error in DoCreateResources.executeResourceRecipe", ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured during DoCreateResources executeResourceRecipe Catalog");
        }
    }

    public void postConfigRequest(DelegateExecution execution) {
        ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        List<VnfResource> vnfs = decomposition.getVnfResources();
        if (vnfs != null) {
            for (VnfResource resource : vnfs) {
                resource.setOrchestrationStatus("Active");
            }
        }
        execution.setVariable("serviceDecomposition", decomposition);
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateResources().preProcessRequest(execution);
        }
    }

    public static final class PostConfigRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateResources().postConfigRequest(execution);
        }
    }

    public static final class SequenceResoure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateResources().sequenceResoure(execution);
        }
    }

    public static final class ParseNextResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateResources().parseNextResource(execution);
        }
    }

    public static final class GetCurrentResoure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateResources().getCurrentResoure(execution);
        }
    }

    public static final class PrepareResourceRecipeRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateResources().prepareResourceRecipeRequest(execution);
        }
    }

    public static final class ExecuteResourceRecipe implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateResources().executeResourceRecipe(execution);
        }
    }

    public static final class PrepareServiceTopologyRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateResources().prepareServiceTopologyRequest(execution);
        }
    }
}
