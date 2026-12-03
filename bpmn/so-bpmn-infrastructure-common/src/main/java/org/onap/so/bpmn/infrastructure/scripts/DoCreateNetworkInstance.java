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

import jakarta.ws.rs.NotFoundException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.L3Network;
import org.onap.aai.domain.yang.L3Networks;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aai.domain.yang.RouteTableReference;
import org.onap.aai.domain.yang.RouteTarget;
import org.onap.aai.domain.yang.Subnet;
import org.onap.aai.domain.yang.VpnBinding;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.Relationships;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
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
import org.onap.so.constants.Defaults;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoCreateNetworkInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateNetworkInstance.class);

    private String prefix = "CRENWKI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);
    private NetworkUtils networkUtils = new NetworkUtils(null);
    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();

    private Object className = getClass().getSimpleName();

    public Object InitializeProcessVariables(DelegateExecution execution) {

        execution.setVariable(prefix + "networkRequest", "");
        execution.setVariable(prefix + "rollbackEnabled", null);
        execution.setVariable(prefix + "networkInputs", "");

        execution.setVariable(prefix + "messageId", "");
        execution.setVariable(prefix + "source", "");
        execution.setVariable("BasicAuthHeaderValuePO", "");
        execution.setVariable("BasicAuthHeaderValueSDNC", "");
        execution.setVariable(prefix + "serviceInstanceId", "");
        execution.setVariable("GENGS_type", "");
        execution.setVariable(prefix + "rsrc_endpoint", null);
        execution.setVariable(prefix + "networkOutputs", "");
        execution.setVariable(prefix + "networkId", "");
        execution.setVariable(prefix + "networkName", "");

        execution.setVariable(prefix + "queryNameAAIRequest", "");
        execution.setVariable(prefix + "queryNameAAIResponse", "");
        execution.setVariable(prefix + "aaiNameReturnCode", "");
        execution.setVariable(prefix + "isAAIqueryNameGood", false);

        execution.setVariable(prefix + "queryCloudRegionRequest", "");
        execution.setVariable(prefix + "queryCloudRegionReturnCode", "");
        execution.setVariable(prefix + "queryCloudRegionResponse", "");
        execution.setVariable(prefix + "cloudRegionPo", "");
        execution.setVariable(prefix + "cloudRegionSdnc", "");
        execution.setVariable(prefix + "isCloudRegionGood", false);

        execution.setVariable(prefix + "queryIdAAIRequest", "");
        execution.setVariable(prefix + "queryIdAAIResponse", "");
        execution.setVariable(prefix + "aaiIdReturnCode", "");

        execution.setVariable(prefix + "queryVpnBindingAAIRequest", "");
        execution.setVariable(prefix + "queryVpnBindingAAIResponse", "");
        execution.setVariable(prefix + "aaiQqueryVpnBindingReturnCode", "");
        execution.setVariable(prefix + "vpnBindings", null);
        execution.setVariable(prefix + "vpnCount", 0);
        execution.setVariable(prefix + "routeCollection", "");

        execution.setVariable(prefix + "queryNetworkPolicyAAIRequest", "");
        execution.setVariable(prefix + "queryNetworkPolicyAAIResponse", "");
        execution.setVariable(prefix + "aaiQqueryNetworkPolicyReturnCode", "");
        execution.setVariable(prefix + "networkPolicyUriList", null);
        execution.setVariable(prefix + "networkPolicyCount", 0);
        execution.setVariable(prefix + "networkCollection", "");

        execution.setVariable(prefix + "queryNetworkTableRefAAIRequest", "");
        execution.setVariable(prefix + "queryNetworkTableRefAAIResponse", "");
        execution.setVariable(prefix + "aaiQqueryNetworkTableRefReturnCode", "");
        execution.setVariable(prefix + "networkTableRefUriList", null);
        execution.setVariable(prefix + "networkTableRefCount", 0);
        execution.setVariable(prefix + "tableRefCollection", "");

        execution.setVariable(prefix + "requeryIdAAIRequest", "");
        execution.setVariable(prefix + "requeryIdAAIResponse", "");
        execution.setVariable(prefix + "aaiRequeryIdReturnCode", "");

        execution.setVariable(prefix + "updateContrailAAIUrlRequest", "");
        execution.setVariable(prefix + "updateContrailAAIPayloadRequest", "");
        execution.setVariable(prefix + "updateContrailAAIResponse", "");
        execution.setVariable(prefix + "aaiUpdateContrailReturnCode", "");

        execution.setVariable(prefix + "createNetworkRequest", "");
        execution.setVariable(prefix + "createNetworkResponse", "");
        execution.setVariable(prefix + "rollbackNetworkRequest", "");

        execution.setVariable(prefix + "networkReturnCode", "");

        execution.setVariable(prefix + "isNetworkRollbackNeeded", false);

        execution.setVariable(prefix + "assignSDNCRequest", "");
        execution.setVariable(prefix + "assignSDNCResponse", "");
        execution.setVariable(prefix + "rollbackSDNCRequest", "");

        execution.setVariable(prefix + "sdncReturnCode", "");

        execution.setVariable(prefix + "isSdncRollbackNeeded", false);
        execution.setVariable(prefix + "sdncResponseSuccess", false);

        execution.setVariable(prefix + "activateSDNCRequest", "");
        execution.setVariable(prefix + "activateSDNCResponse", "");
        execution.setVariable(prefix + "rollbackActivateSDNCRequest", "");

        execution.setVariable(prefix + "sdncActivateReturnCode", "");

        execution.setVariable(prefix + "isSdncActivateRollbackNeeded", false);
        execution.setVariable(prefix + "sdncActivateResponseSuccess", false);

        execution.setVariable(prefix + "orchestrationStatus", "");
        execution.setVariable(prefix + "isVnfBindingPresent", false);
        execution.setVariable(prefix + "Success", false);

        execution.setVariable(prefix + "isException", false);
        return null;
    }

    public void preProcessRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("Inside preProcessRequest() of " + className + ".groovy");

        try {

            InitializeProcessVariables(execution);

            execution.setVariable("action", "CREATE");
            String networkRequest = stringVariable(execution, "bpmnRequest");
            if (networkRequest != null) {
                if (networkRequest.contains("requestDetails")) {

                    try {
                        String prettyJson = JsonUtils.prettyJson(networkRequest);
                        logger.debug(" Incoming message formatted . . . : " + "\n" + prettyJson);
                        networkRequest = vidUtils.createXmlNetworkRequestInfra(execution, networkRequest);

                    } catch (Exception ex) {
                        String dataErrorMessage = " Invalid json format Request - " + ex.getMessage();
                        logger.debug(dataErrorMessage);
                        exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
                    }
                } else {

                }
            } else {

                networkRequest = vidUtils.createXmlNetworkRequestInstance(execution);
            }

            networkRequest = utils.formatXml(networkRequest);
            execution.setVariable(prefix + "networkRequest", networkRequest);
            logger.debug(prefix + "networkRequest - " + "\n" + networkRequest);

            boolean rollbackEnabled = networkUtils.isRollbackEnabled(execution, networkRequest);
            execution.setVariable(prefix + "rollbackEnabled", rollbackEnabled);
            logger.debug(prefix + "rollbackEnabled - " + rollbackEnabled);

            String networkInputs = ((String) utils.getNodeXml(networkRequest, "network-inputs", false))
                    .replace("tag0:", "").replace(":tag0", "");
            execution.setVariable(prefix + "networkInputs", networkInputs);
            logger.debug(prefix + "networkInputs - " + "\n" + networkInputs);

            String messageId = stringVariable(execution, "testMessageId"); // for testing
            if (messageId == null || "".equals(messageId)) {
                messageId = UUID.randomUUID().toString();
                logger.debug(prefix + "messageId, random generated: " + messageId);
            } else {
                logger.debug(prefix + "messageId, pre-assigned: " + messageId);
            }
            execution.setVariable(prefix + "messageId", messageId);

            String source = nodeText(networkRequest, "source");
            execution.setVariable(prefix + "source", source);
            logger.debug(prefix + "source - " + source);

            String lcpCloudRegionId = nodeText(networkRequest, "aic-cloud-region");
            if ((lcpCloudRegionId == null) || ("".equals(lcpCloudRegionId)) || ("null".equals(lcpCloudRegionId))) {
                String dataErrorMessage =
                        "Missing value/element: 'lcpCloudRegionId' or 'cloudConfiguration' or 'aic-cloud-region'.";
                logger.debug(" Invalid Request - " + dataErrorMessage);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
            }

            String serviceInstanceId = nodeText(networkRequest, "service-instance-id");
            if ((serviceInstanceId == null) || ("".equals(serviceInstanceId)) || ("null".equals(serviceInstanceId))) {
                String dataErrorMessage = "Missing value/element: 'serviceInstanceId'.";
                logger.debug(" Invalid Request - " + dataErrorMessage);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
            }

            String encodedString = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            execution.setVariable("BasicAuthHeaderValuePO", encodedString);
            execution.setVariable("BasicAuthHeaderValueSDNC", encodedString);

            execution.setVariable(prefix + "serviceInstanceId", serviceInstanceId);
            logger.debug(prefix + "serviceInstanceId - " + serviceInstanceId);

            execution.setVariable("GENGS_type", "service-instance");
            logger.debug("GENGS_type - " + "service-instance");
            logger.debug(" Url for SDNC adapter: "
                    + UrnPropertiesReader.getVariable("mso.adapters.sdnc.endpoint", execution));

            String sdncVersion = stringVariable(execution, "sdncVersion");
            logger.debug("sdncVersion? : " + sdncVersion);

            String networkId = nodeText(networkRequest, "network-id");
            if ((networkId == null) || ("null".equals(networkId))) {
                networkId = "";
            }
            String networkName = nodeText(networkRequest, "network-name");
            if ((networkName == null) || ("null".equals(networkName))) {
                networkName = "";
            }
            String networkOutputs = ("<network-outputs>\n" + "\t                   <network-id>%s</network-id>\n"
                    + "\t                   <network-name>%s</network-name>\n"
                    + "\t                 </network-outputs>").formatted(XmlTool.encode(networkId),
                            XmlTool.encode(networkName));
            execution.setVariable(prefix + "networkOutputs", networkOutputs);
            logger.debug(prefix + "networkOutputs - " + "\n" + networkOutputs);
            execution.setVariable(prefix + "networkId", networkId);
            execution.setVariable(prefix + "networkName", networkName);

        } catch (BpmnError e) {
            throw e;

        } catch (Exception ex) {
            sendSyncError(execution);

            String exceptionMessage = "Exception Encountered in PreProcessRequest() of " + className
                    + ".groovy ***** : " + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void getServiceInstance(DelegateExecution execution) {
        try {
            String serviceInstanceId = stringVariable(execution, "CRENWKI_serviceInstanceId");

            AAIResourcesClient resourceClient = new AAIResourcesClient();
            AAIResourceUri uri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));

            if (!resourceClient.exists(uri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Service instance was not found in aai");
            } else {
                Map<String, String> keys = uri.getURIKeys();
                execution.setVariable("serviceType",
                        keys.get(AAIFluentTypeBuilder.Types.SERVICE_SUBSCRIPTION.getUriParams().serviceType));
                execution.setVariable("subscriberName",
                        keys.get(AAIFluentTypeBuilder.Types.CUSTOMER.getUriParams().globalCustomerId));
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in getServiceInstance. " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void callRESTQueryAAINetworkName(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAINetworkName() of DoCreateNetworkInstance ***** ");

        try {

            String networkInputs = stringVariable(execution, prefix + "networkInputs");
            String networkName = nodeText(networkInputs, "network-name");

            AAIResourcesClient client = new AAIResourcesClient();
            AAIPluralResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Networks())
                    .queryParam("network-name", networkName);
            L3Networks networks = client.get(uri, NotFoundException.class).asBean(L3Networks.class).get();
            L3Network network = networks.getL3Network().get(0);

            execution.setVariable(prefix + "isAAIqueryNameGood", true);
            String orchestrationStatus = network.getOrchestrationStatus();
            execution.setVariable(prefix + "orchestrationStatus", orchestrationStatus.toUpperCase());
            logger.debug(prefix + "orchestrationStatus - " + orchestrationStatus.toUpperCase());
            execution.setVariable("orchestrationStatus", orchestrationStatus);

            logger.debug(prefix + "isAAIqueryNameGood? : " + execution.getVariable(prefix + "isAAIqueryNameGood"));

        } catch (NotFoundException e) {
            logger.debug(" QueryAAINetworkName return code = '404' (Not Found).  Proceed with the Create !!! ");

        } catch (Exception ex) {

            String exceptionMessage =
                    "Bpmn error encountered in DoCreateNetworkInstance flow - callRESTQueryAAINetworkName() -  "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAICloudRegion(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAICloudRegion() of DoCreateNetworkInstance ***** ");

        try {
            String networkInputs = stringVariable(execution, prefix + "networkInputs");
            String cloudRegion = nodeText(networkInputs, "aic-cloud-region");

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
                execution.setVariable(prefix + "isCloudRegionGood", true);

            } else {
                String dataErrorMessage = "QueryAAICloudRegion Unsuccessful. Return Code: "
                        + execution.getVariable(prefix + "queryCloudRegionReturnCode");
                logger.debug(dataErrorMessage);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);

            }

            logger.debug(" is Cloud Region Good: " + execution.getVariable(prefix + "isCloudRegionGood"));

        } catch (BpmnError e) {
            throw e;

        } catch (Exception ex) {

            String exceptionMessage =
                    "Bpmn error encountered in DoCreateNetworkInstance flow - callRESTQueryAAICloudRegion() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAINetworkId(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAINetworkId() of DoCreateNetworkInstance ***** ");

        try {

            String networkId = "";
            String assignSDNCResponse = stringVariable(execution, prefix + "assignSDNCResponse");
            if (!"1610".equals(execution.getVariable("sdncVersion"))) {
                String networkResponseInformation = "";
                try {
                    networkResponseInformation =
                            ((String) utils.getNodeXml(assignSDNCResponse, "network-response-information", false))
                                    .replace("tag0:", "").replace(":tag0", "");
                    networkId = nodeText(networkResponseInformation, "instance-id");
                } catch (Exception ex) {
                    String dataErrorMessage =
                            " SNDC Response network validation for 'instance-id' (network-id) failed: Empty <network-response-information>";
                    logger.debug(dataErrorMessage);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
                }

            } else {
                networkId = nodeText(assignSDNCResponse, "network-id");
            }
            if (networkId == null || "null".equals(networkId)) {
                String dataErrorMessage =
                        "SNDC Response did not contains 'instance-id' or 'network-id' element, or the value is null.";
                logger.debug(dataErrorMessage);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
            } else {
                logger.debug(" SNDC Response network validation for 'instance-id' (network-id)' is good: " + networkId);
            }

            execution.setVariable(prefix + "networkId", networkId);
            String networkName = nodeText(assignSDNCResponse, "network-name");
            execution.setVariable(prefix + "networkName", networkName);

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId))
                    .depth(Depth.ONE);
            L3Network network = client.get(uri, NotFoundException.class).asBean(L3Network.class).get();

            execution.setVariable(prefix + "queryIdAAIResponse", network);

            String netId = network.getNetworkId();
            execution.setVariable(prefix + "networkId", netId);
            String netName = network.getNetworkName();
            execution.setVariable(prefix + "networkName", netName);

        } catch (NotFoundException e) {
            String dataErrorMessage = "Response Error from QueryAAINetworkId is 404 (Not Found).";
            logger.debug(" AAI Query Failed. " + dataErrorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);

        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoCreateNetworkInstance flow. callRESTQueryAAINetworkId() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTReQueryAAINetworkId(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTReQueryAAINetworkId() of DoCreateNetworkInstance ***** ");

        try {

            String networkId = stringVariable(execution, prefix + "networkId");
            String netId = networkId;

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId))
                    .depth(Depth.ONE);
            L3Network network = client.get(uri, NotFoundException.class).asBean(L3Network.class).get();

            execution.setVariable(prefix + "aaiRequeryIdReturnCode", "200");
            execution.setVariable(prefix + "requeryIdAAIResponse", network);

            String netName = network.getNetworkName();
            String networkOutputs = ("<network-outputs>\n" + "                   <network-id>%s</network-id>\n"
                    + "                   <network-name>%s</network-name>\n" + "                 </network-outputs>")
                            .formatted(XmlTool.encode(netId), XmlTool.encode(netName));
            execution.setVariable(prefix + "networkOutputs", networkOutputs);
            logger.debug(" networkOutputs - " + "\n" + networkOutputs);

        } catch (NotFoundException e) {
            String dataErrorMessage = "Response Error from ReQueryAAINetworkId is 404 (Not Found).";
            logger.debug(" AAI ReQuery Failed. - " + dataErrorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);

        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoCreateNetworkInstance flow. callRESTReQueryAAINetworkId() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAINetworkVpnBinding(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAINetworkVpnBinding() of DoCreateNetworkInstance ***** ");

        try {

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.network().l3Network(stringVariable(execution, prefix + "networkId")));
            Optional<Relationships> relationships = client.get(uri, NotFoundException.class).getRelationships();
            if (relationships.isPresent()) {
                List<AAIResourceUri> uris = relationships.get().getRelatedUris(Types.VPN_BINDING);

                logger.debug(prefix + "vpnCount - " + uris.size());

                if (uris.size() > 0) {
                    String routeTargets = "";
                    for (AAIResourceUri u : uris) {

                        AAIResultWrapper wrapper = client.get(u.depth(Depth.TWO), NotFoundException.class);
                        Optional<VpnBinding> binding = wrapper.asBean(VpnBinding.class);

                        String routeTarget = "";
                        String routeRole = "";
                        if (binding.get().getRouteTargets() != null) {
                            List<RouteTarget> targets = binding.get().getRouteTargets().getRouteTarget();
                            for (RouteTarget target : targets) {
                                routeTarget = target.getGlobalRouteTarget();
                                routeRole = target.getRouteTargetRole();
                                routeTargets += "<routeTargets>" + "\n" + " <routeTarget>" + routeTarget
                                        + "</routeTarget>" + "\n" + " <routeTargetRole>" + routeRole
                                        + "</routeTargetRole>" + "\n" + "</routeTargets>" + "\n";
                            }
                        }

                    } // end loop

                    execution.setVariable(prefix + "routeCollection", routeTargets);
                    logger.debug(prefix + "routeCollection - " + "\n" + routeTargets);

                } else {

                    execution.setVariable(prefix + "aaiQqueryVpnBindingReturnCode", "200");
                    AaiUtil aaiUriUtil = new AaiUtil(this);
                    String schemaVersion = aaiUriUtil.getNamespace();
                    String aaiStubResponse =
                            ("\t<rest:payload contentType=\"text/xml\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\">\n"
                                    + "\t\t\t\t\t\t\t<vpn-binding xmlns=\"%s\">\n"
                                    + "\t\t\t\t\t\t      <global-route-target/>\n" + "\t\t\t\t\t\t\t</vpn-binding>\n"
                                    + "\t\t\t\t\t\t</rest:payload>").formatted(schemaVersion);
                    String aaiStubResponseAsXml = utils.formatXml(aaiStubResponse);
                    execution.setVariable(prefix + "queryVpnBindingAAIResponse", aaiStubResponseAsXml);
                    execution.setVariable(prefix + "routeCollection", "<routeTargets/>");
                    logger.debug(" No vpnBinding, using this stub as response - " + "\n" + aaiStubResponseAsXml);

                }
            }

        } catch (NotFoundException e) {
            logger.debug("Response Error from AAINetworkVpnBinding is 404 (Not Found).");
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Response Error from AAINetworkVpnBinding is 404 (Not Found).");
        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoCreateNetworkInstance flow. callRESTQueryAAINetworkVpnBinding() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAINetworkPolicy(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAINetworkPolicy() of DoCreateNetworkInstance ***** ");

        try {
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.network().l3Network(stringVariable(execution, prefix + "networkId")));
            Optional<Relationships> relationships = client.get(uri, NotFoundException.class).getRelationships();
            if (relationships.isPresent()) {
                List<AAIResourceUri> uris = relationships.get().getRelatedUris(Types.NETWORK_POLICY);

                execution.setVariable(prefix + "networkPolicyCount", uris.size());
                logger.debug(prefix + "networkPolicyCount - " + uris.size());

                if (uris.size() > 0) {

                    String networkPolicies = "";

                    for (AAIResourceUri u : uris) {

                        NetworkPolicy p = client.get(u, NotFoundException.class).asBean(NetworkPolicy.class).get();

                        execution.setVariable(prefix + "aaiQqueryNetworkPolicyReturnCode", "200");

                        String networkPolicy = p.getNetworkPolicyFqdn();
                        networkPolicies += "<policyFqdns>" + networkPolicy + "</policyFqdns>" + "\n";

                    } // end loop

                    execution.setVariable(prefix + "networkCollection", networkPolicies);
                    logger.debug(prefix + "networkCollection - " + "\n" + networkPolicies);

                } else {

                    execution.setVariable(prefix + "aaiQqueryNetworkPolicyReturnCode", "200");
                    AaiUtil aaiUriUtil = new AaiUtil(this);
                    String schemaVersion = aaiUriUtil.getNamespace();
                    String aaiStubResponse =
                            ("\t<rest:payload contentType=\"text/xml\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\">\n"
                                    + "\t\t\t\t\t\t\t<network-policy xmlns=\"%s\">\n"
                                    + "\t\t\t\t\t\t\t  <network-policy-fqdn/>\n"
                                    + "                            </network-policy>\n" + "\t\t\t\t\t\t</rest:payload>")
                                            .formatted(schemaVersion);
                    String aaiStubResponseAsXml = utils.formatXml(aaiStubResponse);
                    execution.setVariable(prefix + "queryNetworkPolicyAAIResponse", aaiStubResponseAsXml);
                    execution.setVariable(prefix + "networkCollection", "<policyFqdns/>");
                    logger.debug(" No net policies, using this stub as response - " + "\n" + aaiStubResponseAsXml);

                }
            }
        } catch (NotFoundException e) {
            String dataErrorMessage = "Response Error from QueryAAINetworkPolicy is 404 (Not Found).";
            logger.debug(dataErrorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);

        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoCreateNetworkInstance flow. callRESTQueryAAINetworkPolicy() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAINetworkTableRef(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAINetworkTableRef() of DoCreateNetworkInstance ***** ");

        try {

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.network().l3Network(stringVariable(execution, prefix + "networkId")));
            Optional<Relationships> relationships = client.get(uri, NotFoundException.class).getRelationships();
            if (relationships.isPresent()) {
                List<AAIResourceUri> uris = relationships.get().getRelatedUris(Types.ROUTE_TABLE_REFERENCE);

                execution.setVariable(prefix + "networkTableRefCount", uris.size());
                logger.debug(prefix + "networkTableRefCount - " + uris.size());

                if (uris.size() > 0) {

                    String networkTableRefs = "";
                    for (AAIResourceUri u : uris) {

                        RouteTableReference rt =
                                client.get(u, NotFoundException.class).asBean(RouteTableReference.class).get();

                        String networkTableRef = rt.getRouteTableReferenceFqdn();
                        networkTableRefs += "<routeTableFqdns>" + networkTableRef + "</routeTableFqdns>" + "\n";

                    } // end loop

                    execution.setVariable(prefix + "tableRefCollection", networkTableRefs);
                    logger.debug(prefix + "tableRefCollection - " + "\n" + networkTableRefs);

                } else {

                    execution.setVariable(prefix + "aaiQqueryNetworkTableRefReturnCode", "200");
                    AaiUtil aaiUriUtil = new AaiUtil(this);
                    String schemaVersion = aaiUriUtil.getNamespace();
                    String aaiStubResponse =
                            ("\t<rest:payload contentType=\"text/xml\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\">\n"
                                    + "\t\t\t\t\t\t\t<route-table-references xmlns=\"%s\">\n"
                                    + "\t\t\t\t\t\t\t  <route-table-reference-fqdn/>\n"
                                    + "                            </route-table-references>\n"
                                    + "\t\t\t\t\t\t</rest:payload>").formatted(schemaVersion);
                    String aaiStubResponseAsXml = utils.formatXml(aaiStubResponse);
                    execution.setVariable(prefix + "queryNetworkTableRefAAIResponse", aaiStubResponseAsXml);
                    execution.setVariable(prefix + "tableRefCollection", "<routeTableFqdns/>");
                    logger.debug(
                            " No net table references, using this stub as response - " + "\n" + aaiStubResponseAsXml);

                }
            }

        } catch (NotFoundException e) {
            String dataErrorMessage = "Response Error from QueryAAINetworkTableRef is 404 (Not Found).";
            logger.debug(dataErrorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);

        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoCreateNetworkInstance flow. callRESTQueryAAINetworkTableRef() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTUpdateContrailAAINetwork(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace(" ***** Inside callRESTUpdateContrailAAINetwork() of DoCreateNetworkInstance ***** ");

        try {

            String networkId = stringVariable(execution, prefix + "networkId");
            L3Network requeryIdAAIResponse = (L3Network) execution.getVariable(prefix + "requeryIdAAIResponse");
            String createNetworkResponse = stringVariable(execution, prefix + "createNetworkResponse");

            L3Network l3Network = new L3Network();
            if (StringUtils.isBlank(requeryIdAAIResponse.getHeatStackId())) {
                if (Boolean.TRUE.equals(utils.nodeExists(createNetworkResponse, "networkStackId"))) {
                    l3Network.setHeatStackId(nodeText(createNetworkResponse, "networkStackId"));
                }
            }
            if (StringUtils.isBlank(requeryIdAAIResponse.getNeutronNetworkId())) {
                if (Boolean.TRUE.equals(utils.nodeExists(createNetworkResponse, "neutronNetworkId"))) {
                    l3Network.setNeutronNetworkId(nodeText(createNetworkResponse, "neutronNetworkId"));
                }
            }
            if (StringUtils.isBlank(requeryIdAAIResponse.getContrailNetworkFqdn())) {
                if (Boolean.TRUE.equals(utils.nodeExists(createNetworkResponse, "networkFqdn"))) {
                    l3Network.setContrailNetworkFqdn(nodeText(createNetworkResponse, "networkFqdn"));
                }
            }

            String status = nodeText(createNetworkResponse, "orchestration-status");
            if ("pending-create".equals(status) || "PendingCreate".equals(status)) {
                l3Network.setOrchestrationStatus("Created");
            } else {
                l3Network.setOrchestrationStatus("Active");
            }

            logger.debug("Updating l3-network in AAI");

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId));
            client.update(uri, l3Network);

            if (requeryIdAAIResponse.getSubnets() != null) {
                for (Subnet s : requeryIdAAIResponse.getSubnets().getSubnet()) {
                    String subnetOrchStatus = s.getOrchestrationStatus();
                    String subnetId = s.getSubnetId();
                    Subnet subnet = new Subnet();
                    subnet.setNeutronSubnetId(networkUtils.extractNeutSubId(createNetworkResponse, subnetId));
                    if ("pending-create".equals(subnetOrchStatus) || "PendingCreate".equals(subnetOrchStatus)) {
                        subnet.setOrchestrationStatus("Created");
                    } else {
                        subnet.setOrchestrationStatus("Active");
                    }

                    logger.debug("Updating subnet in AAI");
                    AAIResourceUri subUri = AAIUriFactory
                            .createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId).subnet(subnetId));
                    client.update(subUri, subnet);

                }
            }

            String rollbackEnabled = stringVariable(execution, prefix + "rollbackEnabled");
            if ("true".equals(rollbackEnabled)) {
                execution.setVariable(prefix + "isPONR", false);
            } else {
                execution.setVariable(prefix + "isPONR", true);
            }
            logger.debug(prefix + "isPONR" + ": " + execution.getVariable(prefix + "isPONR"));

        } catch (BpmnError e) {
            throw e;
        } catch (NotFoundException e) {
            String dataErrorMessage = " Response Error from UpdateContrailAAINetwork is 404 (Not Found).";
            logger.debug(dataErrorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoCreateNetworkInstance flow. callRESTUpdateContrailAAINetwork() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);
        }
    }

    public void prepareCreateNetworkRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareCreateNetworkRequest() of DoCreateNetworkInstance");

        try {

            String requestId = stringVariable(execution, "msoRequestId");
            if (requestId == null) {
                requestId = stringVariable(execution, "mso-request-id");
            }
            String messageId = stringVariable(execution, prefix + "messageId");
            String source = stringVariable(execution, prefix + "source");

            String requestInput = stringVariable(execution, prefix + "networkRequest");
            L3Network queryIdResponse = (L3Network) execution.getVariable(prefix + "queryIdAAIResponse");
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionPo");
            String backoutOnFailure = stringVariable(execution, prefix + "rollbackEnabled");

            String routeCollection = stringVariable(execution, prefix + "routeCollection");
            String policyCollection = stringVariable(execution, prefix + "networkCollection");
            String tableCollection = stringVariable(execution, prefix + "tableRefCollection");
            Object createNetworkRequest = networkUtils.CreateNetworkRequestV2(execution, requestId, messageId,
                    requestInput, queryIdResponse, routeCollection, policyCollection, tableCollection, cloudRegionId,
                    backoutOnFailure, source);

            String buildDeleteNetworkRequestAsString = utils.formatXml(createNetworkRequest);
            buildDeleteNetworkRequestAsString =
                    buildDeleteNetworkRequestAsString.replace(":w1aac13n0", "").replace("w1aac13n0:", "");

            execution.setVariable(prefix + "createNetworkRequest", buildDeleteNetworkRequestAsString);
            logger.debug(prefix + "createNetworkRequest - " + "\n" + buildDeleteNetworkRequestAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoCreateNetworkInstance flow. prepareCreateNetworkRequest() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareSDNCRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareSDNCRequest() of DoCreateNetworkInstance");

        try {

            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String createNetworkInput = stringVariable(execution, prefix + "networkRequest");
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");

            String networkId = stringVariable(execution, prefix + "networkId");
            String serviceInstanceId = stringVariable(execution, prefix + "serviceInstanceId");

            String requestId = stringVariable(execution, "msoRequestId");
            if (requestId != null) {
                execution.setVariable("mso-request-id", requestId);
            } else {
                requestId = stringVariable(execution, "mso-request-id");
            }
            execution.setVariable(prefix + "requestId", requestId);

            String sndcTopologyCreateRequest =
                    sdncAdapterUtils.sdncTopologyRequestV2(execution, createNetworkInput, serviceInstanceId,
                            sdncCallback, "assign", "NetworkActivateRequest", cloudRegionId, networkId, null, null);

            String sndcTopologyCreateRequesAsString = utils.formatXml(sndcTopologyCreateRequest);
            execution.setVariable(prefix + "assignSDNCRequest", sndcTopologyCreateRequesAsString);
            logger.debug(prefix + "assignSDNCRequest - " + "\n" + sndcTopologyCreateRequesAsString);

        } catch (Exception ex) {
            String exceptionMessage = " Bpmn error encountered in DoCreateNetworkInstance flow. prepareSDNCRequest() - "
                    + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareRpcSDNCRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRpcSDNCRequest() of DoCreateNetworkInstance");

        try {

            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String createNetworkInput = stringVariable(execution, prefix + "networkRequest");
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");

            String networkId = stringVariable(execution, prefix + "networkId");
            String serviceInstanceId = stringVariable(execution, prefix + "serviceInstanceId");

            String sndcTopologyCreateRequest = sdncAdapterUtils.sdncTopologyRequestRsrc(execution, createNetworkInput,
                    serviceInstanceId, sdncCallback, "assign", "CreateNetworkInstance", cloudRegionId, networkId, null);

            String sndcTopologyCreateRequesAsString = utils.formatXml(sndcTopologyCreateRequest);
            execution.setVariable(prefix + "assignSDNCRequest", sndcTopologyCreateRequesAsString);
            logger.debug(prefix + "assignSDNCRequest - " + "\n" + sndcTopologyCreateRequesAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoCreateNetworkInstance flow. prepareRpcSDNCRequest() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareRpcSDNCActivateRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRpcSDNCActivateRequest() of DoCreateNetworkInstance");

        try {

            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String createNetworkInput = stringVariable(execution, prefix + "networkRequest");
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");
            String networkId = stringVariable(execution, prefix + "networkId");
            String serviceInstanceId = stringVariable(execution, prefix + "serviceInstanceId");

            String sndcTopologyCreateRequest =
                    sdncAdapterUtils.sdncTopologyRequestRsrc(execution, createNetworkInput, serviceInstanceId,
                            sdncCallback, "activate", "CreateNetworkInstance", cloudRegionId, networkId, null);

            String sndcTopologyCreateRequesAsString = utils.formatXml(sndcTopologyCreateRequest);
            execution.setVariable(prefix + "activateSDNCRequest", sndcTopologyCreateRequesAsString);
            logger.debug(prefix + "activateSDNCRequest - " + "\n" + sndcTopologyCreateRequesAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoCreateNetworkInstance flow. prepareRpcSDNCActivateRequest() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void validateCreateNetworkResponse(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside validateNetworkResponse() of DoCreateNetworkInstance");

        try {
            String networkResponse = stringVariable(execution, prefix + "createNetworkResponse");
            if (networkResponse == null) {
                networkResponse = ""; // reset
            }

            execution.setVariable(prefix + "isNetworkRollbackNeeded", true);
            execution.setVariable(prefix + "createNetworkResponse", networkResponse);
            logger.debug(" Network Adapter create Success Response - " + "\n" + networkResponse);

            String rollbackData = ((String) utils.getNodeXml(networkResponse, "rollback", false)).replace("tag0:", "")
                    .replace(":tag0", "");
            rollbackData = rollbackData.replace("rollback>", "networkRollback>");
            String rollbackNetwork =
                    ("<rollbackNetworkRequest>\n" + "\t\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t</rollbackNetworkRequest>")
                            .formatted(rollbackData);
            String rollbackNetworkXml = utils.formatXml(rollbackNetwork);
            execution.setVariable(prefix + "rollbackNetworkRequest", rollbackNetworkXml);
            logger.debug(" Network Adapter rollback data - " + "\n" + rollbackNetworkXml);

        } catch (BpmnError e) {
            throw e;

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoCreateNetworkInstance flow. validateCreateNetworkResponse() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void validateSDNCResponse(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside validateSDNCResponse() of DoCreateNetworkInstance");

        String response = stringVariable(execution, prefix + "assignSDNCResponse");
        boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
        WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");

        SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
        sdncAdapterUtils.validateSDNCResponse(execution, response, workflowException, successIndicator);

        String assignSDNCResponseDecodeXml = stringVariable(execution, prefix + "assignSDNCResponse");
        assignSDNCResponseDecodeXml =
                assignSDNCResponseDecodeXml.replace("<?xml version=\"1.0\" encoding=\"UTF-8\"?>", "");
        execution.setVariable(prefix + "assignSDNCResponse", assignSDNCResponseDecodeXml);

        if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) { // from sdnc util,
                                                                                          // prefix+"sdncResponseSuccess"
            execution.setVariable(prefix + "isSdncRollbackNeeded", true);
            logger.debug("Successfully Validated SDNC Response");

        } else {
            logger.debug("Did NOT Successfully Validated SDNC Response");
            throw new BpmnError("MSOWorkflowException");
        }

    }

    public void validateRpcSDNCActivateResponse(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside validateRpcSDNCActivateResponse() of DoCreateNetworkInstance");

        String response = stringVariable(execution, prefix + "activateSDNCResponse");
        boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
        WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");

        SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
        sdncAdapterUtils.validateSDNCResponse(execution, response, workflowException, successIndicator);

        String assignSDNCResponseDecodeXml = stringVariable(execution, prefix + "activateSDNCResponse");
        assignSDNCResponseDecodeXml =
                assignSDNCResponseDecodeXml.replace("<?xml version=\"1.0\" encoding=\"UTF-8\"?>", "");
        execution.setVariable(prefix + "activateSDNCResponse", assignSDNCResponseDecodeXml);

        if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) { // from sdnc util,
                                                                                          // prefix+"sdncResponseSuccess"
            execution.setVariable(prefix + "isSdncActivateRollbackNeeded", true);
            logger.debug("Successfully Validated Rpc SDNC Activate Response");

        } else {
            logger.debug("Did NOT Successfully Validated Rpc SDNC Activate Response");
            throw new BpmnError("MSOWorkflowException");
        }

    }

    public void prepareSDNCRollbackRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareSDNCRollbackRequest() of DoCreateNetworkInstance");

        try {

            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String createNetworkInput = stringVariable(execution, prefix + "networkRequest");
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");
            String assignSDNCResponse = stringVariable(execution, prefix + "assignSDNCResponse");
            String networkId = stringVariable(execution, prefix + "networkId");
            if ("null".equals(networkId)) {
                networkId = "";
            }
            String serviceInstanceId = stringVariable(execution, prefix + "serviceInstanceId");

            String sndcTopologyRollbackRequest =
                    sdncAdapterUtils.sdncTopologyRequestV2(execution, createNetworkInput, serviceInstanceId,
                            sdncCallback, "rollback", "NetworkActivateRequest", cloudRegionId, networkId, null, null);
            String sndcTopologyRollbackRequestAsString = utils.formatXml(sndcTopologyRollbackRequest);
            execution.setVariable(prefix + "rollbackSDNCRequest", sndcTopologyRollbackRequestAsString);
            logger.debug(" Preparing request for SDNC Topology 'rollback-NetworkActivateRequest' rollback . . . - "
                    + "\n" + sndcTopologyRollbackRequestAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoCreateNetworkInstance flow. prepareSDNCRollbackRequest() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareRpcSDNCRollbackRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRpcSDNCRollbackRequest() of DoCreateNetworkInstance");

        try {

            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String createNetworkInput = stringVariable(execution, prefix + "networkRequest");
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");
            String assignSDNCResponse = stringVariable(execution, prefix + "assignSDNCResponse");
            String networkId = stringVariable(execution, prefix + "networkId");
            if ("null".equals(networkId)) {
                networkId = "";
            }
            String serviceInstanceId = stringVariable(execution, prefix + "serviceInstanceId");

            String sndcTopologyRollbackRpcRequest =
                    sdncAdapterUtils.sdncTopologyRequestRsrc(execution, createNetworkInput, serviceInstanceId,
                            sdncCallback, "unassign", "DeleteNetworkInstance", cloudRegionId, networkId, null);
            String sndcTopologyRollbackRpcRequestAsString = utils.formatXml(sndcTopologyRollbackRpcRequest);
            execution.setVariable(prefix + "rollbackSDNCRequest", sndcTopologyRollbackRpcRequestAsString);
            logger.debug(" Preparing request for SDNC Topology 'unassign-DeleteNetworkInstance' rollback . . . - "
                    + "\n" + sndcTopologyRollbackRpcRequestAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoCreateNetworkInstance flow. prepareRpcSDNCRollbackRequest() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareRpcSDNCActivateRollback(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRpcSDNCActivateRollback() of DoCreateNetworkInstance");

        try {

            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String createNetworkInput = stringVariable(execution, prefix + "networkRequest");
            String cloudRegionId = stringVariable(execution, prefix + "cloudRegionSdnc");
            String activateSDNCResponse = stringVariable(execution, prefix + "activateSDNCResponse");
            String networkId = stringVariable(execution, prefix + "networkId");
            if ("null".equals(networkId)) {
                networkId = "";
            }
            String serviceInstanceId = stringVariable(execution, prefix + "serviceInstanceId");

            String sndcTopologyRollbackRpcRequest =
                    sdncAdapterUtils.sdncTopologyRequestRsrc(execution, createNetworkInput, serviceInstanceId,
                            sdncCallback, "deactivate", "DeleteNetworkInstance", cloudRegionId, networkId, null);
            String sndcTopologyRollbackRpcRequestAsString = utils.formatXml(sndcTopologyRollbackRpcRequest);
            execution.setVariable(prefix + "rollbackActivateSDNCRequest", sndcTopologyRollbackRpcRequestAsString);
            logger.debug(" Preparing request for RPC SDNC Topology 'deactivate-DeleteNetworkInstance' rollback . . . - "
                    + "\n" + sndcTopologyRollbackRpcRequestAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoCreateNetworkInstance flow. prepareRpcSDNCActivateRollback() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareRollbackData(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRollbackData() of DoCreateNetworkInstance");

        try {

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
            String rollbackActivateSDNCRequest = stringVariable(execution, prefix + "rollbackActivateSDNCRequest");
            if (rollbackActivateSDNCRequest != null) {
                if (!"".equals(rollbackActivateSDNCRequest)) {
                    rollbackData.put("rollbackActivateSDNCRequest",
                            stringVariable(execution, prefix + "rollbackActivateSDNCRequest"));
                }
            }
            execution.setVariable("rollbackData", rollbackData);
            logger.debug("** rollbackData : " + rollbackData);

            execution.setVariable("WorkflowException", execution.getVariable(prefix + "WorkflowException"));
            logger.debug("** WorkflowException : " + execution.getVariable("WorkflowException"));

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoCreateNetworkInstance flow. prepareRollbackData() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void postProcessResponse(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside postProcessResponse() of DoCreateNetworkInstance");

        try {

            logger.debug(" ***** Is Exception Encountered (isException)? : "
                    + execution.getVariable(prefix + "isException"));

            if (Boolean.FALSE.equals(execution.getVariable(prefix + "isException"))) {

                execution.setVariable("orchestrationStatus", "");
                execution.setVariable("networkId", execution.getVariable(prefix + "networkId"));
                execution.setVariable("networkName", execution.getVariable(prefix + "networkName"));
                prepareSuccessRollbackData(execution); // populate rollbackData
                execution.setVariable("WorkflowException", null);
                execution.setVariable(prefix + "Success", true);
                logger.debug(" ***** postProcessResponse(), GOOD !!!");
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
                    }
                }

                logger.debug(" ***** postProcessResponse(), BAD !!!");
                exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);
                throw new BpmnError("MSOWorkflowException");
            }

        } catch (BpmnError b) {
            logger.debug("Rethrowing MSOWorkflowException");
            throw b;

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoCreateNetworkInstance flow. postProcessResponse() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);
            throw new BpmnError("MSOWorkflowException");

        }

    }

    public void prepareSuccessRollbackData(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareSuccessRollbackData() of DoCreateNetworkInstance");

        try {

            if (!"1610".equals(execution.getVariable("sdncVersion"))) {
                prepareRpcSDNCRollbackRequest(execution);
                prepareRpcSDNCActivateRollback(execution);
            } else {
                prepareSDNCRollbackRequest(execution);
            }

            Map<String, String> rollbackData = new HashMap<String, String>();
            String rollbackSDNCRequest = stringVariable(execution, prefix + "rollbackSDNCRequest");
            if (rollbackSDNCRequest != null) {
                if (!"".equals(rollbackSDNCRequest)) {
                    rollbackData.put("rollbackSDNCRequest", rollbackSDNCRequest);
                }
            }
            String rollbackNetworkRequest = stringVariable(execution, prefix + "rollbackNetworkRequest");
            if (rollbackNetworkRequest != null) {
                if (!"".equals(rollbackNetworkRequest)) {
                    rollbackData.put("rollbackNetworkRequest", rollbackNetworkRequest);
                }
            }
            String rollbackActivateSDNCRequest = stringVariable(execution, prefix + "rollbackActivateSDNCRequest");
            if (rollbackActivateSDNCRequest != null) {
                if (!"".equals(rollbackActivateSDNCRequest)) {
                    rollbackData.put("rollbackActivateSDNCRequest", rollbackActivateSDNCRequest);
                }
            }
            execution.setVariable("rollbackData", rollbackData);

            logger.debug("** 'rollbackData' for Full Rollback : " + rollbackData);
            execution.setVariable("WorkflowException", null);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoCreateNetworkInstance flow. prepareSuccessRollbackData() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void setExceptionFlag(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside setExceptionFlag() of DoCreateNetworkInstance");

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
                    "Bpmn error encountered in DoCreateNetworkInstance flow. setExceptionFlag(): " + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);
        }

    }

    public void processJavaException(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        try {
            logger.debug("Caught a Java Exception in " + prefix);
            logger.debug("Started processJavaException Method");
            logger.debug("Variables List: " + execution.getVariables());
            execution.setVariable("UnexpectedError", "Caught a Java Lang Exception - " + prefix); // Adding this line
                                                                                                  // temporarily until
                                                                                                  // this flows error
                                                                                                  // handling gets
                                                                                                  // updated
            exceptionUtil.buildWorkflowException(execution, 500, "Caught a Java Lang Exception");

        } catch (Exception e) {
            logger.debug("Caught Exception during processJavaException Method: " + e);
            execution.setVariable("UnexpectedError", "Exception in processJavaException method - " + prefix); // Adding
                                                                                                              // this
                                                                                                              // line
                                                                                                              // temporarily
                                                                                                              // until
                                                                                                              // this
                                                                                                              // flows
                                                                                                              // error
                                                                                                              // handling
                                                                                                              // gets
                                                                                                              // updated
            exceptionUtil.buildWorkflowException(execution, 500, "Exception in processJavaException method" + prefix);
        }
        logger.debug("Completed processJavaException Method in " + prefix);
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

    public Object getClassName() {
        return className;
    }

    public void setClassName(Object className) {
        this.className = className;
    }

    public static final class CallRESTQueryAAICloudRegion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().callRESTQueryAAICloudRegion(execution);
        }
    }

    public static final class PrepareSDNCRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().prepareSDNCRequest(execution);
        }
    }

    public static final class ValidateSDNCResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().validateSDNCResponse(execution);
        }
    }

    public static final class CallRESTQueryAAINetworkId implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkId(execution);
        }
    }

    public static final class PrepareSDNCRollbackRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().prepareSDNCRollbackRequest(execution);
        }
    }

    public static final class PrepareRpcSDNCRollbackRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().prepareRpcSDNCRollbackRequest(execution);
        }
    }

    public static final class PrepareRollbackData implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().prepareRollbackData(execution);
        }
    }

    public static final class PrepareRpcSDNCActivateRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().prepareRpcSDNCActivateRollback(execution);
        }
    }

    public static final class PostProcessResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().postProcessResponse(execution);
        }
    }

    public static final class SetExceptionFlag implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().setExceptionFlag(execution);
        }
    }

    public static final class ValidateCreateNetworkResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().validateCreateNetworkResponse(execution);
        }
    }

    public static final class CallRESTReQueryAAINetworkId implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().callRESTReQueryAAINetworkId(execution);
        }
    }

    public static final class CallRESTUpdateContrailAAINetwork implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().callRESTUpdateContrailAAINetwork(execution);
        }
    }

    public static final class ProcessJavaException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().processJavaException(execution);
        }
    }

    public static final class CallRESTQueryAAINetworkName implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkName(execution);
        }
    }

    public static final class CallRESTQueryAAINetworkVpnBinding implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkVpnBinding(execution);
        }
    }

    public static final class CallRESTQueryAAINetworkPolicy implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkPolicy(execution);
        }
    }

    public static final class PrepareCreateNetworkRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().prepareCreateNetworkRequest(execution);
        }
    }

    public static final class CallRESTQueryAAINetworkTableRef implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkTableRef(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareRpcSDNCActivateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().prepareRpcSDNCActivateRequest(execution);
        }
    }

    public static final class ValidateRpcSDNCActivateResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().validateRpcSDNCActivateResponse(execution);
        }
    }

    public static final class PrepareRpcSDNCRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().prepareRpcSDNCRequest(execution);
        }
    }

    public static final class GetServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstance().getServiceInstance(execution);
        }
    }
}
