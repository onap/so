/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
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

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.infrastructure.workflow.service.ServicePluginFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Compares the UUI inputs for the original and desired service instances. */
public class DoCompareServiceInstanceData extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCompareServiceInstanceData.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> requestType = new TypeReference<>() {};

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        try {
            for (String key : List.of("serviceInstanceData-original", "serviceInstanceId", "uuiRequest",
                    "model-invariant-id-original", "model-version-id-original", "msoRequestId")) {
                if (execution.getVariable(key) == null) {
                    String message = "Input" + key + "is null";
                    logger.info(message);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 500, message);
                }
            }
        } catch (Exception ex) {
            String message = "Exception in preProcessRequest " + ex.getMessage();
            logger.info(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public void prepareDecomposeService_Original(DelegateExecution execution) {
        try {
            String invariant = Objects.toString(execution.getVariable("model-invariant-id-original"), null);
            String version = Objects.toString(execution.getVariable("model-version-id-original"), null);
            // The downstream process uses modelUuid when modelVersion is empty.
            String modelInfo = "{\n" + "            \"modelInvariantUuid\":\"" + invariant + "\",\n"
                    + "            \"modelUuid\":\"" + version + "\",\n" + "            \"modelVersion\":\"\"\n"
                    + "             }";
            execution.setVariable("serviceModelInfo_Original", modelInfo);
        } catch (Exception ex) {
            String message = "Bpmn error encountered in update generic e2e service flow. Unexpected Error from method "
                    + "prepareDecomposeService_Original() - " + ex.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public void processDecomposition_Original(DelegateExecution execution) {
        try {
            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            execution.setVariable("serviceDecomposition_Original", decomposition);
        } catch (Exception ex) {
            String message = "Bpmn error encountered in update generic e2e service flow. "
                    + "processDecomposition_Original() - " + ex.getMessage();
            logger.debug(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    @SuppressWarnings("unchecked")
    public void doCompareUuiRquestInput(DelegateExecution execution) {
        String targetRequest = Objects.toString(execution.getVariable("uuiRequest"), null);
        Map<String, Object> targetParameters = serviceParameters(targetRequest);
        Map<String, Object> targetInputs = (Map<String, Object>) targetParameters.get("requestInputs");
        List<Map<String, Object>> targetResources = (List<Map<String, Object>>) targetParameters.get("resources");

        ServiceInstance originalService = (ServiceInstance) execution.getVariable("serviceInstanceData-original");
        String originalRequest = originalService.getInputParameters();
        Map<String, Object> originalParameters = serviceParameters(originalRequest);
        Map<String, Object> originalInputs = (Map<String, Object>) originalParameters.get("requestInputs");
        List<Map<String, Object>> originalResources = (List<Map<String, Object>>) originalParameters.get("resources");

        List<Map<String, Object>> added = findResourceListIncluded(targetResources, originalResources);
        Map<String, Object> addedInputs = requestInputsIncluded(added, targetInputs, targetParameters);
        execution.setVariable("uuiRequest", writeChangedRequest(targetRequest, added, addedInputs));

        List<Map<String, Object>> deleted = findResourceListIncluded(originalResources, targetResources);
        Map<String, Object> deletedInputs = requestInputsIncluded(deleted, originalInputs, originalParameters);
        execution.setVariable("uuiRequest-del", writeChangedRequest(originalRequest, deleted, deletedInputs));

        execution.setVariable("addResourceList", findResourceList(added, execution));
        execution.setVariable("delResourceList", findResourceList(deleted, execution));
    }

    private List<Resource> findResourceList(List<Map<String, Object>> requestResources, DelegateExecution execution) {
        Set<Object> customizationIds = new HashSet<>();
        for (Map<String, Object> resource : requestResources) {
            // Existing UUI comparison reads the historical spelling of this field.
            customizationIds.add(resource.get("rsourceCustomizationUuid"));
        }
        ServiceDecomposition original = (ServiceDecomposition) execution.getVariable("serviceDecomposition_Original");
        Set<Resource> matchingResources = new HashSet<>();
        for (Resource resource : original.getServiceResources()) {
            if (customizationIds.contains(resource.getModelInfo().getModelCustomizationUuid())) {
                matchingResources.add(resource);
            }
        }
        return new ArrayList<>(matchingResources);
    }

    private String writeChangedRequest(String request, List<Map<String, Object>> resources,
            Map<String, Object> requestInputs) {
        Map<String, Object> service = serviceObject(request);
        Map<String, Object> parameters = serviceParameters(service);
        parameters.put("resources", resources);
        parameters.put("requestInputs", requestInputs);
        return ServicePluginFactory.getJsonString(service);
    }

    private Map<String, Object> requestInputsIncluded(List<Map<String, Object>> resources, Map<String, Object> inputs,
            Map<String, Object> parameters) {
        Set<String> resourceNames = new HashSet<>();
        for (Map<String, Object> resource : resources) {
            resourceNames.add(Objects.requireNonNull((String) resource.get("resourceName")));
        }

        Map<String, Object> changedInputs = new HashMap<>();
        for (String key : inputs.keySet()) {
            String resourceName = key.split("_")[0];
            if (resourceNames.contains(resourceName)) {
                changedInputs.put(key, parameters.get(key));
            }
        }
        return changedInputs;
    }

    private List<Map<String, Object>> findResourceListIncluded(List<Map<String, Object>> target,
            List<Map<String, Object>> original) {
        List<Map<String, Object>> changedResources = new ArrayList<>();
        for (Map<String, Object> resource : target) {
            if (isNewResourceInstance(resource, original)) {
                changedResources.add(resource);
            }
        }
        return changedResources;
    }

    private boolean isNewResourceInstance(Map<String, Object> target, List<Map<String, Object>> original) {
        String targetName = Objects.toString(target.get("resourceName"), null);
        String targetIndex = Objects.toString(target.get("resourceIndex"), null);
        boolean isNew = true;
        for (Map<String, Object> resource : original) {
            String originalName = Objects.toString(resource.get("resourceName"), null);
            String originalIndex = Objects.toString(resource.get("resourceIndex"), null);
            if (targetName.equals(originalName)
                    && (targetIndex == null || originalIndex == null || targetIndex.equals(originalIndex))) {
                isNew = false;
            }
        }
        return isNew;
    }

    private Map<String, Object> serviceParameters(String request) {
        return serviceParameters(serviceObject(request));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> serviceParameters(Map<String, Object> service) {
        return (Map<String, Object>) service.get("parameters");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> serviceObject(String request) {
        Map<String, Object> body = null;
        try {
            body = objectMapper.readValue(request, requestType);
        } catch (IOException ex) {
            logger.error("Could not parse service instance input parameters", ex);
        }
        return (Map<String, Object>) body.get("service");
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
            new DoCompareServiceInstanceData().preProcessRequest(execution);
        }
    }

    public static final class PrepareDecomposeServiceOriginal implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareServiceInstanceData().prepareDecomposeService_Original(execution);
        }
    }

    public static final class ProcessDecompositionOriginal implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareServiceInstanceData().processDecomposition_Original(execution);
        }
    }

    public static final class CompareUuiRequestInput implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareServiceInstanceData().doCompareUuiRquestInput(execution);
        }
    }
}
