/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ Copyright (C) 2017 AT&T Intellectual
 * Property. All rights reserved. ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================ Licensed under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.vcpe.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;
import jakarta.ws.rs.core.UriBuilder;
import java.util.Objects;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.AllottedResourceUtils;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Common inventory and SDNC tasks used to create a BRG or TXC allotted resource. */
public abstract class CreateAllottedResource extends AbstractServiceTaskProcessor {
    private final Logger logger = LoggerFactory.getLogger(getClass());
    private final String resourceType;
    private final String createAction;
    private final String deleteAction;
    private String prefix;
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    protected CreateAllottedResource(String prefix, String resourceType, String resourceName) {
        this.prefix = prefix;
        this.resourceType = resourceType;
        createAction = "Create" + resourceName + "Instance";
        deleteAction = "Delete" + resourceName + "Instance";
    }

    public void preProcessRequest(DelegateExecution execution) {
        try {
            execution.setVariable("prefix", prefix);
            readRequiredProperty(execution, "mso.workflow.sdncadapter.callback", "sdncCallbackUrl");
            readRequiredProperty(execution, "mso.workflow.sdnc.replication.delay", "sdncReplDelay");
            requireInput(execution, "serviceInstanceId");
            requireInput(execution, "parentServiceInstanceId");
            requireInput(execution, "allottedResourceModelInfo");
            validateResourceInputs(execution);
            requireInput(execution, "brgWanMacAddress");
            requireInput(execution, "allottedResourceRole");
            requireInput(execution, "allottedResourceType");
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            reportError(execution, "Exception in preProcessRequest ", error);
        }
    }

