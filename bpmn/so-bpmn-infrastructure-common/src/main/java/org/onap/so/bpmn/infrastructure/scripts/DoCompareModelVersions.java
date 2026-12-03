/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

import static org.apache.commons.lang3.StringUtils.isBlank;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Compares the resource models in the original and target service decompositions. */
public class DoCompareModelVersions extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCompareModelVersions.class);

    private String prefix = "DCMPMDV_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        try {
            execution.setVariable("prefix", prefix);
            String targetInvariant = requiredModelIdentifier(execution, "model-invariant-id-target");
            String targetVersion = requiredModelIdentifier(execution, "model-version-id-target");
            String originalInvariant = requiredModelIdentifier(execution, "model-invariant-id-original");
            String originalVersion = requiredModelIdentifier(execution, "model-version-id-original");
            if (!Objects.equals(targetInvariant, originalInvariant)) {
                rejectInput(execution,
                        "Input model-invariant-id-target and model-invariant-id-original must to be the same");
            }
            if (Objects.equals(targetVersion, originalVersion)) {
                rejectInput(execution,
                        "Input model-version-id-target and model-version-id-original must not to be the same");
            }
        } catch (Exception ex) {
            // Preserve the outer workflow error, including for validation failures.
            String message = "Exception in preProcessRequest " + ex.getMessage();
            logger.info(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    private String requiredModelIdentifier(DelegateExecution execution, String key) {
        String value = Objects.toString(execution.getVariable(key), null);
        if (isBlank(value)) {
            rejectInput(execution, "Input " + key + " is null");
        }
        return value;
    }

    private void rejectInput(DelegateExecution execution, String message) {
        logger.info(message);
        exceptionUtil.buildAndThrowWorkflowException(execution, 500, message);
    }

    public void prepareDecomposeService_Target(DelegateExecution execution) {
        prepareDecomposition(execution, "target", "Target");
    }

    public void prepareDecomposeService_Original(DelegateExecution execution) {
        prepareDecomposition(execution, "original", "Original");
    }

    private void prepareDecomposition(DelegateExecution execution, String side, String suffix) {
        try {
            String invariant = Objects.toString(execution.getVariable("model-invariant-id-" + side), null);
            String version = Objects.toString(execution.getVariable("model-version-id-" + side), null);
            // The downstream process uses modelUuid when modelVersion is empty.
            String modelInfo = "{\n" + "            \"modelInvariantUuid\":\"" + invariant + "\",\n"
                    + "            \"modelUuid\":\"" + version + "\",\n" + "            \"modelVersion\":\"\"\n"
                    + "             }";
            execution.setVariable("serviceModelInfo_" + suffix, modelInfo);
        } catch (Exception ex) {
            String message = "Bpmn error encountered in update generic e2e service flow. Unexpected Error from method "
                    + "prepareDecomposeService_" + suffix + "() - " + ex.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public void processDecomposition_Target(DelegateExecution execution) {
        processDecomposition(execution, "Target", "Unexpected Error from method ");
    }

    public void processDecomposition_Original(DelegateExecution execution) {
        processDecomposition(execution, "Original", "");
    }

    private void processDecomposition(DelegateExecution execution, String suffix, String errorPrefix) {
        try {
            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            execution.setVariable("serviceDecomposition_" + suffix, decomposition);
        } catch (Exception ex) {
            String message = "Bpmn error encountered in update generic e2e service flow. " + errorPrefix
                    + "processDecomposition_" + suffix + "() - " + ex.getMessage();
            logger.debug(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public void doCompareModelVersions(DelegateExecution execution) {
        ServiceDecomposition target = (ServiceDecomposition) execution.getVariable("serviceDecomposition_Target");
        ServiceDecomposition original = (ServiceDecomposition) execution.getVariable("serviceDecomposition_Original");
        List<Resource> targetResources = target.getServiceResources();
        List<Resource> originalResources = original.getServiceResources();
        List<Resource> additions = new ArrayList<>(targetResources);
        List<Resource> deletions = new ArrayList<>(originalResources);

        for (Resource targetResource : targetResources) {
            ModelInfo targetModel = targetResource.getModelInfo();
            String version = targetModel.getModelUuid();
            String invariant = targetModel.getModelInvariantUuid();
            String customization = targetModel.getModelCustomizationUuid();
            for (Resource originalResource : originalResources) {
                ModelInfo originalModel = originalResource.getModelInfo();
                if (Objects.equals(originalModel.getModelUuid(), version)
                        && Objects.equals(originalModel.getModelInvariantUuid(), invariant)
                        && Objects.equals(originalModel.getModelCustomizationUuid(), customization)) {
                    additions.remove(targetResource);
                    deletions.remove(originalResource);
                }
            }
        }

        execution.setVariable("addResourceList", additions);
        execution.setVariable("delResourceList", deletions);
        logger.info("addResourceList: {}", additions);
        logger.info("delResourceList: {}", deletions);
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
            new DoCompareModelVersions().preProcessRequest(execution);
        }
    }

    public static final class PrepareDecomposeServiceTarget implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareModelVersions().prepareDecomposeService_Target(execution);
        }
    }

    public static final class ProcessDecompositionTarget implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareModelVersions().processDecomposition_Target(execution);
        }
    }

    public static final class PrepareDecomposeServiceOriginal implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareModelVersions().prepareDecomposeService_Original(execution);
        }
    }

    public static final class ProcessDecompositionOriginal implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareModelVersions().processDecomposition_Original(execution);
        }
    }

    public static final class CompareModelVersions implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCompareModelVersions().doCompareModelVersions(execution);
        }
    }
}
