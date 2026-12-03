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

import static org.apache.commons.lang3.StringUtils.isBlank;
import jakarta.ws.rs.NotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.resource.ResourceRequestBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.domain.CompareModelsResult;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.domain.ResourceModelInfo;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Prepares the model comparison for an existing E2E service instance and assembles its result. */
public class DoCompareModelofE2EServiceInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCompareModelofE2EServiceInstance.class);

    private String prefix = "DCMPMDSI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        requiredVariable(execution, "globalSubscriberId", "globalSubscriberId");
        requiredVariable(execution, "serviceType", "serviceType");
        requiredVariable(execution, "serviceInstanceId", "serviceInstanceId");
        String invariant = requiredVariable(execution, "modelInvariantIdTarget", "modelInvariantUuid");
        String version = requiredVariable(execution, "modelVersionIdTarget", "modelUuid");
        execution.setVariable("model-invariant-id-target", invariant);
        execution.setVariable("model-version-id-target", version);
    }

    private String requiredVariable(DelegateExecution execution, String key, String label) {
        String value = Objects.toString(execution.getVariable(key), null);
        if (isBlank(value)) {
            String message = "Input " + label + " is null";
            logger.info(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, message);
        }
        return value;
    }

    public void getServiceInstance(DelegateExecution execution) {
        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
            String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
            AAIResourcesClient resourceClient = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(serviceInstanceId));
            AAIResultWrapper result = resourceClient.get(uri, NotFoundException.class);
            ServiceInstance service = result.asBean(ServiceInstance.class).get();
            execution.setVariable("model-invariant-id-original", service.getModelInvariantId());
            execution.setVariable("model-version-id-original", service.getModelVersionId());
        } catch (BpmnError error) {
            throw error;
        } catch (NotFoundException ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 404, "Service-instance does not exist AAI");
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Internal Error in getServiceInstance: " + ex.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    public void postCompareModelVersions(DelegateExecution execution) {
        List<Resource> additions = (List<Resource>) execution.getVariable("addResourceList");
        List<Resource> deletions = (List<Resource>) execution.getVariable("delResourceList");
        List<ResourceModelInfo> addedModels = new ArrayList<>();
        List<ResourceModelInfo> deletedModels = new ArrayList<>();
        List<String> requestInputs = new ArrayList<>();

        for (Resource resource : additions) {
            addedModels.add(resourceModelInfo(resource.getModelInfo()));
            requestInputs.addAll(ResourceRequestBuilder.buildResouceRequest(resource, null, null).keySet());
        }
        for (Resource resource : deletions) {
            deletedModels.add(resourceModelInfo(resource.getModelInfo()));
        }

        CompareModelsResult result = new CompareModelsResult();
        result.setAddedResourceList(addedModels);
        result.setDeletedResourceList(deletedModels);
        result.setRequestInputs(requestInputs);
        execution.setVariable("compareModelsResult", result);
    }

    private ResourceModelInfo resourceModelInfo(ModelInfo model) {
        ResourceModelInfo resource = new ResourceModelInfo();
        resource.setResourceName(model.getModelName());
        resource.setResourceInvariantUuid(model.getModelInvariantUuid());
        resource.setResourceUuid(model.getModelUuid());
        resource.setResourceCustomizationUuid(model.getModelCustomizationUuid());
        return resource;
    }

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

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareModelofE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class GetServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareModelofE2EServiceInstance().getServiceInstance(execution);
        }
    }

    public static final class PostCompareModelVersions implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareModelofE2EServiceInstance().postCompareModelVersions(execution);
        }
    }
}
