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

import jakarta.ws.rs.NotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.Relationships;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.NetworkUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DeleteVcpeResCustService extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DeleteVcpeResCustService.class);
    private static final String DEBUG_FLAG = "isDebugLogEnabled";

    private String prefix = "DVRCS_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);
    private NetworkUtils networkUtils = new NetworkUtils(this);

    public Object InitializeProcessVariables(DelegateExecution execution) {
        execution.setVariable("DeleteVcpeResCustServiceRequest", "");
        execution.setVariable("msoRequestId", "");
        execution.setVariable(prefix + "vnfsDeletedCount", 0);
        execution.setVariable(prefix + "vnfsCount", 0);
        return null;
    }

    public void preProcessRequest(DelegateExecution execution) {
        execution.getVariable(DEBUG_FLAG);
        execution.setVariable("prefix", prefix);
        try {
            InitializeProcessVariables(execution);
            String request = (String) execution.getVariable("bpmnRequest");
            logger.debug("DeleteVcpeResCustServiceRequest: {}", request);
            execution.setVariable("DeleteVcpeResCustServiceRequest", request);
            String requestId = (String) execution.getVariable("mso-request-id");
            execution.setVariable("msoRequestId", requestId);

            String serviceInstanceId = (String) execution.getVariable("serviceInstanceId");
            if (serviceInstanceId == null || serviceInstanceId.isEmpty()) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, " Element 'serviceInstanceId' is missing. ");
            }
            execution.setVariable("requestAction", execution.getVariable("requestAction"));

            String source = JsonUtils.getJsonValue(request, "requestDetails.requestInfo.source");
            if (source == null || source.isEmpty()) {
                source = "VID";
            }
            execution.setVariable("source", source);

            String subscriber = JsonUtils.getJsonValue(request, "requestDetails.subscriberInfo.globalSubscriberId");
            execution.setVariable("globalSubscriberId", subscriber);
            execution.setVariable("globalCustomerId", subscriber);
            execution.setVariable("disableRollback", JsonUtils.getJsonValue(request, "requestDetails.requestInfo.suppressRollback"));
            execution.setVariable("productFamilyId", JsonUtils.getJsonValue(request, "requestDetails.requestInfo.productFamilyId"));
            execution.setVariable("subscriptionServiceType", JsonUtils.getJsonValue(request, "requestDetails.requestParameters.subscriptionServiceType"));

            String cloudConfiguration = JsonUtils.getJsonValue(request, "requestDetails.cloudConfiguration");
            execution.setVariable("cloudConfiguration", cloudConfiguration);
            for (String property : List.of("lcpCloudRegionId", "cloudOwner", "tenantId")) {
                execution.setVariable(property, JsonUtils.getJsonValue(cloudConfiguration, property));
            }
            execution.setVariable("sdncVersion", "1707");
            String requestInfo = """
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                    \t\t\t\t\t<request-id>%s</request-id>
                    \t\t\t\t\t<action>DELETE</action>
                    \t\t\t\t\t<source>%s</source>
                    \t\t\t\t   </request-info>
                    """.formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source)).stripTrailing();
            execution.setVariable(prefix + "requestInfo", requestInfo);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "Unexpected from method preProcessRequest() - ", error);
        }
    }

    public void sendSyncResponse(DelegateExecution execution) {
        execution.getVariable(DEBUG_FLAG);
        try {
            String serviceInstanceId = (String) execution.getVariable("serviceInstanceId");
            String requestId = (String) execution.getVariable("mso-request-id");
            String response = "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}"
                    .formatted(serviceInstanceId, requestId);
            sendWorkflowResponse(execution, 202, response);
        } catch (Exception error) {
            fail(execution, "Unexpected from method preProcessRequest() - ", error);
        }
    }

    public void getServiceInstance(DelegateExecution execution) {
        try {
            String serviceInstanceId = (String) execution.getVariable("serviceInstanceId");
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));
            if (!client.exists(uri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Service Instance was not found in aai");
                return;
            }

            Optional<Relationships> relationships = client.get(uri, NotFoundException.class).getRelationships();
            List<String> relatedVnfIds = new ArrayList<>();
            if (relationships.isPresent()) {
                Relationships relatedResources = relationships.get();
                for (AAIResourceUri vnf : relatedResources.getRelatedUris(Types.GENERIC_VNF)) {
                    relatedVnfIds.add(vnf.getURIKeys().get(Types.GENERIC_VNF.getUriParams().vnfId));
                }
                loadAllottedResources(execution, client, relatedResources);
            }
            execution.setVariable(prefix + "vnfsCount", relatedVnfIds.size());
            if (!relatedVnfIds.isEmpty()) {
                execution.setVariable(prefix + "relatedVnfIdList", relatedVnfIds);
            }
        } catch (BpmnError error) {
            throw error;
        } catch (NotFoundException error) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 404, "Service Instance was not found in aai");
        } catch (Exception error) {
            String message = "Internal Error in getServiceInstance: " + error.getMessage();
            logger.debug(message, error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    private void loadAllottedResources(DelegateExecution execution, AAIResourcesClient client,
            Relationships relationships) {
        boolean txcFound = false;
        String txcId = null;
        boolean brgFound = false;
        String brgId = null;
        for (AAIResourceUri uri : relationships.getRelatedUris(Types.ALLOTTED_RESOURCE)) {
            String resource = client.get(uri).getJson();
            String type = JsonUtils.getJsonValue(resource, "type");
            String id = JsonUtils.getJsonValue(resource, "id");
            if ("TunnelXConn".equals(type) || "Tunnel XConn".equals(type)) {
                txcFound = true;
                txcId = id;
            } else if ("BRG".equals(type)) {
                brgFound = true;
                brgId = id;
            }
            execution.setVariable(prefix + "TunnelXConn", txcFound);
            execution.setVariable("TXC_allottedResourceId", txcId);
            execution.setVariable(prefix + "BRG", brgFound);
            execution.setVariable("BRG_allottedResourceId", brgId);
        }
    }

    public void prepareVnfAndModulesDelete(DelegateExecution execution) {
        execution.getVariable(DEBUG_FLAG);
        try {
            List<?> vnfs = (List<?>) execution.getVariable(prefix + "relatedVnfIdList");
            int deleted = ((Number) execution.getVariable(prefix + "vnfsDeletedCount")).intValue();
            String vnfId = vnfs.isEmpty() ? "" : (String) vnfs.get(deleted);
            execution.setVariable("vnfId", vnfId);
        } catch (Exception error) {
            fail(execution, "Unexpected Error from method prepareVnfAndModulesDelete() - ", error);
        }
    }

    public void validateVnfDelete(DelegateExecution execution) {
        execution.getVariable(DEBUG_FLAG);
        try {
            int deleted = ((Number) execution.getVariable(prefix + "vnfsDeletedCount")).intValue();
            execution.setVariable(prefix + "vnfsDeletedCount", deleted + 1);
        } catch (Exception error) {
            fail(execution, "Unexpected Error from method validateVnfDelete() - ", error);
        }
    }

    public void postProcessResponse(DelegateExecution execution) {
        execution.getVariable(DEBUG_FLAG);
        try {
            String source = (String) execution.getVariable("source");
            String requestId = (String) execution.getVariable("msoRequestId");
            String completion = """
                    <aetgt:MsoCompletionRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                    \t\t\t\t\t\t\t\t\txmlns:ns="http://org.onap/so/request/types/v1">
                    \t\t\t\t\t\t\t<request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                    \t\t\t\t\t\t\t\t<request-id>%s</request-id>
                    \t\t\t\t\t\t\t\t<action>DELETE</action>
                    \t\t\t\t\t\t\t\t<source>%s</source>
                    \t\t\t\t\t\t\t   </request-info>
                    \t\t\t\t\t\t\t<aetgt:status-message>vCPE Res Cust Service Instance has been deleted successfully.</aetgt:status-message>
                    \t\t\t\t\t\t\t   <aetgt:mso-bpel-name>BPMN Service Instance macro action: DELETE</aetgt:mso-bpel-name>
                    \t\t\t\t\t\t</aetgt:MsoCompletionRequest>
                    """.formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source)).stripTrailing();
            String payload = utils.formatXml(completion);
            execution.setVariable(prefix + "Success", true);
            execution.setVariable(prefix + "CompleteMsoProcessRequest", payload);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Bpmn error encountered in DeleteServiceInstance flow. Unexpected Error from method postProcessResponse() - "
                            + error.getMessage());
        }
    }

    public void prepareFalloutRequest(DelegateExecution execution) {
        execution.getVariable(DEBUG_FLAG);
        try {
            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            logger.debug("Incoming Workflow Exception: {}", String.valueOf(workflowException));
            String requestInfo = (String) execution.getVariable(prefix + "requestInfo");
            String falloutRequest = exceptionUtil.processMainflowsBPMNException(execution, requestInfo);
            execution.setVariable(prefix + "falloutRequest", falloutRequest);
        } catch (Exception error) {
            logger.debug("Error Occured in DeleteVcpeResCustService prepareFalloutRequest Process", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DeleteVcpeResCustService prepareFalloutRequest Process");
        }
    }

    @Override
    public void sendSyncError(DelegateExecution execution) {
        execution.getVariable(DEBUG_FLAG);
        try {
            Object error = execution.getVariable("WorkflowException");
            String errorMessage = error instanceof WorkflowException
                    ? ((WorkflowException) error).getErrorMessage() : "Sending Sync Error.";
            String response = """
                    <aetgt:WorkflowException xmlns:aetgt="http://org.onap/so/workflow/schema/v1">
                    \t\t\t\t\t<aetgt:ErrorMessage>%s</aetgt:ErrorMessage>
                    \t\t\t\t\t<aetgt:ErrorCode>7000</aetgt:ErrorCode>
                    \t\t\t\t   </aetgt:WorkflowException>
                    """.formatted(MsoUtils.xmlEscape(errorMessage)).stripTrailing();
            sendWorkflowResponse(execution, 500, response);
        } catch (Exception error) {
            logger.debug("Sending Sync Error Activity Failed", error);
        }
    }

    public void processJavaException(DelegateExecution execution) {
        execution.getVariable(DEBUG_FLAG);
        execution.setVariable("prefix", prefix);
        try {
            logger.debug("Variables List: {}", execution.getVariables());
            execution.setVariable(prefix + "unexpectedError", "Caught a Java Lang Exception");
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Caught a Java Lang Exception");
        } catch (BpmnError error) {
            logger.error(LoggingAnchor.FOUR, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Rethrowing MSOWorkflowException", "BPMN", ErrorCode.UnknownError.getValue());
            throw error;
        } catch (Exception error) {
            execution.setVariable(prefix + "unexpectedError", "Exception in processJavaException method");
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Exception in processJavaException method");
        }
    }

    private void fail(DelegateExecution execution, String context, Exception error) {
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                "Bpmn error encountered in DeleteVcpeResCustService flow. " + context + error.getMessage());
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

    public VidUtils getVidUtils() {
        return vidUtils;
    }

    public void setVidUtils(VidUtils vidUtils) {
        this.vidUtils = vidUtils;
    }

    public NetworkUtils getNetworkUtils() {
        return networkUtils;
    }

    public void setNetworkUtils(NetworkUtils networkUtils) {
        this.networkUtils = networkUtils;
    }

    public static final class SendSyncAck implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVcpeResCustService().sendSyncResponse(execution);
        }
    }

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVcpeResCustService().preProcessRequest(execution);
        }
    }

    public static final class PostProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVcpeResCustService().postProcessResponse(execution);
        }
    }

    public static final class MarkSuccess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("DeleteVcpeResCustServiceSuccessIndicator", true);
        }
    }

    public static final class ProcessJavaError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVcpeResCustService().processJavaException(execution);
        }
    }

    public static final class PrepareFallout implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVcpeResCustService().prepareFalloutRequest(execution);
        }
    }

    public static final class LoadServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVcpeResCustService().getServiceInstance(execution);
        }
    }

    public static final class PrepareVnfDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVcpeResCustService().prepareVnfAndModulesDelete(execution);
        }
    }

    public static final class ValidateVnfDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVcpeResCustService().validateVnfDelete(execution);
        }
    }
}
