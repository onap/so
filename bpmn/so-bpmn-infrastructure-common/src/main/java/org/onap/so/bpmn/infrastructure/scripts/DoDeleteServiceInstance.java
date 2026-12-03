/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import static org.apache.commons.lang3.StringUtils.isBlank;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

/** Deletes a service instance through the controller and AAI. */
public class DoDeleteServiceInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoDeleteServiceInstance.class);

    private String prefix = "DDELSI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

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

    @Override
    public void preProcessRequest(DelegateExecution execution) {

        logger.trace("preProcessRequest ");
        String msg = "";

        try {
            execution.setVariable("prefix", prefix);

            // Inputs
            // requestDetails.subscriberInfo. for AAI GET & PUT & SDNC assignToplology
            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null); // globalCustomerId
            if (globalSubscriberId == null) {
                execution.setVariable("globalSubscriberId", "");
            }

            // requestDetails.requestParameters. for AAI PUT & SDNC assignTopology
            String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
            if (subscriptionServiceType == null) {
                execution.setVariable("subscriptionServiceType", "");
            }

            // Generated in parent for AAI PUT
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            if (isBlank(serviceInstanceId)) {
                msg = "Input serviceInstanceId is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            String sdncCallbackUrl = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (isBlank(sdncCallbackUrl)) {
                msg = "mso.workflow.sdncadapter.callback is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
            execution.setVariable("sdncCallbackUrl", sdncCallbackUrl);
            logger.debug("SDNC Callback URL: " + sdncCallbackUrl);

            StringBuilder sbParams = new StringBuilder();
            Map<?, ?> paramsMap = (Map<?, ?>) execution.getVariable("serviceInputParams");
            if (paramsMap != null) {
                sbParams.append("<service-input-parameters>");
                for (Map.Entry<?, ?> entry : paramsMap.entrySet()) {
                    String paramsXml;
                    String paramName = Objects.toString(entry.getKey(), null);
                    String paramValue = Objects.toString(entry.getValue(), null);
                    paramsXml =
                            "\t<param>\n\t\t\t\t\t\t\t<name>%s</name>\n\t\t\t\t\t\t\t<value>%s</value>\n\t\t\t\t\t\t\t</param>\n\t\t\t\t\t\t\t"
                                    .formatted(MsoUtils.xmlEscape(paramName), MsoUtils.xmlEscape(paramValue));
                    sbParams.append(paramsXml);
                }
                sbParams.append("</service-input-parameters>");
            }
            execution.setVariable("siParamsXml", sbParams.toString());

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit preProcessRequest ");
    }

    public void preProcessSDNCDelete(DelegateExecution execution) {

        logger.trace("preProcessSDNCDelete ");
        String msg = "";

        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), "");
            String serviceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), "");
            String callbackURL = Objects.toString(execution.getVariable("sdncCallbackUrl"), "");
            String requestId = Objects.toString(execution.getVariable("msoRequestId"), "");
            String serviceId = Objects.toString(execution.getVariable("productFamilyId"), "");
            String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), "");
            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), ""); //globalCustomerId

            String serviceModelInfo = Objects.toString(execution.getVariable("serviceModelInfo"), "");
            String modelInvariantUuid = "";
            String modelVersion = "";
            String modelUuid = "";
            String modelName = "";
            if (!isBlank(serviceModelInfo)) {
                modelInvariantUuid = Objects.toString(JsonUtils.getJsonValue(serviceModelInfo, "modelInvariantUuid"), "");
                modelVersion = Objects.toString(JsonUtils.getJsonValue(serviceModelInfo, "modelVersion"), "");
                modelUuid = Objects.toString(JsonUtils.getJsonValue(serviceModelInfo, "modelUuid"), "");
                modelName = Objects.toString(JsonUtils.getJsonValue(serviceModelInfo, "modelName"), "");

            }

            String siParamsXml = Objects.toString(execution.getVariable("siParamsXml"), "");
            String msoAction = "";
            // special URL for SDNW, msoAction helps set diff url in SDNCA
            if ("TRANSPORT".equalsIgnoreCase(Objects.toString(execution.getVariable("serviceType"), null))) {
                msoAction = "TRANSPORT";
            }

            String sdncRequestId = UUID.randomUUID().toString();

            String sdncDelete =
                    """
                    <sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5="http://org.onap/so/request/types/v1"
                                                        xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1"
                                                        xmlns:sdncadapter="http://org.onap/workflow/sdnc/adapter/schema/v1">
                       <sdncadapter:RequestHeader>
                                <sdncadapter:RequestId>%s</sdncadapter:RequestId>
                                <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                                <sdncadapter:SvcAction>delete</sdncadapter:SvcAction>
                                <sdncadapter:SvcOperation>service-topology-operation</sdncadapter:SvcOperation>
                                <sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>
                                <sdncadapter:MsoAction>%s</sdncadapter:MsoAction>
                        </sdncadapter:RequestHeader>
                    <sdncadapterworkflow:SDNCRequestData>
                        <request-information>
                            <request-id>%s</request-id>
                            <source>MSO</source>
                            <notification-url/>
                            <order-number/>
                            <order-version/>
                            <request-action>DeleteServiceInstance</request-action>
                        </request-information>
                        <service-information>
                            <service-id>%s</service-id>
                            <subscription-service-type>%s</subscription-service-type>
                            <onap-model-information>
                                 <model-invariant-uuid>%s</model-invariant-uuid>
                                 <model-uuid>%s</model-uuid>
                                 <model-version>%s</model-version>
                                 <model-name>%s</model-name>
                            </onap-model-information>
                            <service-instance-id>%s</service-instance-id>
                            <subscriber-name/>
                            <global-customer-id>%s</global-customer-id>
                        </service-information>
                        <service-request-input>
                            <service-instance-name>%s</service-instance-name>
                            %s
                        </service-request-input>
                    </sdncadapterworkflow:SDNCRequestData>
                    </sdncadapterworkflow:SDNCAdapterWorkflowRequest>
                    """.formatted(MsoUtils.xmlEscape(sdncRequestId), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(callbackURL), MsoUtils.xmlEscape(msoAction), MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(subscriptionServiceType), MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelUuid), MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalSubscriberId), MsoUtils.xmlEscape(serviceInstanceName), siParamsXml);

            sdncDelete = utils.formatXml(sdncDelete);
            String sdncRequestId2 = UUID.randomUUID().toString();
            String sdncDeactivate = sdncDelete.replace(">delete<", ">deactivate<").replace(">" + sdncRequestId + "<", ">" + sdncRequestId2 + "<");
            execution.setVariable("sdncDelete", sdncDelete);
            execution.setVariable("sdncDeactivate", sdncDeactivate);
            logger.debug("sdncDeactivate:\n" + sdncDeactivate);
            logger.debug("sdncDelete:\n" + sdncDelete);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessSDNCDelete. " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Exception Occured in preProcessSDNCDelete.\n" + ex.getMessage());
        }
        logger.debug(" *****Exit preProcessSDNCDelete *****");
    }

    public void postProcessSDNCDelete(DelegateExecution execution, String response, String method) {


        logger.trace("postProcessSDNC " + method + " ");
        String msg = "";

        try {
            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
            logger.debug("SDNCResponse: " + response);
            logger.debug("workflowException: " + workflowException);

            SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
            sdncAdapterUtils.validateSDNCResponse(execution, response, workflowException, successIndicator);

            if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
                logger.debug(
                        "Good response from SDNC Adapter for service-instance " + method + "response:\n" + response);

            } else {
                msg = "Bad Response from SDNC Adapter for service-instance " + method;
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 3500, msg);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in postProcessSDNC " + method + " Exception:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit postProcessSDNC " + method + " ");
    }

    /**
     * Gets the service instance uri from aai
     */
    public void getServiceInstance(DelegateExecution execution) {
        logger.trace("getServiceInstance ");
        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);

            AAIResourcesClient resourceClient = new AAIResourcesClient();
            AAIResourceUri uri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));

            if (resourceClient.exists(uri)) {
                execution.setVariable("GENGS_FoundIndicator", true);
                execution.setVariable("GENGS_siResourceLink", uri.build().toString());
                Map<String, String> keys = uri.getURIKeys();
                String globalSubscriberId =
                        Objects.toString(execution.getVariable(Types.CUSTOMER.getUriParams().globalCustomerId), null);
                if (isBlank(globalSubscriberId)) {
                    globalSubscriberId = keys.get("global-customer-id");
                    execution.setVariable("globalSubscriberId", globalSubscriberId);
                }

                // Extract Service Type if not provided on request
                String subscriptionServiceType =
                        Objects.toString(execution.getVariable("subscriptionServiceType"), null);
                if (isBlank(subscriptionServiceType)) {
                    String serviceTypeEncoded = keys.get("service-type"); // TODO will this produce as already decoded?
                    subscriptionServiceType = UriUtils.decode(serviceTypeEncoded, "UTF-8");
                    execution.setVariable("subscriptionServiceType", subscriptionServiceType);
                }

                AAIResultWrapper wrapper = resourceClient.get(uri);
                if (wrapper.getRelationships().isPresent()) {
                    List<AAIResourceUri> uriList =
                            wrapper.getRelationships().get().getRelatedUris(Types.ALLOTTED_RESOURCE);
                    uriList.addAll(wrapper.getRelationships().get().getRelatedUris(Types.GENERIC_VNF));
                    uriList.addAll(wrapper.getRelationships().get().getRelatedUris(Types.L3_NETWORK));

                    if (uriList.isEmpty()) {
                        Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
                        String orchestrationStatus = si.get().getOrchestrationStatus();
                        String serviceType = si.get().getServiceType();
                        execution.setVariable("serviceType", serviceType);
                        execution.setVariable("serviceRole", si.get().getServiceRole());

                        if ("TRANSPORT".equalsIgnoreCase(serviceType)) {
                            if ("PendingDelete".equals(orchestrationStatus)) {
                                execution.setVariable("skipDeactivate", true);
                            } else {
                                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                                        "ServiceInstance of type TRANSPORT must in PendingDelete status to allow Delete. Orchestration-status: "
                                                + orchestrationStatus);
                            }
                        }

                        String svcTypes = UrnPropertiesReader.getVariable("sdnc.si.svc.types", execution, "");
                        List<String> svcList = Arrays.asList(svcTypes.split("\\s*,\\s*"));
                        boolean isSdncService = false;
                        for (String listEntry : svcList) {
                            if (listEntry.equalsIgnoreCase(serviceType)) {
                                isSdncService = true;
                                break;
                            }
                        }
                        execution.setVariable("sendToSDNC", true);
                        if ("1610".equals(execution.getVariable("sdncVersion"))) {
                            if (!isSdncService) {
                                execution.setVariable("sendToSDNC", false);
                            }
                        }

                    } else {
                        execution.setVariable("siInUse", true);
                        logger.debug("Stopped deleting Service Instance, it has dependencies");
                        exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                                "Stopped deleting Service Instance, it has dependencies");
                    }
                }
            } else {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "ServiceInstance not found in aai");
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in getServiceInstance. " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    /**
     * Deletes the service instance in aai
     */
    public void deleteServiceInstance(DelegateExecution execution) {
        logger.trace("Entered deleteServiceInstance");
        try {
            String globalCustId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
            String serviceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);

            AAIResourcesClient resourceClient = new AAIResourcesClient();
            AAIResourceUri serviceInstanceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(globalCustId).serviceSubscription(serviceType).serviceInstance(serviceInstanceId));
            resourceClient.delete(serviceInstanceUri);

            logger.trace("Exited deleteServiceInstance");
        } catch (Exception e) {
            logger.debug("Error occured within deleteServiceInstance method: " + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Error occured during deleteServiceInstance from aai");
        }
    }

    public static class Prepare implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteServiceInstance().preProcessRequest(execution);
        }
    }

    public static class PrepareControllerRequests implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteServiceInstance().preProcessSDNCDelete(execution);
        }
    }

    public static class QueryInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteServiceInstance().getServiceInstance(execution);
        }
    }

    public static class DeleteInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteServiceInstance().deleteServiceInstance(execution);
        }
    }

    public static class ValidateDeactivation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteServiceInstance().postProcessSDNCDelete(execution,
                    response(execution, "sdncDeactivateResponse"), "deactivate");
        }
    }

    public static class ValidateDeletion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteServiceInstance().postProcessSDNCDelete(execution, response(execution, "sdncDeleteResponse"),
                    "delete");
        }
    }

    private static String response(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }
}
