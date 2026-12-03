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

import java.util.List;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.so.bpmn.common.resource.ResourceRequestBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.CatalogDbUtils;
import org.onap.so.bpmn.common.scripts.CatalogDbUtilsFactory;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.infrastructure.properties.BPMNProperties;

/** Shared recipe inputs and sequencing state for resource creation and deletion. */
abstract class ResourceRecipeProcessor extends AbstractServiceTaskProcessor {
    protected ExceptionUtil exceptionUtil = new ExceptionUtil();
    protected CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();
    private JsonUtils jsonUtil = new JsonUtils();

    protected static List<String> resourceSequence(String serviceModelName, String serviceModelUuid) {
        List<String> configured = BPMNProperties.getResourceSequenceProp(serviceModelName);
        return configured == null ? ResourceRequestBuilder.getResourceSequence(serviceModelUuid) : configured;
    }

    protected static void publishSequence(DelegateExecution execution, String serviceModelName,
            List<Resource> resources, boolean containsNetwork) {
        String needsSdnc = containsNetwork ? "true"
                : BPMNProperties.getProperty("mso.workflow.custom." + serviceModelName + ".sdnc.need", "false");
        execution.setVariable("isContainsWanResource", needsSdnc);
        execution.setVariable("currentResourceIndex", 0);
        execution.setVariable("sequencedResourceList", resources);
    }

    public void parseNextResource(DelegateExecution execution) {
        int next = currentIndex(execution) + 1;
        execution.setVariable("currentResourceIndex", next);
        execution.setVariable("allResourceFinished", Boolean.toString(next >= sequencedResources(execution).size()));
    }

    protected static int currentIndex(DelegateExecution execution) {
        return ((Number) execution.getVariable("currentResourceIndex")).intValue();
    }

    @SuppressWarnings("unchecked")
    protected static List<Resource> sequencedResources(DelegateExecution execution) {
        return (List<Resource>) execution.getVariable("sequencedResourceList");
    }

    protected static String recipeUrl(String uri) {
        return BPMNProperties.getProperty("bpelURL", "http://so-bpmn-infra.onap:8081") + uri;
    }

    protected static String value(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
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

    public CatalogDbUtils getCatalogDbUtils() {
        return catalogDbUtils;
    }

    public void setCatalogDbUtils(CatalogDbUtils catalogDbUtils) {
        this.catalogDbUtils = catalogDbUtils;
    }
}
