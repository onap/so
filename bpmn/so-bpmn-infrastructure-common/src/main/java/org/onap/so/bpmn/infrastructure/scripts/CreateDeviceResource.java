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
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.resource.ResourceRequestBuilder;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.apache.commons.lang3.StringUtils;


/** Workflow steps for device resource create. */
public class CreateDeviceResource extends AbstractServiceTaskProcessor {

    private String prefix = "CREDEVRES_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private static final Logger logger = LoggerFactory.getLogger(CreateDeviceResource.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.info(" ***** Started preProcessRequest *****");
        String msg = "";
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



            // JSONObject serviceInputParameters = new JSONObject(requestInputs)


            // Deal with recipeParams
            String recipeParamsFromWf = Objects.toString(execution.getVariable("recipeParamXsd"), null);
            String resourceName = resourceInputObj.getResourceInstanceName();
            if (isBlank(resourceName)) {
                msg = "Input resourceName is null";
                logger.error(msg);
            }
            execution.setVariable("resourceName", resourceName);
            logger.info("resourceName:" + resourceName);

            String resourceModelInvariantUuid = resourceInputObj.getResourceModelInfo().getModelInvariantUuid();
            if (isBlank(resourceModelInvariantUuid)) {
                msg = "Input resourceModelInvariantUuid is null";
                logger.error(msg);
            }
            execution.setVariable(prefix + "ResourceModelInvariantUuid", resourceModelInvariantUuid);
            logger.info("resourceModelInvariantUuid:" + resourceModelInvariantUuid);

            String resourceModelUuid = resourceInputObj.getResourceModelInfo().getModelUuid();
            if (isBlank(resourceModelUuid)) {
                msg = "Input resourceModelUuid is null";
                logger.error(msg);
            }
            execution.setVariable(prefix + "ResourceModelUuid", resourceModelUuid);
            logger.info("resourceModelUuid:" + resourceModelUuid);

            String resourceModelCustomizationUuid = resourceInputObj.getResourceModelInfo().getModelCustomizationUuid();
            if (isBlank(resourceModelCustomizationUuid)) {
                msg = "Input resourceModelCustomizationUuid is null";
                logger.error(msg);
            }
            execution.setVariable(prefix + "ResourceModelCustomizationUuid", resourceModelCustomizationUuid);
            logger.info("resourceModelCustomizationUuid:" + resourceModelCustomizationUuid);

            execution.setVariable(prefix + "serviceInstanceId", resourceInputObj.getServiceInstanceId());
            execution.setVariable("mso-request-id", requestId);

        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.debug(msg);

        }
    }

    public void checkDevType(DelegateExecution execution) {
        logger.info(" ***** Started checkDevType *****");
        try {

            JSONObject resourceInputParameters = (JSONObject) execution.getVariable(prefix + "ResourceRequestInputs");
            String devType = Objects.toString(resourceInputParameters.get("device_class"), null);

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

    private void getVNFTemplatefromSDC(DelegateExecution execution) {
        logger.info(" ***** Started getVNFTemplatefromSDC *****");
        try {
            // To do


        } catch (Exception ex) {
            String msg = "Exception in getVNFTemplatefromSDC " + ex.getMessage();
            logger.debug(msg);

        }
    }

    public void prepareVnfAndModulesCreate(DelegateExecution execution) {
        try {
            logger.trace("Inside prepareVnfAndModulesCreate of CreateDeviceResource ");

            JSONObject resourceInputParameters = (JSONObject) execution.getVariable(prefix + "ResourceRequestInputs");
            String devType = Objects.toString(resourceInputParameters.get("device_type"), null);
            String devVersion = Objects.toString(resourceInputParameters.get("device_version"), null);

            // get vnf model from SDC
            getVNFTemplatefromSDC(execution);

            VnfResource vnf = (VnfResource) execution.getVariable("vnfResource");
            Integer vnfsCreatedCount = (Integer) execution.getVariable(prefix + "VnfsCreatedCount");
            String vnfModelInfoString = null;

            if (vnf != null) {
                logger.debug("getting model info for vnf # " + vnfsCreatedCount);
                ModelInfo vnfModelInfo = vnf.getModelInfo();
                vnfModelInfoString = vnfModelInfo.toString();
            } else {
                logger.debug("vnf is null");
                vnfModelInfoString = Objects.toString(execution.getVariable("vnfModelInfo"), null);
            }

            logger.debug(" vnfModelInfoString :" + vnfModelInfoString);

            // extract cloud configuration



            execution.setVariable("cloudOwner", "");

            execution.setVariable("cloudRegionId", "");

            execution.setVariable("lcpCloudRegionId", "");

            execution.setVariable("tenantId", "");

            String sdncVersion = Objects.toString(execution.getVariable("sdncVersion"), null);
            logger.debug("sdncVersion: " + sdncVersion);

            logger.trace("Completed prepareVnfAndModulesCreate of CreateVcpeResCustService ");
        } catch (Exception ex) {
            // try error in method block
            String exceptionMessage =
                    "Bpmn error encountered in CreateDeviceResource flow. Unexpected Error from method prepareVnfAndModulesCreate() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
        }
    }

    // *******************************
    // Validate Vnf request Section -> increment count
    // *******************************
    public void validateVnfCreate(DelegateExecution execution) {

        try {
            logger.trace("Inside validateVnfCreate of CreateDeviceResource ");

            // Update Relationship between VNF to Device
            addVNFAAIRelationShip(execution);

            Integer vnfsCreatedCount = (Integer) execution.getVariable(prefix + "VnfsCreatedCount");
            vnfsCreatedCount++;

            execution.setVariable(prefix + "VnfsCreatedCount", vnfsCreatedCount);

            logger.debug(
                    " ***** Completed validateVnfCreate of CreateDeviceResource ***** " + " vnf # " + vnfsCreatedCount);
        } catch (Exception ex) {
            // try error in method block
            String exceptionMessage =
                    "Bpmn error encountered in CreateDeviceResource flow. Unexpected Error from method validateVnfCreate() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
        }
    }

    public void addVNFAAIRelationShip(DelegateExecution execution) {

        try {
            logger.trace("Inside addVNFAAIRelationShip of CreateDeviceResource ");



            logger.debug(" ***** Completed addVNFAAIRelationShip of CreateDeviceResource ***** ");
        } catch (Exception ex) {
            // try error in method block
            String exceptionMessage =
                    "Bpmn error encountered in CreateDeviceResource flow. Unexpected Error from method addVNFAAIRelationShip() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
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
            new CreateDeviceResource().sendSyncResponse(execution);
        }
    }

    public static final class CheckDevType implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateDeviceResource().checkDevType(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateDeviceResource().preProcessRequest(execution);
        }
    }

    public static final class PrepareUpdateProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("progress", "100");
            execution.setVariable("status", "finished");
            execution.setVariable("statusDescription", "Finished for the devType");
            new CreateDeviceResource().prepareUpdateProgress(execution);
        }
    }
}
