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

import static org.apache.commons.lang3.StringUtils.isEmpty;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.apache.commons.collections.CollectionUtils;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.VolumeGroup;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.Relationships;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.VfModuleBase;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.constants.Defaults;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class UpdateVfModuleVolume extends VfModuleBase {
    private static final Logger logger = LoggerFactory.getLogger(UpdateVfModuleVolume.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    /**
     * Initialize the flow's variables.
     *
     * @param execution The flow's execution instance.
     */
    private void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", "UPDVfModVol_");
        execution.setVariable("UPDVfModVol_Request", null);
        execution.setVariable("UPDVfModVol_requestInfo", null);
        execution.setVariable("UPDVfModVol_requestId", null);
        execution.setVariable("UPDVfModVol_source", null);
        execution.setVariable("UPDVfModVol_volumeInputs", null);
        execution.setVariable("UPDVfModVol_volumeGroupId", null);
        execution.setVariable("UPDVfModVol_vnfType", null);
        execution.setVariable("UPDVfModVol_serviceId", null);
        execution.setVariable("UPDVfModVol_aicCloudRegion", null);
        execution.setVariable("UPDVfModVol_tenantId", null);
        execution.setVariable("UPDVfModVol_volumeParams", null);
        execution.setVariable("UPDVfModVol_volumeGroupHeatStackId", null);
        execution.setVariable("UPDVfModVol_volumeGroupTenantId", null);
        execution.setVariable("UpdateVfModuleVolumeSuccessIndicator", false);
    }

    /**
     * Check for missing elements in the received request.
     *
     * @param execution The flow's execution instance.
     */
    @Override
    public void preProcessRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preProcessRequest(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered {}", method);

        try {
            initProcessVariables(execution);
            String request = validateRequest(execution);

            String requestInfo = getRequiredNodeXml(execution, request, "request-info");
            execution.setVariable("UPDVfModVol_requestInfo", requestInfo);
            execution.setVariable("UPDVfModVol_requestId", getRequiredNodeText(execution, requestInfo, "request-id"));
            execution.setVariable("UPDVfModVol_source", getNodeTextForce(requestInfo, "source"));

            String volumeInputs = getRequiredNodeXml(execution, request, "volume-inputs");
            execution.setVariable("UPDVfModVol_volumeInputs", volumeInputs);
            execution.setVariable("UPDVfModVol_volumeGroupId",
                    getRequiredNodeText(execution, volumeInputs, "volume-group-id"));
            execution.setVariable("UPDVfModVol_vnfType", getRequiredNodeText(execution, volumeInputs, "vnf-type"));
            execution.setVariable("UPDVfModVol_serviceId", getRequiredNodeText(execution, volumeInputs, "service-id"));
            execution.setVariable("UPDVfModVol_aicCloudRegion",
                    getRequiredNodeText(execution, volumeInputs, "aic-cloud-region"));
            execution.setVariable("UPDVfModVol_cloudOwner",
                    getRequiredNodeText(execution, volumeInputs, "cloud-owner"));
            execution.setVariable("UPDVfModVol_tenantId", getRequiredNodeText(execution, volumeInputs, "tenant-id"));

            String volumeParams = (String) utils.getNodeXml(request, "volume-params");
            execution.setVariable("UPDVfModVol_volumeParams", volumeParams);

            logger.trace("Exited {}", method);
            logger.debug("UpdateVfModuleVolume request: {}", request);
        } catch (BpmnError bpmnError) {
            throw bpmnError;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in preProcessRequest(): " + e.getMessage());
        }
    }

    /**
     * Prepare and send the synchronous response.
     *
     * @param execution The flow's execution instance.
     */
    public void sendSynchResponse(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".sendSynchResponse(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered {}", method);

        try {
            String requestInfo = Objects.toString(execution.getVariable("UPDVfModVol_requestInfo"), null);
            Object requestId = execution.getVariable("UPDVfModVol_requestId");
            Object source = execution.getVariable("UPDVfModVol_source");
            String progress = getNodeTextForce(requestInfo, "progress");
            if (progress.isEmpty()) {
                progress = "0";
            }
            String startTime = getNodeTextForce(requestInfo, "start-time");
            if (startTime.isEmpty()) {
                startTime = Long.toString(System.currentTimeMillis());
            }
            Object volumeInputs = execution.getVariable("UPDVfModVol_volumeInputs");

            String synchResponse = "\n" + "\t\t\t\t<volume-request xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "\t\t\t\t\t<request-info>\n" + "\t\t\t\t\t\t<request-id>"
                    + String.valueOf(MsoUtils.xmlEscape(requestId)) + "</request-id>\n"
                    + "\t\t\t\t\t\t<action>UPDATE_VF_MODULE_VOL</action>\n"
                    + "\t\t\t\t\t\t<request-status>IN_PROGRESS</request-status>\n" + "\t\t\t\t\t\t<progress>"
                    + String.valueOf(MsoUtils.xmlEscape(progress)) + "</progress>\n" + "\t\t\t\t\t\t<start-time>"
                    + String.valueOf(MsoUtils.xmlEscape(startTime)) + "</start-time>\n" + "\t\t\t\t\t\t<source>"
                    + String.valueOf(MsoUtils.xmlEscape(source)) + "</source>\n" + "\t\t\t\t\t</request-info>\n"
                    + "\t\t\t\t\t" + String.valueOf(volumeInputs) + "\n" + "\t\t\t\t</volume-request>\n" + "\t\t\t";

            synchResponse = utils.formatXml(synchResponse);
            sendWorkflowResponse(execution, 200, synchResponse);
            logger.debug("UpdateVfModuleVolume Synch Response: {}", synchResponse);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in sendSynchResponse(): " + e.getMessage());
        }
    }

    /**
     * Prepare a Request for querying AAI for Volume Group information using the Volume Group Id and Aic Cloud Region.
     *
     * @param execution The flow's execution instance.
     */
    public void queryAAIForVolumeGroup(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".queryAAIForVolumeGroup(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered {}", method);

        try {
            String volumeGroupId = Objects.toString(execution.getVariable("UPDVfModVol_volumeGroupId"), null);
            String aicCloudRegion = Objects.toString(execution.getVariable("UPDVfModVol_aicCloudRegion"), null);
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                    .cloudRegion(Defaults.CLOUD_OWNER.toString(), aicCloudRegion).volumeGroup(volumeGroupId));
            AAIResultWrapper wrapper = getAAIClient().get(uri);
            Optional<VolumeGroup> volumeGroup = wrapper.asBean(VolumeGroup.class);
            if (volumeGroup.isPresent()) {
                Object heatStackId = volumeGroup.get().getHeatStackId();
                execution.setVariable("UPDVfModVol_volumeGroupHeatStackId", heatStackId);
                Optional<Relationships> relationships = wrapper.getRelationships();
                if (relationships.isPresent()) {
                    List<AAIResourceUri> resourceUriList = relationships.get().getRelatedUris(Types.TENANT);
                    if (CollectionUtils.isNotEmpty(resourceUriList)) {
                        AAIResourceUri tenantUri = resourceUriList.get(0);
                        String volumeGroupTenantId =
                                tenantUri.getURIKeys().get(AAIFluentTypeBuilder.Types.TENANT.getUriParams().tenantId);
                        if (isEmpty(volumeGroupTenantId)) {
                            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                                    "Could not find Tenant Id element in Volume Group with Volume Group Id"
                                            + volumeGroupId + ", AIC Cloud Region" + aicCloudRegion);
                        }
                        execution.setVariable("UPDVfModVol_volumeGroupTenantId", volumeGroupTenantId);
                        logger.debug(
                                "Received Tenant Id: {} from AAI for Volume Group with Volume Group Id: {}, AIC Cloud Region",
                                volumeGroupTenantId, volumeGroupId, aicCloudRegion);
                    } else {
                        exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                                "Could not find Tenant Id element in Volume Group with Volume Group Id" + volumeGroupId
                                        + ", AIC Cloud Region" + aicCloudRegion);
                    }
                }
            } else {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "Volume Group" + volumeGroupId + " not found at AAI");
            }
            logger.trace("Exited {}", method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in queryAAIForVolumeGroup(): " + e.getMessage());
        }
    }

    /**
     * Prepare a Request for invoking the VnfAdapterRest subflow to do a Volume Group update.
     *
     * @param execution The flow's execution instance.
     */
    public void prepVnfAdapterRest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".prepVnfAdapterRest(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered {}", method);

        try {


            String volumeParamsXml = Objects.toString(execution.getVariable("UPDVfModVol_volumeParams"), null);
            transformParamsToEntries(volumeParamsXml);


            String messageId = execution.getVariable("mso-request-id") + "-" + System.currentTimeMillis();
            String notificationUrl = createCallbackURL(execution, "VNFAResponse", messageId);
            String useQualifiedHostName = UrnPropertiesReader.getVariable("mso.use.qualified.host", execution);
            if ("true".equals(useQualifiedHostName)) {
                notificationUrl = utils.getQualifiedHostNameForCallback(notificationUrl);
            }

            // The previous processor could not resolve the cloudOwner property.
            throw new IllegalStateException("No such property: cloudOwner for class: " + getClass().getName());
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in prepVnfAdapterRest(): " + e.getMessage());
        }
    }

    /**
     * Prepare a Request for updating the DB for this Infra request.
     *
     * @param execution The flow's execution instance.
     */
    public void prepDbInfraDbRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".prepDbInfraDbRequest(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered {}", method);

        try {
            Object requestId = execution.getVariable("UPDVfMod_requestId");

            String updateInfraRequest = "\n"
                    + "\t\t\t\t<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                    + "\t\t\t\t\t\txmlns:req=\"http://org.onap.so/requestsdb\">\n" + "\t\t\t\t\t<soapenv:Header/>\n"
                    + "\t\t\t\t\t<soapenv:Body>\n" + "\t\t\t\t\t\t<req:updateInfraRequest>\n"
                    + "\t\t\t\t\t\t\t<requestId>" + String.valueOf(MsoUtils.xmlEscape(requestId)) + "</requestId>\n"
                    + "\t\t\t\t\t\t\t<lastModifiedBy>BPEL</lastModifiedBy>\n"
                    + "\t\t\t\t\t\t\t<requestStatus>COMPLETE</requestStatus>\n"
                    + "\t\t\t\t\t\t\t<progress>100</progress>\n" + "\t\t\t\t\t\t</req:updateInfraRequest>\n"
                    + "\t\t\t\t\t</soapenv:Body>\n" + "\t\t\t\t</soapenv:Envelope>\n" + "\t\t\t";

            updateInfraRequest = utils.formatXml(updateInfraRequest);
            execution.setVariable("UPDVfModVol_updateInfraRequest", updateInfraRequest);
            logger.debug("Request for Update Infra Request:\n{}", updateInfraRequest);

            logger.debug("UpdateVfModuleVolume Request for Updating DB for Infra: {}", updateInfraRequest);
            logger.trace("Exited {}", method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildWorkflowException(execution, 1002, "Error in prepDbInfraDbRequest(): " + e.getMessage());
        }
    }

    /**
     * Build a "CompletionHandler" request.
     *
     * @param execution The flow's execution instance.
     */
    public void prepCompletionHandlerRequest(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".prepCompletionHandlerRequest(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered {}", method);

        try {
            String requestInfo = Objects.toString(execution.getVariable("UPDVfModVol_requestInfo"), null);

            String content = "\n"
                    + "\t\t\t\t<sdncadapterworkflow:MsoCompletionRequest xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t\txmlns:reqtype=\"http://org.onap/so/request/types/v1\">\n" + "\t\t\t\t\t"
                    + String.valueOf(requestInfo) + "\n"
                    + "\t\t\t\t\t<sdncadapterworkflow:mso-bpel-name>MSO_ACTIVATE_BPEL</sdncadapterworkflow:mso-bpel-name>\n"
                    + "\t\t\t\t</sdncadapterworkflow:MsoCompletionRequest>\n" + "\t\t\t";

            content = utils.formatXml(content);
            logger.debug("Request for Completion Handler:\n{}", content);
            logger.debug("UpdateVfModuleVolume Completion Handler request: {}", content);
            execution.setVariable("UPDVfModVol_CompletionHandlerRequest", content);

            logger.trace("Exited {}", method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in prepCompletionHandlerRequest(): " + e.getMessage());
        }
    }

    /**
     * Build a "FalloutHandler" request.
     *
     * @param execution The flow's execution instance.
     */
    public void prepFalloutHandler(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".prepFalloutHandler(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered {}", method);

        try {
            String requestInfo = Objects.toString(execution.getVariable("UPDVfModVol_requestInfo"), null);

            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            Object errorResponseCode = workflowException.getErrorCode();
            String errorResponseMsg = workflowException.getErrorMessage();
            Object encErrorResponseMsg = "";
            if (errorResponseMsg != null) {
                encErrorResponseMsg = errorResponseMsg;
            }

            String content = "\n"
                    + "\t\t\t\t<sdncadapterworkflow:FalloutHandlerRequest xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t\txmlns:reqtype=\"http://org.onap/so/request/types/v1\"\n"
                    + "\t\t\t\t\t\txmlns:msoservtypes=\"http://org.onap/so/request/types/v1\"\n"
                    + "\t\t\t\t\t\txmlns:structuredtypes=\"http://org.onap/so/structured/types/v1\">\n" + "\t\t\t\t\t"
                    + String.valueOf(requestInfo) + "\n" + "\t\t\t\t\t<sdncadapterworkflow:WorkflowException>\n"
                    + "\t\t\t\t\t\t<sdncadapterworkflow:ErrorMessage>"
                    + String.valueOf(MsoUtils.xmlEscape(encErrorResponseMsg)) + "</sdncadapterworkflow:ErrorMessage>\n"
                    + "\t\t\t\t\t\t<sdncadapterworkflow:ErrorCode>"
                    + String.valueOf(MsoUtils.xmlEscape(errorResponseCode)) + "</sdncadapterworkflow:ErrorCode>\n"
                    + "\t\t\t\t\t</sdncadapterworkflow:WorkflowException>\n"
                    + "\t\t\t\t</sdncadapterworkflow:FalloutHandlerRequest>\n" + "\t\t\t";
            content = utils.formatXml(content);
            logger.debug("Request for Fallout Handler:\n{}", content);
            logger.debug("UpdateVfModuleVolume Fallout request: {}", content);
            execution.setVariable("UPDVfModVol_FalloutHandlerRequest", content);

            logger.trace("Exited {}", method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildWorkflowException(execution, 1002, "Error in prepFalloutHandler(): " + e.getMessage());
        }
    }

    /**
     * Create a WorkflowException for the error case where the Tenant Id from AAI did not match the Tenant Id in the
     * incoming request.
     *
     * @param execution The flow's execution instance.
     */
    public void handleTenantIdMismatch(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".handleTenantIdMismatch(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered {}", method);

        String processKey = getProcessKey(execution);
        String volumeGroupId = Objects.toString(execution.getVariable("UPDVfModVol_volumeGroupId"), null);
        String aicCloudRegion = Objects.toString(execution.getVariable("UPDVfModVol_aicCloudRegion"), null);
        Object tenantId = execution.getVariable("UPDVfModVol_tenantId");
        Object volumeGroupTenantId = execution.getVariable("UPDVfModVol_volumeGroupTenantId");

        String errorMessage = "TenantId '" + tenantId + "' in incoming request does not match Tenant Id '"
                + volumeGroupTenantId + "' retrieved from AAI for Volume Group Id '" + volumeGroupId
                + "', AIC Cloud Region '" + aicCloudRegion + "'";

        logger.error("{} {} Error in UpdateVfModuleVol: {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                ErrorCode.UnknownError.getValue(), errorMessage);

        WorkflowException exception = new WorkflowException(processKey, 5000, errorMessage);
        execution.setVariable("WorkflowException", exception);

        logger.trace("Exited " + method);
        logger.debug("UpdateVfModuleVolume workflowException in Tenant Mismatch: " + errorMessage);
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }
}
