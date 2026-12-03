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

import jakarta.ws.rs.core.Response;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.L3Network;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.Relationships;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.common.scripts.AaiUtil;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.NetworkUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.onap.so.constants.Defaults;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

public class DoDeleteNetworkInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoDeleteNetworkInstance.class);

    private String prefix = "DELNWKI_";
    private String groovyClassName = "DoDeleteNetworkInstance";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);
    private NetworkUtils networkUtils = new NetworkUtils(null);
    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();

    public Object InitializeProcessVariables(DelegateExecution execution) {
        /* Initialize all the process variables in this block */

        execution.setVariable(prefix + "networkRequest", "");
        execution.setVariable(prefix + "isSilentSuccess", false);
        execution.setVariable(prefix + "Success", false);

        execution.setVariable(prefix + "requestId", "");
        execution.setVariable(prefix + "source", "");
        execution.setVariable(prefix + "lcpCloudRegion", "");
        execution.setVariable(prefix + "networkInputs", "");
        execution.setVariable(prefix + "tenantId", "");

        execution.setVariable(prefix + "queryAAIResponse", "");
        execution.setVariable(prefix + "aaiReturnCode", "");
        execution.setVariable(prefix + "isAAIGood", false);
        execution.setVariable(prefix + "isVfRelationshipExist", false);

        // AAI query Cloud Region
        execution.setVariable(prefix + "queryCloudRegionRequest", "");
        execution.setVariable(prefix + "queryCloudRegionReturnCode", "");
        execution.setVariable(prefix + "queryCloudRegionResponse", "");
        execution.setVariable(prefix + "cloudRegionPo", "");
        execution.setVariable(prefix + "cloudRegionSdnc", "");

        execution.setVariable(prefix + "deleteNetworkRequest", "");
        execution.setVariable(prefix + "deleteNetworkResponse", "");
        execution.setVariable(prefix + "networkReturnCode", "");
        execution.setVariable(prefix + "rollbackNetworkRequest", "");

        execution.setVariable(prefix + "deleteSDNCRequest", "");
        execution.setVariable(prefix + "deleteSDNCResponse", "");
        execution.setVariable(prefix + "sdncReturnCode", "");
        execution.setVariable(prefix + "sdncResponseSuccess", false);

        execution.setVariable(prefix + "deactivateSDNCRequest", "");
        execution.setVariable(prefix + "deactivateSDNCResponse", "");
        execution.setVariable(prefix + "deactivateSdncReturnCode", "");
        execution.setVariable(prefix + "isSdncDeactivateRollbackNeeded", "");

        execution.setVariable(prefix + "rollbackDeactivateSDNCRequest", "");
        execution.setVariable(prefix + "isException", false);
        return null;
    }

    // Pre or Prepare Request Section

    public void preProcessRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside preProcessRequest() of " + groovyClassName + " Request ");

        // initialize flow variables
        InitializeProcessVariables(execution);

        try {
            // get incoming message/input
            execution.setVariable("action", "DELETE");
            String deleteNetwork = stringVariable(execution, "bpmnRequest");
            if (deleteNetwork != null) {
                if (deleteNetwork.contains("requestDetails")) {
                    // JSON format request is sent, create xml
                    try {
                        String prettyJson = JsonUtils.prettyJson(deleteNetwork);
                        logger.debug(" Incoming message formatted . . . : " + "\n" + prettyJson);
                        deleteNetwork = vidUtils.createXmlNetworkRequestInfra(execution, deleteNetwork);

                    } catch (Exception ex) {
                        String dataErrorMessage = " Invalid json format Request - " + ex.getMessage();
                        logger.debug(dataErrorMessage);
                        exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
                    }
                }
            } else {
                // vIPR format request is sent, create xml from individual variables
                deleteNetwork = vidUtils.createXmlNetworkRequestInstance(execution);
            }

            deleteNetwork = utils.formatXml(deleteNetwork);
            logger.debug(deleteNetwork);
            execution.setVariable(prefix + "networkRequest", deleteNetwork);
            logger.debug(prefix + "networkRequest - " + "\n" + deleteNetwork);

            // validate "backout-on-failure" to override "mso.rollback"
            boolean rollbackEnabled = networkUtils.isRollbackEnabled(execution, deleteNetwork);
            execution.setVariable(prefix + "rollbackEnabled", rollbackEnabled);
            logger.debug(prefix + "rollbackEnabled - " + rollbackEnabled);

            String networkInputs = ((String) utils.getNodeXml(deleteNetwork, "network-inputs", false))
                    .replace("tag0:", "").replace(":tag0", "");
            execution.setVariable(prefix + "networkInputs", networkInputs);

            // prepare messageId
            String messageId = stringVariable(execution, "testMessageId"); // for testing
            if (messageId == null || "".equals(messageId)) {
                messageId = UUID.randomUUID().toString();
                logger.debug(prefix + "messageId, random generated: " + messageId);
            } else {
                logger.debug(prefix + "messageId, pre-assigned: " + messageId);
            }
            execution.setVariable(prefix + "messageId", messageId);

            String source = nodeText(deleteNetwork, "source");
            execution.setVariable(prefix + "source", source);
            logger.debug(prefix + "source - " + source);

            String networkId = "";
            if (Boolean.TRUE.equals(utils.nodeExists(networkInputs, "network-id"))) {
                networkId = nodeText(networkInputs, "network-id");
                if (networkId == null || "".equals(networkId) || "null".equals(networkId)) {
                    sendSyncError(execution);
                    // missing value of network-id
                    String dataErrorMessage = "network-request has missing 'network-id' element/value.";
                    logger.debug(" Invalid Request - " + dataErrorMessage);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
                }
            }

            // lcpCloudRegion or tenantId not sent, will be extracted from query AA&I
            String lcpCloudRegion = null;
            if (Boolean.TRUE.equals(utils.nodeExists(networkInputs, "aic-cloud-region"))) {
                lcpCloudRegion = nodeText(networkInputs, "aic-cloud-region");
                if ("null".equals(lcpCloudRegion)) {
                    lcpCloudRegion = null;
                }
            }
            execution.setVariable(prefix + "lcpCloudRegion", lcpCloudRegion);
            logger.debug("lcpCloudRegion : " + lcpCloudRegion);

            String tenantId = null;
            if (Boolean.TRUE.equals(utils.nodeExists(networkInputs, "tenant-id"))) {
                tenantId = nodeText(networkInputs, "tenant-id");
                if ("null".equals(tenantId)) {
                    tenantId = null;
                }

            }
            execution.setVariable(prefix + "tenantId", tenantId);
            logger.debug("tenantId : " + tenantId);

            String sdncVersion = stringVariable(execution, "sdncVersion");
            logger.debug("sdncVersion? : " + sdncVersion);

            // PO Authorization Info / headers Authorization=
            String encodedString = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            execution.setVariable("BasicAuthHeaderValuePO", encodedString);
            execution.setVariable("BasicAuthHeaderValueSDNC", encodedString);

        } catch (BpmnError e) {
            throw e;

        } catch (Exception ex) {
            // caught exception
            String exceptionMessage =
                    "Exception Encountered in DoDeleteNetworkInstance, PreProcessRequest() - " + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAI(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAI() of DoDoDeleteNetworkInstance ***** ");

        // get variables
        String networkInputs = stringVariable(execution, prefix + "networkInputs");
        String networkId = nodeText(networkInputs, "network-id");
        networkId = UriUtils.encode(networkId, "UTF-8");
        ExceptionUtil exceptionUtil = new ExceptionUtil();
        Boolean isVfRelationshipExist = false;
        try {
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId))
                    .depth(Depth.ALL);
            Optional<L3Network> l3Network = getAAIClient().get(L3Network.class, uri);
            AAIResultWrapper wrapper = getAAIClient().get(uri);
            Optional<Relationships> relationships = wrapper.getRelationships();

            if (l3Network.isPresent()) {
                execution.setVariable(prefix + "aaiReturnCode", 200);
                execution.setVariable(prefix + "queryAAIResponse", l3Network.get());
                execution.setVariable(prefix + "isAAIGood", true);
                if (relationships.isPresent()) {
                    if (!relationships.get().getRelatedUris(Types.VF_MODULE).isEmpty()) {
                        execution.setVariable(prefix + "isVfRelationshipExist", true);
                        isVfRelationshipExist = true;
                        String relationshipMessage =
                                "AAI Query Success Response but 'vf-module' relationship exist, not allowed to delete: network Id: "
                                        + networkId;
                        exceptionUtil.buildWorkflowException(execution, 2500, relationshipMessage);
                    } else {
                        List<AAIResourceUri> tenantURIList = relationships.get().getRelatedUris(Types.TENANT);
                        for (AAIResourceUri tenantURI : tenantURIList) {
                            if (execution.getVariable(prefix + "tenantId") == null) {
                                String tenantId = tenantURI.getURIKeys()
                                        .get(AAIFluentTypeBuilder.Types.TENANT.getUriParams().tenantId);
                                execution.setVariable(prefix + "tenantId", tenantId);
                                logger.debug(" Get AAI getTenantId()  : " + tenantId);
                            }
                        }
                        List<AAIResourceUri> cloudRegionURIList =
                                relationships.get().getRelatedUris(Types.CLOUD_REGION);
                        for (AAIResourceUri tenantURI : cloudRegionURIList) {
                            if (execution.getVariable(prefix + "lcpCloudRegion") == null) {
                                String lcpCloudRegion = tenantURI.getURIKeys()
                                        .get(AAIFluentTypeBuilder.Types.CLOUD_REGION.getUriParams().cloudRegionId);
                                execution.setVariable(prefix + "lcpCloudRegion", lcpCloudRegion);
                                logger.debug(" Get AAI getCloudRegion()  : " + lcpCloudRegion);
                            }
                        }
                    }
                }
                logger.debug(prefix + "isVfRelationshipExist - " + isVfRelationshipExist);
            } else {
                // not found // empty aai response
                execution.setVariable(prefix + "aaiReturnCode", 404);
                execution.setVariable(prefix + "isAAIGood", false);
                execution.setVariable(prefix + "isSilentSuccess", true);
                logger.debug(" AAI Query is Silent Success");
            }
            logger.debug(" AAI Query call, isAAIGood? : " + execution.getVariable(prefix + "isAAIGood"));
        } catch (Exception ex) {
            // caught exception
            String exceptionMessage =
                    "Exception Encountered in DoDeleteNetworkInstance, callRESTQueryAAI() - " + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAICloudRegion(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAICloudRegion of DoDeleteNetworkInstance ***** ");

        try {
            String networkInputs = stringVariable(execution, prefix + "networkInputs");
            // String cloudRegion = nodeText(networkInputs, "aic-cloud-region")
            String cloudRegion = stringVariable(execution, prefix + "lcpCloudRegion");
            // Prepare AA&I url
            AaiUtil aaiUtil = new AaiUtil(this);

            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                    .cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion));
            var queryCloudRegionRequest = aaiUtil.createAaiUri(uri);

            execution.setVariable(prefix + "queryCloudRegionRequest", queryCloudRegionRequest);

            String cloudRegionPo = aaiUtil.getAAICloudReqion(execution, queryCloudRegionRequest, "PO", cloudRegion);
            String cloudRegionSdnc = aaiUtil.getAAICloudReqion(execution, queryCloudRegionRequest, "SDNC", cloudRegion);

            if ((!"ERROR".equals(cloudRegionPo)) && (!"ERROR".equals(cloudRegionSdnc))) {
                execution.setVariable(prefix + "cloudRegionPo", cloudRegionPo);
                execution.setVariable(prefix + "cloudRegionSdnc", cloudRegionSdnc);

            } else {
                String dataErrorMessage = "QueryAAICloudRegion Unsuccessful. Return Code: "
                        + execution.getVariable(prefix + "queryCloudRegionReturnCode");
                logger.debug(dataErrorMessage);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);

            }

        } catch (BpmnError e) {
            throw e;

        } catch (Exception ex) {
            // caught exception
            String exceptionMessage =
                    "Bpmn error encountered in DoDeleteNetworkInstance, callRESTQueryAAICloudRegion(). Unexpected Response from AAI - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareNetworkRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareNetworkRequest of DoDeleteNetworkInstance ");
        ExceptionUtil exceptionUtil = new ExceptionUtil();
        try {
            // get variables
            String networkRequest = stringVariable(execution, prefix + "networkRequest");
            String cloudSiteId = stringVariable(execution, prefix + "cloudRegionPo");
            String tenantId = stringVariable(execution, prefix + "tenantId");

            L3Network l3Network = (L3Network) execution.getVariable(prefix + "queryAAIResponse");
            String networkType = l3Network.getNetworkType();
            String networkId = l3Network.getNetworkId();

            String networkStackId = "";
            networkStackId = l3Network.getHeatStackId();
            if ("null".equals(networkStackId) || "".equals(networkStackId) || networkStackId == null) {
                networkStackId = "force_delete";
            }

            String requestId = stringVariable(execution, "msoRequestId");
            if (requestId != null) {
                execution.setVariable("mso-request-id", requestId);
            } else {
                requestId = stringVariable(execution, "mso-request-id");
            }
            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");

            // Added new Elements
            String messageId = stringVariable(execution, prefix + "messageId");
            String notificationUrl = ""; // TODO - is this coming from URN? What variable/value to use?
            // String notificationUrl = stringVariable(execution, "URN_?????") //TODO - is this coming from URN? What
            // variable/value to use?

            String modelCustomizationUuid = "";
            if (Boolean.TRUE.equals(utils.nodeExists(networkRequest, "networkModelInfo"))) {
                String networkModelInfo = ((String) utils.getNodeXml(networkRequest, "networkModelInfo", false))
                        .replace("tag0:", "").replace(":tag0", "");
                modelCustomizationUuid = nodeText(networkModelInfo, "modelCustomizationUuid");
            } else {
                modelCustomizationUuid = nodeText(networkRequest, "modelCustomizationId");
            }

            String deleteNetworkRequest = ("\n" + "\t\t\t\t\t  <deleteNetworkRequest>\n"
                    + "\t\t\t\t\t    <cloudSiteId>%s</cloudSiteId>\n" + "\t\t\t\t\t    <tenantId>%s</tenantId>\n"
                    + "\t\t\t\t\t    <networkId>%s</networkId>\n" + "\t\t\t\t\t\t<networkStackId>%s</networkStackId>\n"
                    + "\t\t\t\t\t    <networkType>%s</networkType>\n"
                    + "\t\t\t\t\t\t<modelCustomizationUuid>%s</modelCustomizationUuid>\n"
                    + "\t\t\t\t\t\t<skipAAI>true</skipAAI>\n" + "\t\t\t\t\t    <msoRequest>\n"
                    + "\t\t\t\t\t       <requestId>%s</requestId>\n"
                    + "\t\t\t\t\t       <serviceInstanceId>%s</serviceInstanceId>\n" + "\t\t\t\t\t    </msoRequest>\n"
                    + "\t\t\t\t\t\t<messageId>%s</messageId>\n" + "\t\t\t\t\t\t<notificationUrl>%s</notificationUrl>\n"
                    + "\t\t\t\t\t  </deleteNetworkRequest>\n" + "\t\t\t\t\t\t")
                            .formatted(XmlTool.encode(cloudSiteId), XmlTool.encode(tenantId), XmlTool.encode(networkId),
                                    XmlTool.encode(networkStackId), XmlTool.encode(networkType),
                                    XmlTool.encode(modelCustomizationUuid), XmlTool.encode(requestId),
                                    XmlTool.encode(serviceInstanceId), XmlTool.encode(messageId),
                                    XmlTool.encode(notificationUrl))
                            .trim();

            logger.debug(prefix + "deleteNetworkRequest - " + "\n" + deleteNetworkRequest);
            // Format Response
            String buildDeleteNetworkRequestAsString = utils.formatXml(deleteNetworkRequest);
            logger.debug(buildDeleteNetworkRequestAsString);
            logger.debug(prefix + "deleteNetworkRequestAsString - " + "\n" + buildDeleteNetworkRequestAsString);

            String restURL = UrnPropertiesReader.getVariable("mso.adapters.network.rest.endpoint", execution);
            execution.setVariable("mso.adapters.network.rest.endpoint", restURL + "/" + networkId);
            logger.debug("mso.adapters.network.rest.endpoint - " + "\n" + restURL + "/" + networkId);

            execution.setVariable(prefix + "deleteNetworkRequest", buildDeleteNetworkRequestAsString);
            logger.debug(prefix + "deleteNetworkRequest - " + "\n" + buildDeleteNetworkRequestAsString);
        } catch (Exception ex) {
            // caught exception
            String exceptionMessage =
                    "Bpmn error encountered in DoDeleteNetworkInstance, prepareNetworkRequest(). Unexpected Response from AAI - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }
    }

    /**
     * This method is used instead of an HTTP Connector task because the connector does not allow DELETE with a body.
     */
    public void sendRequestToVnfAdapter(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".sendRequestToVnfAdapter(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        try {

            String vnfAdapterUrl = UrnPropertiesReader.getVariable("mso.adapters.network.rest.endpoint", execution);
            String vnfAdapterRequest = stringVariable(execution, prefix + "deleteNetworkRequest");

            URL url = new URL(vnfAdapterUrl);
            HttpClient httpClient = new HttpClientFactory().newXmlClient(url, ONAPComponents.OPENSTACK_ADAPTER);
            httpClient.addAdditionalHeader("Authorization", stringVariable(execution, "BasicAuthHeaderValuePO"));
            Response response = httpClient.delete(vnfAdapterRequest);

            execution.setVariable(prefix + "deleteNetworkResponse", response.readEntity(String.class));
            execution.setVariable(prefix + "networkReturnCode", response.getStatus());

        } catch (Exception ex) {
            // caught exception
            String exceptionMessage =
                    "Bpmn error encountered in DoDeleteNetworkInstance, sendRequestToVnfAdapter() - " + ex.getMessage();
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), exceptionMessage,
                    "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + ex);
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }
    }

    public void prepareSDNCRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareSDNCRequest of DoDeleteNetworkInstance ");

        try {
            // get variables
            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String deleteNetworkInput = stringVariable(execution, prefix + "networkRequest");

            String networkId = "";
            if (Boolean.TRUE.equals(utils.nodeExists(deleteNetworkInput, "network-id"))) {
                networkId = nodeText(deleteNetworkInput, "network-id");
            }
            if ("null".equals(networkId)) {
                networkId = "";
            }

            String serviceInstanceId = nodeText(deleteNetworkInput, "service-instance-id");

            // get/set "msoRequestId" and "mso-request-id"
            String requestId = stringVariable(execution, "msoRequestId");
            if (requestId != null) {
                execution.setVariable("mso-request-id", requestId);
            } else {
                requestId = stringVariable(execution, "mso-request-id");
            }
            execution.setVariable(prefix + "requestId", requestId);
            logger.debug(prefix + "requestId " + requestId);
            L3Network queryAAIResponse = (L3Network) execution.getVariable(prefix + "queryAAIResponse");

            SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");
            // 1. prepare delete topology via SDNC Adapter SUBFLOW call
            String sndcTopologyDeleteRequest = sdncAdapterUtils.sdncTopologyRequestV2(execution, deleteNetworkInput,
                    serviceInstanceId, sdncCallback, "delete", "DisconnectNetworkRequest", cloudRegionId, networkId,
                    queryAAIResponse, null);
            String sndcTopologyDeleteRequesAsString = utils.formatXml(sndcTopologyDeleteRequest);
            logger.debug(sndcTopologyDeleteRequesAsString);
            execution.setVariable(prefix + "deleteSDNCRequest", sndcTopologyDeleteRequesAsString);
            logger.debug(prefix + "deleteSDNCRequest - " + "\n" + sndcTopologyDeleteRequesAsString);

        } catch (Exception ex) {
            // caught exception
            String exceptionMessage =
                    "Bpmn error encountered in DoDeleteNetworkInstance, prepareSDNCRequest() - " + ex.getMessage();
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), exceptionMessage,
                    "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + ex);
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareRpcSDNCRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRpcSDNCRequest of DoDeleteNetworkInstance ");

        try {
            // get variables
            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String deleteNetworkInput = stringVariable(execution, prefix + "networkRequest");

            String networkId = "";
            if (Boolean.TRUE.equals(utils.nodeExists(deleteNetworkInput, "network-id"))) {
                networkId = nodeText(deleteNetworkInput, "network-id");
            }
            if ("null".equals(networkId)) {
                networkId = "";
            }

            String serviceInstanceId = nodeText(deleteNetworkInput, "service-instance-id");

            SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");
            // 1. prepare delete topology via SDNC Adapter SUBFLOW call
            String sndcTopologyRollbackRpcRequest =
                    sdncAdapterUtils.sdncTopologyRequestRsrc(execution, deleteNetworkInput, serviceInstanceId,
                            sdncCallback, "unassign", "DeleteNetworkInstance", cloudRegionId, networkId, null);
            String sndcTopologyDeleteRequesAsString = utils.formatXml(sndcTopologyRollbackRpcRequest);
            logger.debug(sndcTopologyDeleteRequesAsString);
            execution.setVariable(prefix + "deleteSDNCRequest", sndcTopologyDeleteRequesAsString);
            logger.debug(prefix + "deleteSDNCRequest - " + "\n" + sndcTopologyDeleteRequesAsString);

        } catch (Exception ex) {
            // caught exception
            String exceptionMessage =
                    "Bpmn error encountered in DoDeleteNetworkInstance, prepareSDNCRequest() - " + ex.getMessage();
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), exceptionMessage,
                    "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + ex);
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareRpcSDNCDeactivate(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRpcSDNCDeactivate() of DoDeleteNetworkInstance ");

        try {

            // get variables
            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String deleteNetworkInput = stringVariable(execution, prefix + "networkRequest");
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");
            String networkId = "";
            if (Boolean.TRUE.equals(utils.nodeExists(deleteNetworkInput, "network-id"))) {
                networkId = nodeText(deleteNetworkInput, "network-id");
            }
            if ("null".equals(networkId)) {
                networkId = "";
            }
            String serviceInstanceId = nodeText(deleteNetworkInput, "service-instance-id");

            String sndcTopologyRollbackRpcRequest =
                    sdncAdapterUtils.sdncTopologyRequestRsrc(execution, deleteNetworkInput, serviceInstanceId,
                            sdncCallback, "deactivate", "DeleteNetworkInstance", cloudRegionId, networkId, null);
            String sndcTopologyRollbackRpcRequestAsString = utils.formatXml(sndcTopologyRollbackRpcRequest);
            execution.setVariable(prefix + "deactivateSDNCRequest", sndcTopologyRollbackRpcRequestAsString);
            logger.debug(" Preparing request for RPC SDNC Topology deactivate - " + "\n"
                    + sndcTopologyRollbackRpcRequestAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoDeleteNetworkInstance flow. prepareRpcSDNCActivateRollback() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void validateSDNCResponse(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside validateSDNCResponse of DoDeleteNetworkInstance ");

        String response = stringVariable(execution, prefix + "deleteSDNCResponse");
        boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
        WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");

        SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
        sdncAdapterUtils.validateSDNCResponse(execution, response, workflowException, successIndicator);
        // reset variable
        String deleteSDNCResponseDecodeXml = stringVariable(execution, prefix + "deleteSDNCResponse");
        deleteSDNCResponseDecodeXml =
                deleteSDNCResponseDecodeXml.replace("<?xml version=\"1.0\" encoding=\"UTF-8\"?>", "");
        execution.setVariable(prefix + "deleteSDNCResponse", deleteSDNCResponseDecodeXml);

        if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) { // from sdnc util,
                                                                                          // prefix+"sdncResponseSuccess"
            execution.setVariable(prefix + "isSdncRollbackNeeded", true); //
            execution.setVariable(prefix + "isPONR", true);
            logger.debug("Successfully Validated SDNC Response");
        } else {
            logger.debug("Did NOT Successfully Validated SDNC Response");
            throw new BpmnError("MSOWorkflowException");
        }

    }

    public void validateRpcSDNCDeactivateResponse(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside validateRpcSDNCDeactivateResponse() of DoDeleteNetworkInstance ");

        String response = stringVariable(execution, prefix + "deactivateSDNCResponse");
        boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
        WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");

        SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
        sdncAdapterUtils.validateSDNCResponse(execution, response, workflowException, successIndicator);
        // reset variable
        String assignSDNCResponseDecodeXml = stringVariable(execution, prefix + "deactivateSDNCResponse");
        assignSDNCResponseDecodeXml =
                assignSDNCResponseDecodeXml.replace("<?xml version=\"1.0\" encoding=\"UTF-8\"?>", "");
        execution.setVariable(prefix + "deactivateSDNCResponse", assignSDNCResponseDecodeXml);

        if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) { // from sdnc util,
                                                                                          // prefix+"sdncResponseSuccess"
            execution.setVariable(prefix + "isSdncDeactivateRollbackNeeded", true);
            logger.debug("Successfully Validated Rpc SDNC Activate Response");

        } else {
            logger.debug("Did NOT Successfully Validated Rpc SDNC Deactivate Response");
            throw new BpmnError("MSOWorkflowException");
        }

    }

    public void prepareRpcSDNCDeactivateRollback(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRpcSDNCDeactivateRollback() of DoDeleteNetworkInstance ");

        try {

            // get variables
            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String deleteNetworkInput = stringVariable(execution, prefix + "networkRequest");
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");
            String deactivateSDNCResponse = stringVariable(execution, prefix + "deactivateSDNCResponse");
            String networkId = nodeText(deactivateSDNCResponse, "network-id");
            if ("null".equals(networkId)) {
                networkId = "";
            }
            String serviceInstanceId = nodeText(deleteNetworkInput, "service-instance-id");

            // 2. prepare rollback topology via SDNC Adapter SUBFLOW call
            String sndcTopologyRollbackRpcRequest =
                    sdncAdapterUtils.sdncTopologyRequestRsrc(execution, deleteNetworkInput, serviceInstanceId,
                            sdncCallback, "activate", "CreateNetworkInstance", cloudRegionId, networkId, null);
            String sndcTopologyRollbackRpcRequestAsString = utils.formatXml(sndcTopologyRollbackRpcRequest);
            execution.setVariable(prefix + "rollbackDeactivateSDNCRequest", sndcTopologyRollbackRpcRequestAsString);
            logger.debug(" Preparing request for RPC SDNC Topology 'activate-CreateNetworkInstance' rollback . . . - "
                    + "\n" + sndcTopologyRollbackRpcRequestAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoDeleteNetworkInstance flow. prepareRpcSDNCDeactivateRollback() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareRollbackData(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRollbackData() of DoDeleteNetworkInstance ");

        try {

            Map<String, String> rollbackData = new HashMap<String, String>();
            String rollbackNetworkRequest = stringVariable(execution, prefix + "rollbackNetworkRequest");
            if (rollbackNetworkRequest != null) {
                if (!"".equals(rollbackNetworkRequest)) {
                    rollbackData.put("rollbackNetworkRequest",
                            stringVariable(execution, prefix + "rollbackNetworkRequest"));
                }
            }
            String rollbackDeactivateSDNCRequest = stringVariable(execution, prefix + "rollbackDeactivateSDNCRequest");
            if (rollbackDeactivateSDNCRequest != null) {
                if (!"".equals(rollbackDeactivateSDNCRequest)) {
                    rollbackData.put("rollbackDeactivateSDNCRequest",
                            stringVariable(execution, prefix + "rollbackDeactivateSDNCRequest"));
                }
            }
            execution.setVariable("rollbackData", rollbackData);
            logger.debug("** rollbackData : " + rollbackData);

            execution.setVariable("WorkflowException", execution.getVariable("WorkflowException"));
            logger.debug("** WorkflowException : " + execution.getVariable("WorkflowException"));

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoDeleteNetworkInstance flow. prepareRollbackData() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void postProcessResponse(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside postProcessResponse of DoDeleteNetworkInstance ");

        try {

            logger.debug(" ***** Is Exception Encountered (isException)? : "
                    + execution.getVariable(prefix + "isException"));
            if (Boolean.FALSE.equals(execution.getVariable(prefix + "isException"))) {
                execution.setVariable(prefix + "Success", true);
                execution.setVariable("WorkflowException", null);
                if (Boolean.TRUE.equals(execution.getVariable(prefix + "isSilentSuccess"))) {
                    execution.setVariable("rolledBack", false);
                } else {
                    execution.setVariable("rolledBack", true);
                }
                prepareSuccessRollbackData(execution); // populate rollbackData

            } else {
                execution.setVariable(prefix + "Success", false);
                execution.setVariable("rollbackData", null);
                String exceptionMessage = " Exception encountered in MSO Bpmn. ";
                if (execution.getVariable("workflowException") != null) { // Output of Rollback flow.
                    logger.debug(" ***** workflowException: " + execution.getVariable("workflowException"));
                    WorkflowException wfex = (WorkflowException) execution.getVariable("workflowException");
                    exceptionMessage = wfex.getErrorMessage();
                } else {
                    if (execution.getVariable(prefix + "WorkflowException") != null) {
                        WorkflowException pwfex =
                                (WorkflowException) execution.getVariable(prefix + "WorkflowException");
                        exceptionMessage = pwfex.getErrorMessage();
                    } else {
                        if (execution.getVariable("WorkflowException") != null) {
                            WorkflowException pwfex = (WorkflowException) execution.getVariable("WorkflowException");
                            exceptionMessage = pwfex.getErrorMessage();
                        }
                    }
                }

                // going to the Main flow: a-la-carte or macro
                logger.debug(" ***** postProcessResponse(), BAD !!!");
                exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);
                throw new BpmnError("MSOWorkflowException");

            }

        } catch (BpmnError b) {
            logger.debug("Rethrowing MSOWorkflowException");
            throw b;

        } catch (Exception ex) {
            // caught exception
            String exceptionMessage =
                    "Bpmn error encountered in DoDeleteNetworkInstance, postProcessResponse() - " + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);
            throw new BpmnError("MSOWorkflowException");

        }

    }

    public void prepareSuccessRollbackData(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareSuccessRollbackData() of DoDeleteNetworkInstance ");

        try {

            if (!"1610".equals(execution.getVariable("sdncVersion"))) {
                prepareRpcSDNCDeactivateRollback(execution);
                prepareRpcSDNCUnassignRollback(execution);
            } else {
                prepareSDNCRollback(execution);
            }

            Map<String, String> rollbackData = new HashMap<String, String>();
            String rollbackSDNCRequest = stringVariable(execution, prefix + "rollbackSDNCRequest");
            if (rollbackSDNCRequest != null) {
                if (!"".equals(rollbackSDNCRequest)) {
                    rollbackData.put("rollbackSDNCRequest", stringVariable(execution, prefix + "rollbackSDNCRequest"));
                }
            }
            String rollbackNetworkRequest = stringVariable(execution, prefix + "rollbackNetworkRequest");
            if (rollbackNetworkRequest != null) {
                if (!"".equals(rollbackNetworkRequest)) {
                    rollbackData.put("rollbackNetworkRequest",
                            stringVariable(execution, prefix + "rollbackNetworkRequest"));
                }
            }
            String rollbackDeactivateSDNCRequest = stringVariable(execution, prefix + "rollbackDeactivateSDNCRequest");
            if (rollbackDeactivateSDNCRequest != null) {
                if (!"".equals(rollbackDeactivateSDNCRequest)) {
                    rollbackData.put("rollbackDeactivateSDNCRequest",
                            stringVariable(execution, prefix + "rollbackDeactivateSDNCRequest"));
                }
            }
            execution.setVariable("rollbackData", rollbackData);

            logger.debug("** rollbackData : " + rollbackData);
            execution.setVariable("WorkflowException", null);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoDeleteNetworkInstance flow. prepareSuccessRollbackData() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareRpcSDNCUnassignRollback(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRpcSDNCUnassignRollbac() of DoDeleteNetworkInstance ");

        try {

            // get variables
            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String deleteNetworkInput = stringVariable(execution, prefix + "networkRequest");

            String deleteSDNCResponse = stringVariable(execution, prefix + "deleteSDNCResponse");
            String networkId = nodeText(deleteSDNCResponse, "network-id");
            if ("null".equals(networkId)) {
                networkId = "";
            }
            String serviceInstanceId = nodeText(deleteNetworkInput, "service-instance-id");

            SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");
            // 1. prepare delete topology via SDNC Adapter SUBFLOW call
            String sndcTopologyRollbackRpcRequest =
                    sdncAdapterUtils.sdncTopologyRequestRsrc(execution, deleteNetworkInput, serviceInstanceId,
                            sdncCallback, "assign", "CreateNetworkInstance", cloudRegionId, networkId, null);
            String sndcTopologyDeleteRequesAsString = utils.formatXml(sndcTopologyRollbackRpcRequest);
            logger.debug(sndcTopologyDeleteRequesAsString);
            execution.setVariable(prefix + "rollbackSDNCRequest", sndcTopologyDeleteRequesAsString);
            logger.debug(prefix + "rollbackSDNCRequest" + "\n" + sndcTopologyDeleteRequesAsString);
            logger.debug(" Preparing request for RPC SDNC Topology 'assign-CreateNetworkInstance' rollback . . . - "
                    + "\n" + sndcTopologyDeleteRequesAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoDeleteNetworkInstance flow. prepareRpcSDNCUnassignRollback() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareSDNCRollback(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareSDNCRollback of DoDeleteNetworkInstance ");

        try {

            // get variables
            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String deleteNetworkInput = stringVariable(execution, prefix + "networkRequest");

            String networkId = "";
            if (Boolean.TRUE.equals(utils.nodeExists(deleteNetworkInput, "network-id"))) {
                networkId = nodeText(deleteNetworkInput, "network-id");
            }
            if ("null".equals(networkId)) {
                networkId = "";
            }

            String serviceInstanceId = nodeText(deleteNetworkInput, "service-instance-id");

            // get/set "msoRequestId" and "mso-request-id"
            String requestId = stringVariable(execution, "msoRequestId");
            if (requestId != null) {
                execution.setVariable("mso-request-id", requestId);
            } else {
                requestId = stringVariable(execution, "mso-request-id");
            }
            execution.setVariable(prefix + "requestId", requestId);

            L3Network queryAAIResponse = (L3Network) execution.getVariable(prefix + "queryAAIResponse");

            SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");
            // 1. prepare delete topology via SDNC Adapter SUBFLOW call
            String sndcTopologyDeleteRequest = sdncAdapterUtils.sdncTopologyRequestV2(execution, deleteNetworkInput,
                    serviceInstanceId, sdncCallback, "rollback", "DisconnectNetworkRequest", cloudRegionId, networkId,
                    queryAAIResponse, null);
            String sndcTopologyDeleteRequesAsString = utils.formatXml(sndcTopologyDeleteRequest);
            logger.debug(sndcTopologyDeleteRequesAsString);
            execution.setVariable(prefix + "rollbackSDNCRequest", sndcTopologyDeleteRequesAsString);
            logger.debug(prefix + "rollbackSDNCRequest - " + "\n" + sndcTopologyDeleteRequesAsString);
            logger.debug(
                    " Preparing request for RPC SDNC Topology 'rollback-DisconnectNetworkRequest' rollback . . . - "
                            + "\n" + sndcTopologyDeleteRequesAsString);

        } catch (Exception ex) {
            // caught exception
            String exceptionMessage =
                    "Bpmn error encountered in DoDeleteNetworkInstance, prepareSDNCRollback() - " + ex.getMessage();
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), exceptionMessage,
                    "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + ex);
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void setExceptionFlag(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside setExceptionFlag() of DoDeleteNetworkInstance ");

        try {

            execution.setVariable(prefix + "isException", true);

            if (execution.getVariable("SavedWorkflowException1") != null) {
                execution.setVariable(prefix + "WorkflowException", execution.getVariable("SavedWorkflowException1"));
            } else {
                execution.setVariable(prefix + "WorkflowException", execution.getVariable("WorkflowException"));
            }
            logger.debug(prefix + "WorkflowException - " + execution.getVariable(prefix + "WorkflowException"));

        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoDeleteNetworkInstance flow. setExceptionFlag(): " + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);
        }

    }

    // Build Error Section

    public void processJavaException(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        try {
            logger.debug("Caught a Java Exception");
            logger.debug("Started processJavaException Method");
            logger.debug("Variables List: " + execution.getVariables());
            execution.setVariable("UnexpectedError", "Caught a Java Lang Exception"); // Adding this line temporarily
                                                                                      // until this flows error handling
                                                                                      // gets updated
            exceptionUtil.buildWorkflowException(execution, 500, "Caught a Java Lang Exception");

        } catch (Exception e) {
            logger.debug("Caught Exception during processJavaException Method: " + e);
            execution.setVariable("UnexpectedError", "Exception in processJavaException method"); // Adding this line
                                                                                                  // temporarily until
                                                                                                  // this flows error
                                                                                                  // handling gets
                                                                                                  // updated
            exceptionUtil.buildWorkflowException(execution, 500, "Exception in processJavaException method");
        }
        logger.debug("Completed processJavaException Method of " + prefix);
    }


    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private String nodeText(Object xml, String element) {
        return Objects.toString(utils.getNodeText(xml, element), null);
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public String getGroovyClassName() {
        return groovyClassName;
    }

    public void setGroovyClassName(String groovyClassName) {
        this.groovyClassName = groovyClassName;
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

    public SDNCAdapterUtils getSdncAdapterUtils() {
        return sdncAdapterUtils;
    }

    public void setSdncAdapterUtils(SDNCAdapterUtils sdncAdapterUtils) {
        this.sdncAdapterUtils = sdncAdapterUtils;
    }

    public static final class CallRESTQueryAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().callRESTQueryAAI(execution);
        }
    }

    public static final class ValidateSDNCResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().validateSDNCResponse(execution);
        }
    }

    public static final class PostProcessResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().postProcessResponse(execution);
        }
    }

    public static final class PrepareRpcSDNCDeactivateRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().prepareRpcSDNCDeactivateRollback(execution);
        }
    }

    public static final class PrepareRollbackData implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().prepareRollbackData(execution);
        }
    }

    public static final class SetExceptionFlag implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().setExceptionFlag(execution);
        }
    }

    public static final class CallRESTQueryAAICloudRegion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().callRESTQueryAAICloudRegion(execution);
        }
    }

    public static final class PrepareSDNCRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().prepareSDNCRequest(execution);
        }
    }

    public static final class PrepareNetworkRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().prepareNetworkRequest(execution);
        }
    }

    public static final class ProcessJavaException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().processJavaException(execution);
        }
    }

    public static final class PrepareRpcSDNCRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().prepareRpcSDNCRequest(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareRpcSDNCDeactivate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().prepareRpcSDNCDeactivate(execution);
        }
    }

    public static final class ValidateRpcSDNCDeactivateResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteNetworkInstance().validateRpcSDNCDeactivateResponse(execution);
        }
    }
}
