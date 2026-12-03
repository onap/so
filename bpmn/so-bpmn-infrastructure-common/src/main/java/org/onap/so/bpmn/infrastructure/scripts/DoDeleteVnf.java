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

package org.onap.so.bpmn.infrastructure.scripts;

import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoDeleteVnf extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoDeleteVnf.class);
    private String prefix = "DoDVNF_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);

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

    public VidUtils getVidUtils() {
        return vidUtils;
    }

    public void setVidUtils(VidUtils vidUtils) {
        this.vidUtils = vidUtils;
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        execution.setVariable("DoDVNF_SuccessIndicator", false);
        execution.setVariable("DoDVNF_vnfInUse", false);
        try {
            execution.setVariable("DoDVNF_vnfId", Objects.toString(execution.getVariable("vnfId"), null));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.debug("Error in DoDeleteVnf PreProcessRequest", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DoDeleteVnf PreProcessRequest");
        }
    }

    public void getVnf(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            AAIResourcesClient client = new AAIResourcesClient();
            String vnfId = Objects.toString(execution.getVariable("vnfId"), null);
            AAIResourceUri uri = uri(vnfId);
            boolean exists = client.exists(uri);
            execution.setVariable("GENGV_FoundIndicator", exists);
            if (exists) {
                AAIResultWrapper response = client.get(uri.depth(Depth.ONE));
                var relationships = response.getRelationships();
                if (relationships.isPresent() && (!relationships.get().getRelatedUris(Types.CLOUD_REGION).isEmpty()
                        || !relationships.get().getRelatedUris(Types.L3_NETWORK).isEmpty())) {
                    execution.setVariable("DoDVNF_vnfInUse", true);
                }
                GenericVnf vnf = response.asBean(GenericVnf.class).get();
                if (vnf.getVfModules() != null && vnf.getVfModules().getVfModule() != null
                        && !vnf.getVfModules().getVfModule().isEmpty()) {
                    execution.setVariable("DoDVNF_vnfInUse", true);
                }
            }
        } catch (Exception error) {
            logger.debug("Error in DoDeleteVnf getVnf", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DoDeleteVnf getVnf Process");
        }
    }

    public void deleteVnf(DelegateExecution execution) {
        try {
            String vnfId = Objects.toString(execution.getVariable("DoDVNF_vnfId"), null);
            new AAIResourcesClient().delete(uri(vnfId));
        } catch (Exception error) {
            logger.debug("Error in DoDeleteVnf deleteVnf", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DoDeleteVnf deleteVnf Process");
        }
    }

    private static AAIResourceUri uri(String vnfId) {
        return AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId));
    }

    public static class Prepare implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVnf().preProcessRequest(execution);
        }
    }

    public static class QueryInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVnf().getVnf(execution);
        }
    }

    public static class InUse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().buildAndThrowWorkflowException(execution, 5000,
                    "Can't Delete Generic Vnf. Generic Vnf is still in use.");
        }
    }

    public static class DeleteInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVnf().deleteVnf(execution);
        }
    }
}
