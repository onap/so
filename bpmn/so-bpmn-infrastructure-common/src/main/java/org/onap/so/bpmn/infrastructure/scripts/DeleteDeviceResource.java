/*-
 * ============LICENSE_START=======================================================
 * OPENECOMP - SO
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

import java.util.Objects;
import org.json.JSONObject;
import static org.apache.commons.lang3.StringUtils.isBlank;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.aai.domain.yang.Device;
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.resource.ResourceRequestBuilder;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.apache.commons.lang3.StringUtils;


/** Workflow steps for device resource delete. */
public class DeleteDeviceResource extends AbstractServiceTaskProcessor {

    private String prefix = "DELDEVRES_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private static final Logger logger = LoggerFactory.getLogger(DeleteDeviceResource.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.info(" ***** Started preProcessRequest *****");
        try {

            // get bpmn inputs from resource request.
            String requestId = Objects.toString(execution.getVariable("mso-request-id"), null);
            String requestAction = Objects.toString(execution.getVariable("requestAction"), null);
            logger.info("The requestAction is: " + requestAction);
            String recipeParamsFromRequest = Objects.toString(execution.getVariable("recipeParams"), null);
            logger.info("The recipeParams is: " + recipeParamsFromRequest);
            String resourceInput = Objects.toString(execution.getVariable("resourceInput"), null);
            logger.info("The resourceInput is: " + resourceInput);
            // Get ResourceInput Object
            ResourceInput resourceInputObj = ResourceRequestBuilder.getJsonObject(resourceInput, ResourceInput.class);
            execution.setVariable(prefix + "ResourceInput", resourceInputObj);
            String resourceInputPrameters = resourceInputObj.getResourceParameters();
            String inputParametersJson = jsonUtil.getJsonValue(resourceInputPrameters, "requestInputs");
            JSONObject inputParameters = new JSONObject(inputParametersJson);
            execution.setVariable(prefix + "ResourceRequestInputs", inputParameters);

            // Deal with recipeParams
            String recipeParamsFromWf = Objects.toString(execution.getVariable("recipeParamXsd"), null);
            String resourceName = resourceInputObj.getResourceInstanceName();

            String resourceInstanceId = resourceInputObj.getResourceInstancenUuid();
            String deviceId = resourceInstanceId;
            execution.setVariable(prefix + "DeviceId", deviceId);

            getDeviceInAAI(execution);

            execution.setVariable(prefix + "serviceInstanceId", resourceInputObj.getServiceInstanceId());
            execution.setVariable("mso-request-id", requestId);

        } catch (Exception ex) {
            String msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.debug(msg);

        }
    }

    private void getDeviceInAAI(DelegateExecution execution) {
        logger.info(" ***** Started getDeviceInAAI *****");
        try {
            String deviceId = Objects.toString(execution.getVariable(prefix + "DeviceId"), null);

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().device(deviceId));
            Device dev = client.get(uri).asBean(Device.class).get();

            String devClass = dev.getClass().toString();
            execution.setVariable(prefix + "DeviceClass", devClass);
            logger.debug(" DeviceClass is: " + devClass);

        } catch (Exception ex) {
            String msg = "Exception in getDeviceInAAI " + ex.getMessage();
            logger.debug(msg);

        }

        logger.info(" ***** Exit getDeviceInAAI *****");
    }

    public void checkDevType(DelegateExecution execution) {
        logger.info(" ***** Started checkDevType *****");
        try {

            String devType = Objects.toString(execution.getVariable(prefix + "DeviceClass"), null);

            if (StringUtils.isBlank(devType)) {
                devType = "OTHER";
            }

            execution.setVariable("device_class", devType);

        } catch (Exception ex) {
            String msg = "Exception in checkDevType " + ex.getMessage();
            logger.debug(msg);

        }
    }

    private void setProgressUpdateVariables(DelegateExecution execution, String body) {
        Object dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
        execution.setVariable("CVFMI_dbAdapterEndpoint", dbAdapterEndpoint);
        execution.setVariable("CVFMI_updateResOperStatusRequest", body);
    }

  public void prepareUpdateProgress(DelegateExecution execution) {
		logger.info(" ***** Started prepareUpdateProgress *****");
		ResourceInput resourceInputObj = (ResourceInput) execution.getVariable(prefix + "ResourceInput");
		String operType = resourceInputObj.getOperationType();
		String resourceCustomizationUuid = resourceInputObj.getResourceModelInfo().getModelCustomizationUuid();
		String serviceInstanceId = resourceInputObj.getServiceInstanceId();
		String modelName = resourceInputObj.getResourceModelInfo().getModelName();
		String operationId = resourceInputObj.getOperationId();
		String progress = Objects.toString(execution.getVariable("progress"), null);
		String status = Objects.toString(execution.getVariable("status"), null);
		String statusDescription = Objects.toString(execution.getVariable("statusDescription"), null);

		String body = """
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                            xmlns:ns="http://org.onap.so/requestsdb">
                            <soapenv:Header/>
                    <soapenv:Body>
                        <ns:updateResourceOperationStatus>
                                   <operType>%s</operType>
                                   <operationId>%s</operationId>
                                   <progress>%s</progress>
                                   <resourceTemplateUUID>%s</resourceTemplateUUID>
                                   <serviceId>%s</serviceId>
                                   <status>%s</status>
                                   <statusDescription>%s</statusDescription>
                        </ns:updateResourceOperationStatus>
                    </soapenv:Body>
                    </soapenv:Envelope>
                    """.formatted(operType, operationId, progress, resourceCustomizationUuid, serviceInstanceId, status, statusDescription).stripTrailing();

		setProgressUpdateVariables(execution, body);
		logger.info(" ***** Exit prepareUpdateProgress *****");
	}

    public void getVNFTemplatefromSDC(DelegateExecution execution) {
        logger.info(" ***** Started getVNFTemplatefromSDC *****");
        try {
            // To do


        } catch (Exception ex) {
            String msg = "Exception in getVNFTemplatefromSDC " + ex.getMessage();
            logger.debug(msg);

        }
    }

    public void postVNFInfoProcess(DelegateExecution execution) {
        logger.info(" ***** Started postVNFInfoProcess *****");
        try {
            // To do


        } catch (Exception ex) {
            String msg = "Exception in postVNFInfoProcess " + ex.getMessage();
            logger.debug(msg);

        }
    }

    public void sendSyncResponse(DelegateExecution execution) {
        logger.debug(" *** sendSyncResponse *** ");

        try {
            String operationStatus = "finished";
            // RESTResponse for main flow
            String resourceOperationResp = "{\"operationStatus\":\"%s\"}".formatted(operationStatus);
            logger.debug(" sendSyncResponse to APIH:" + "\n" + resourceOperationResp);
            sendWorkflowResponse(execution, 202, resourceOperationResp);
            execution.setVariable("sentSyncResponse", true);

        } catch (Exception ex) {
            String msg = "Exceptuion in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);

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

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteDeviceResource().sendSyncResponse(execution);
        }
    }

    public static final class CheckDevType implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteDeviceResource().checkDevType(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteDeviceResource().preProcessRequest(execution);
        }
    }

    public static final class PrepareUpdateProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("progress", "100");
            execution.setVariable("status", "finished");
            execution.setVariable("statusDescription", "Finished for the devType");
            new DeleteDeviceResource().prepareUpdateProgress(execution);
        }
    }
}