    private void readRequiredProperty(DelegateExecution execution, String property, String variable) {
        String value = UrnPropertiesReader.getVariable(property, execution);
        if (isBlank(value)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, property + " is null");
        }
        execution.setVariable(variable, value);
    }

    protected final void requireInput(DelegateExecution execution, String variable) {
        if (isBlank((String) execution.getVariable(variable))) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input " + variable + " is null");
        }
    }

    protected void validateResourceInputs(DelegateExecution execution) {}

    protected final void lookupServiceInstance(DelegateExecution execution, boolean parent) {
        try {
            String id = (String) execution.getVariable(parent ? "parentServiceInstanceId" : "serviceInstanceId");
            AAIResourceUri uri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(id));
            if (new AAIResourcesClient().exists(uri)) {
                if (parent) {
                    execution.setVariable("PSI_resourceLink", uri);
                } else {
                    execution.setVariable("CSI_resourceLink", uri.build().toString());
                }
            } else {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Service instance was not found in aai");
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            String method = parent ? "getParentServiceInstance" : "getServiceInstance";
            reportError(execution, "Exception in " + method + ". ", error);
        }
    }

    public void getAaiAR(DelegateExecution execution) {
        String arType = (String) execution.getVariable("allottedResourceType");
        String arRole = (String) execution.getVariable("allottedResourceRole");
        String status = new AllottedResourceUtils(this).getAROrchStatus(execution);
        if (status == null) {
            return;
        }
        if ("true".equals(execution.getVariable("failExists"))) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                    "Allotted resource " + arType + " with Role " + arRole + " already exists");
        } else if ("Active".equals(status)) {
            execution.setVariable("foundActiveAR", true);
        } else {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Allotted Resource " + arType + " with Role "
                    + arRole + " already exists in an incomplete state -" + status);
        }
    }

    public void createAaiAR(DelegateExecution execution) {
        String allottedResourceId = (String) execution.getVariable("allottedResourceId");
        if (isBlank(allottedResourceId)) {
            allottedResourceId = UUID.randomUUID().toString();
            execution.setVariable("allottedResourceId", allottedResourceId);
        }

        try {
            AAIResourceUri parentUri = (AAIResourceUri) execution.getVariable("PSI_resourceLink");
            AAIResourceUri resourceUri = AAIUriFactory.createResourceFromParentURI(parentUri,
                    Types.ALLOTTED_RESOURCE.getFragment(allottedResourceId));
            execution.setVariable("aaiARPath", resourceUri.build().toString());

            String modelInfo = (String) execution.getVariable("allottedResourceModelInfo");
            AllottedResource resource = new AllottedResource();
            resource.setId(allottedResourceId);
            resource.setType((String) execution.getVariable("allottedResourceType"));
            resource.setRole((String) execution.getVariable("allottedResourceRole"));
            resource.setModelInvariantId(JsonUtils.getJsonValue(modelInfo, "modelInvariantUuid"));
            resource.setModelVersionId(JsonUtils.getJsonValue(modelInfo, "modelUuid"));
            getAAIClient().create(resourceUri, resource);
            AAIResourceUri customerServiceUri = AAIUriFactory.createResourceFromExistingURI(Types.SERVICE_INSTANCE,
                    UriBuilder.fromPath((String) execution.getVariable("CSI_resourceLink")).build());
            getAAIClient().connect(resourceUri, customerServiceUri);
        } catch (Exception error) {
            reportError(execution, "Exception in createAaiAR ", error);
        }

        RollbackData rollbackData = new RollbackData();
        rollbackData.put(prefix, "disableRollback", String.valueOf(execution.getVariable("disableRollback")));
        rollbackData.put(prefix, "rollbackAAI", "true");
        rollbackData.put(prefix, "allottedResourceId", allottedResourceId);
        rollbackData.put(prefix, "serviceInstanceId", (String) execution.getVariable("serviceInstanceId"));
        rollbackData.put(prefix, "parentServiceInstanceId", (String) execution.getVariable("parentServiceInstanceId"));
        execution.setVariable("rollbackData", rollbackData);
    }

    public String buildSDNCRequest(DelegateExecution execution, String action, String sdncRequestId) {
        try {
            String serviceInstanceId = MsoUtils.xmlEscape(execution.getVariable("serviceInstanceId"));
            String modelInfo = (String) execution.getVariable("allottedResourceModelInfo");
            String request = """
                    <sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5="http://org.onap/so/request/types/v1"
                            xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1"
                            xmlns:sdncadapter="http://org.onap/workflow/sdnc/adapter/schema/v1">
                        <sdncadapter:RequestHeader>
                            <sdncadapter:RequestId>%s</sdncadapter:RequestId>
                            <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                            <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>
                            <sdncadapter:SvcOperation>%s-topology-operation</sdncadapter:SvcOperation>
                            <sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>
                        </sdncadapter:RequestHeader>
                        <sdncadapterworkflow:SDNCRequestData>
                            <request-information>
                                <request-id>%s</request-id>
                                <request-action>%s</request-action>
                                <source>MSO</source>
                                <notification-url/>
                                <order-number/>
                                <order-version/>
                            </request-information>
                            <service-information>
                                <service-id/>
                                <subscription-service-type>%s</subscription-service-type>
                                <onap-model-information/>
                                <service-instance-id>%s</service-instance-id>
                                <subscriber-name/>
                                <global-customer-id>%s</global-customer-id>
                            </service-information>
                            <allotted-resource-information>
                                <allotted-resource-id>%s</allotted-resource-id>
                                <allotted-resource-type>%s</allotted-resource-type>
                                <parent-service-instance-id>%s</parent-service-instance-id>
                                <onap-model-information>
                                    <model-invariant-uuid>%s</model-invariant-uuid>
                                    <model-uuid>%s</model-uuid>
                                    <model-customization-uuid>%s</model-customization-uuid>
                                    <model-version>%s</model-version>
                                    <model-name>%s</model-name>
                                </onap-model-information>
                            </allotted-resource-information>
                            <%s-request-input>
                                <brg-wan-mac-address>%s</brg-wan-mac-address>
                                %s
                            </%s-request-input>
                        </sdncadapterworkflow:SDNCRequestData>
                    </sdncadapterworkflow:SDNCAdapterWorkflowRequest>
                    """.formatted(MsoUtils.xmlEscape(sdncRequestId), serviceInstanceId, MsoUtils.xmlEscape(action),
                    resourceType, MsoUtils.xmlEscape(execution.getVariable("sdncCallbackUrl")),
                    MsoUtils.xmlEscape(execution.getVariable("msoRequestId")), createAction,
                    MsoUtils.xmlEscape(execution.getVariable("subscriptionServiceType")), serviceInstanceId,
                    MsoUtils.xmlEscape(execution.getVariable("globalCustomerId")),
                    MsoUtils.xmlEscape(execution.getVariable("allottedResourceId")), resourceType,
                    MsoUtils.xmlEscape(execution.getVariable("parentServiceInstanceId")),
                    emptyModelProperty(modelInfo, "modelInvariantUuid"),
                    emptyModelProperty(modelInfo, "modelUuid"),
                    emptyModelProperty(modelInfo, "modelCustomizationUuid"),
                    emptyModelProperty(modelInfo, "modelVersion"),
                    emptyModelProperty(modelInfo, "modelName"), resourceType,
                    MsoUtils.xmlEscape(execution.getVariable("brgWanMacAddress")), resourceRequestInputs(execution),
                    resourceType);
            return utils.formatXml(request);
        } catch (Exception error) {
            reportError(execution, "Exception in buildSDNCRequest. ", error);
            return null;
        }
    }

    private static String emptyModelProperty(String modelInfo, String field) {
        return MsoUtils.xmlEscape(Objects.toString(JsonUtils.getJsonValue(modelInfo, field), ""));
    }

    protected String resourceRequestInputs(DelegateExecution execution) {
        return "";
    }

    public void preProcessSDNCAssign(DelegateExecution execution) {
        prepareSdncRequest(execution, "assign", "unassign", "Assign");
    }

    public void preProcessSDNCCreate(DelegateExecution execution) {
        prepareSdncRequest(execution, "create", "delete", "Create");
    }

    public void preProcessSDNCActivate(DelegateExecution execution) {
        prepareSdncRequest(execution, "activate", "deactivate", "Activate");
    }

    private void prepareSdncRequest(DelegateExecution execution, String action, String compensation, String stage) {
        try {
            String requestId = UUID.randomUUID().toString();
            String request = buildSDNCRequest(execution, action, requestId);
            execution.setVariable("sdnc" + stage + "Request", request);
            String compensationId = UUID.randomUUID().toString();
            String rollbackRequest = request.replace(">" + action + "<", ">" + compensation + "<")
                    .replace(">" + createAction + "<", ">" + deleteAction + "<")
                    .replace(">" + requestId + "<", ">" + compensationId + "<");
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            rollbackData.put(prefix, "sdnc" + stage + "RollbackReq", rollbackRequest);
            execution.setVariable("rollbackData", rollbackData);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            reportError(execution, "Exception in preProcessSDNC" + stage + ". ", error);
        }
    }

    public void validateSDNCResp(DelegateExecution execution, String response, String method) {
        try {
            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
            logger.debug("WorkflowException: {}, SDNC {} response: {}", workflowException, method, response);
            new SDNCAdapterUtils().validateSDNCResponse(execution, response, workflowException, successIndicator);
            if (!Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
                throw new BpmnError("MSOWorkflowException");
            }
            if (!"get".equals(method)) {
                RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
                rollbackData.put(prefix, "rollbackSDNC" + method, "true");
                execution.setVariable("rollbackData", rollbackData);
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            reportError(execution, "Exception in validateSDNCResp. ", error);
        }
    }

    public void preProcessSDNCGet(DelegateExecution execution) {
        try {
            Object callbackUrl = execution.getVariable("sdncCallbackUrl");
            Object serviceOperation;
            if (Boolean.TRUE.equals(execution.getVariable("foundActiveAR"))) {
                serviceOperation = utils.getNodeText(execution.getVariable("aaiARGetResponse"), "selflink");
            } else {
                Object data = utils.getNodeXml(execution.getVariable("sdncAssignResponse"), "response-data");
                serviceOperation = utils.getNodeText(data, "object-path");
            }

            String request = """
                    <sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5="http://org.onap/so/request/types/v1"
                    \t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1"
                    \t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter="http://org.onap/workflow/sdnc/adapter/schema/v1">
                    \t\t\t\t\t<sdncadapter:RequestHeader>
                    \t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>
                    \t\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                    \t\t\t\t\t<sdncadapter:SvcAction>query</sdncadapter:SvcAction>
                    \t\t\t\t\t<sdncadapter:SvcOperation>%s</sdncadapter:SvcOperation>
                    \t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>
                    \t\t\t\t\t<sdncadapter:MsoAction>vfmodule</sdncadapter:MsoAction>
                    \t\t\t\t</sdncadapter:RequestHeader>
                    \t\t\t\t\t<sdncadapterworkflow:SDNCRequestData></sdncadapterworkflow:SDNCRequestData>
                    \t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>
                    """.formatted(MsoUtils.xmlEscape(UUID.randomUUID().toString()),
                    MsoUtils.xmlEscape(execution.getVariable("serviceInstanceId")), MsoUtils.xmlEscape(serviceOperation),
                    MsoUtils.xmlEscape(callbackUrl)).stripTrailing();
            execution.setVariable("sdncGetRequest", request);
        } catch (Exception error) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occurred Processing preProcessSDNCGetRequest.", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during SDNC GET Method:\n" + error.getMessage());
        }
    }

    public void updateAaiAROrchStatus(DelegateExecution execution, String status) {
        new AllottedResourceUtils(this).updateAROrchStatus(execution, status,
                (String) execution.getVariable("aaiARPath"));
    }

    public void generateOutputs(DelegateExecution execution) {
        try {
            Object topology =
                    utils.getNodeXml(execution.getVariable("enhancedCallbackRequestData"), resourceType + "-topology");
            String resourceData = utils.removeXmlNamespaces(topology);
            readResourceAssignments(execution, resourceData);
            Object identifiers = utils.getNodeXml(resourceData, "allotted-resource-identifiers");
            execution.setVariable("allotedResourceName", utils.getNodeText(identifiers, "allotted-resource-name"));
        } catch (BpmnError error) {
            logger.debug("BPMN Error in generateOutputs", error);
        } catch (Exception error) {
            logger.debug("Exception in generateOutputs", error);
        }
    }

    protected void readResourceAssignments(DelegateExecution execution, String resourceData) {}

    public void preProcessRollback(DelegateExecution execution) {
        try {
            Object workflowException = execution.getVariable("WorkflowException");
            if (workflowException instanceof WorkflowException) {
                execution.setVariable("prevWorkflowException", workflowException);
            }
        } catch (BpmnError error) {
            logger.debug("BPMN Error during preProcessRollback", error);
        } catch (Exception error) {
            logger.debug("Exception in preProcessRollback", error);
        }
    }

    public void postProcessRollback(DelegateExecution execution) {
        try {
            Object workflowException = execution.getVariable("prevWorkflowException");
            if (workflowException instanceof WorkflowException) {
                execution.setVariable("WorkflowException", workflowException);
            }
            execution.setVariable("rollbackData", null);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.debug("Exception in postProcessRollback", error);
        }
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

    private void reportError(DelegateExecution execution, String context, Exception error) {
        String message = context + error.getMessage();
        logger.debug(message, error);
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
    }
}
