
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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class DeleteVFCNSResource extends AbstractServiceTaskProcessor {

    private static final ObjectMapper mapper = new ObjectMapper();
    private String prefix = "DCUSE_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    private static final Logger logger = LoggerFactory.getLogger(DeleteVFCNSResource.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {

        logger.info(" ***** start preProcessRequest *****");

        String resourceInputStr = Objects.toString(execution.getVariable("resourceInput"), null);
        ResourceInput resourceInput;
        try {
            resourceInput = mapper.readValue(resourceInputStr, ResourceInput.class);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }

        String globalSubscriberId = resourceInput.getGlobalSubscriberId();
        String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
        String operationId = resourceInput.getOperationId();
        String resourceModeluuid = resourceInput.getResourceModelInfo().getModelCustomizationUuid();
        String resourceInstanceId = resourceInput.getResourceInstancenUuid();


        execution.setVariable("globalSubscriberId", globalSubscriberId);
        execution.setVariable("serviceType", serviceType);
        execution.setVariable("operationId", operationId);
        execution.setVariable("resourceTemplateId", resourceModeluuid);
        execution.setVariable("resourceInstanceId", resourceInstanceId);

        logger.info(" ***** end preProcessRequest *****");
    }

    public void postProcessRequest(DelegateExecution execution) {

        logger.info(" ***** start postProcessRequest *****");

        logger.info(" ***** end postProcessRequest *****");
    }

    public void sendSyncResponse(DelegateExecution execution) {

        logger.debug(" *** sendSyncResponse *** ");

        try {
            String nsInstanceId = Objects.toString(execution.getVariable("nsInstanceId"), null);
            String operationStatus = Objects.toString(execution.getVariable("operationStatus"), null);
            // RESTResponse for main flow
            String createVFCResourceRestRsp =
                    "{\"nsInstanceId\":\"%s\",\"operationStatus\":\"%s\"}".formatted(nsInstanceId, operationStatus);
            logger.debug(" sendSyncResponse to APIH:" + "\n" + createVFCResourceRestRsp);
            sendWorkflowResponse(execution, 202, createVFCResourceRestRsp);
            execution.setVariable("sentSyncResponse", true);

        } catch (Exception ex) {
            String msg = "Exceptuion in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(" ***** Exit sendSyncResopnse *****");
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
            new DeleteVFCNSResource().preProcessRequest(execution);
        }
    }

    public static final class PostProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVFCNSResource().postProcessRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVFCNSResource().sendSyncResponse(execution);
        }
    }
}
