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
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.L3Network;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aai.domain.yang.RouteTableReference;
import org.onap.aai.domain.yang.RouteTarget;
import org.onap.aai.domain.yang.Subnet;
import org.onap.aai.domain.yang.VpnBinding;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.so.bpmn.common.scripts.AaiUtil;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.NetworkUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.constants.Defaults;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Process steps for updating a network instance.
 *
 */
public class DoUpdateNetworkInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoUpdateNetworkInstance.class);

    private String prefix = "UPDNETI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);
    private NetworkUtils networkUtils = new NetworkUtils(this);
    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();

    /**
     * This method is executed during the preProcessRequest task of the <class>DoUpdateNetworkInstance.bpmn</class>
     * process.
     *
     * @param execution
     */
    public void InitializeProcessVariables(DelegateExecution execution) {
        /* Initialize all the process variables in this block */

        execution.setVariable(prefix + "messageId", "");
        execution.setVariable("BasicAuthHeaderValuePO", "");
        execution.setVariable("BasicAuthHeaderValueSDNC", "");
        execution.setVariable(prefix + "networkRequest", "");
        execution.setVariable(prefix + "networkInputs", "");
        execution.setVariable(prefix + "networkOutputs", "");
        execution.setVariable(prefix + "requestId", "");
        execution.setVariable(prefix + "source", "");
        execution.setVariable(prefix + "networkId", "");

        execution.setVariable(prefix + "isPONR", false); // Point-of-no-return, means, rollback is not needed

        // AAI query Cloud Region
        execution.setVariable(prefix + "queryCloudRegionRequest", "");
        execution.setVariable(prefix + "queryCloudRegionReturnCode", "");
        execution.setVariable(prefix + "queryCloudRegionResponse", "");
        execution.setVariable(prefix + "cloudRegionPo", "");
        execution.setVariable(prefix + "cloudRegionSdnc", "");
        execution.setVariable(prefix + "isCloudRegionGood", false);

        // AAI query Id
        execution.setVariable(prefix + "queryIdAAIRequest", "");
        execution.setVariable(prefix + "queryIdAAIResponse", "");
        execution.setVariable(prefix + "aaiIdReturnCode", "");

        // AAI query vpn binding
        execution.setVariable(prefix + "queryVpnBindingAAIRequest", "");
        execution.setVariable(prefix + "queryVpnBindingAAIResponse", "");
        execution.setVariable(prefix + "aaiQqueryVpnBindingReturnCode", "");
        execution.setVariable(prefix + "vpnBindings", null);
        execution.setVariable(prefix + "vpnCount", 0);
        execution.setVariable(prefix + "routeCollection", "");

        // AAI query network policy
        execution.setVariable(prefix + "queryNetworkPolicyAAIRequest", "");
        execution.setVariable(prefix + "queryNetworkPolicyAAIResponse", "");
        execution.setVariable(prefix + "aaiQqueryNetworkPolicyReturnCode", "");
        execution.setVariable(prefix + "networkPolicyUriList", null);
        execution.setVariable(prefix + "networkPolicyCount", 0);
        execution.setVariable(prefix + "networkCollection", "");

        // AAI query route table reference
        execution.setVariable(prefix + "queryNetworkTableRefAAIRequest", "");
        execution.setVariable(prefix + "queryNetworkTableRefAAIResponse", "");
        execution.setVariable(prefix + "aaiQqueryNetworkTableRefReturnCode", "");
        execution.setVariable(prefix + "networkTableRefUriList", null);
        execution.setVariable(prefix + "networkTableRefCount", 0);
        execution.setVariable(prefix + "tableRefCollection", "");

        // AAI requery Id
        execution.setVariable(prefix + "requeryIdAAIRequest", "");
        execution.setVariable(prefix + "requeryIdAAIResponse", "");
        execution.setVariable(prefix + "aaiRequeryIdReturnCode", "");

        // AAI update contrail
        execution.setVariable(prefix + "updateContrailAAIUrlRequest", "");
        execution.setVariable(prefix + "updateContrailAAIPayloadRequest", "");
        execution.setVariable(prefix + "updateContrailAAIResponse", "");
        execution.setVariable(prefix + "aaiUpdateContrailReturnCode", "");

        execution.setVariable(prefix + "updateNetworkRequest", "");
        execution.setVariable(prefix + "updateNetworkResponse", "");
        execution.setVariable(prefix + "rollbackNetworkRequest", "");
        execution.setVariable(prefix + "networkReturnCode", "");
        execution.setVariable(prefix + "isNetworkRollbackNeeded", false);

        execution.setVariable(prefix + "changeAssignSDNCRequest", "");
        execution.setVariable(prefix + "changeAssignSDNCResponse", "");
        execution.setVariable(prefix + "rollbackSDNCRequest", "");
        execution.setVariable(prefix + "sdncReturnCode", "");
        execution.setVariable(prefix + "isSdncRollbackNeeded", false);
        execution.setVariable(prefix + "sdncResponseSuccess", false);

        execution.setVariable(prefix + "isVnfBindingPresent", false);
        execution.setVariable(prefix + "Success", false);
        execution.setVariable(prefix + "serviceInstanceId", "");

        execution.setVariable(prefix + "isException", false);

    }

    /**
     * This method is executed during the preProcessRequest task of the <class>DoUpdateNetworkInstance.bpmn</class>
     * process.
     *
     * @param execution
     */
    @Override
    public void preProcessRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside preProcessRequest DoUpdateNetworkInstance Request ");

        try { // initialize flow variables
            InitializeProcessVariables(execution); // GET Incoming request & validate 3 kinds of format.
            execution.setVariable("action", "UPDATE");
            String networkRequest = Objects.toString(execution.getVariable("bpmnRequest"), null);
            if (networkRequest != null) {
                if (networkRequest.contains("requestDetails")) { // JSON format request is sent, create xml
                    try {
                        String prettyJson = JsonUtils.prettyJson(networkRequest);
                        logger.debug(" Incoming message formatted . . . : " + "\n" + prettyJson);
                        networkRequest = vidUtils.createXmlNetworkRequestInfra(execution, networkRequest);

                    } catch (Exception ex) {
                        String dataErrorMessage = " Invalid json format Request - " + ex.getMessage();
                        logger.debug(dataErrorMessage);
                        exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
                    }
                }
            } else {
                // vIPR format request is sent, create xml from individual variables
                networkRequest = vidUtils.createXmlNetworkRequestInstance(execution);
            }

            networkRequest = utils.formatXml(networkRequest);
            logger.debug(networkRequest);
            execution.setVariable(prefix + "networkRequest", networkRequest);
            logger.debug(" network-request - " + "\n" + networkRequest); // validate "disableRollback" (aka,
                                                                         // "suppressRollback")
            boolean rollbackEnabled = networkUtils.isRollbackEnabled(execution, networkRequest);
            execution.setVariable(prefix + "rollbackEnabled", rollbackEnabled);
            logger.debug(prefix + "rollbackEnabled - " + rollbackEnabled);

            String networkInputs = ((String) utils.getNodeXml(networkRequest, "network-inputs", false))
                    .replace("tag0:", "").replace(":tag0", "");
            execution.setVariable(prefix + "networkInputs", networkInputs);
            logger.debug(prefix + "networkInputs - " + "\n" + networkInputs); // prepare messageId
            String messageId = Objects.toString(execution.getVariable(prefix + "messageId"), null);
            if (messageId == null || "".equals(messageId)) {
                messageId = UUID.randomUUID().toString();
                logger.debug(" UPDNETI_messageId, random generated: " + messageId);
            } else {
                logger.debug(" UPDNETI_messageId, pre-assigned: " + messageId);
            }
            execution.setVariable(prefix + "messageId", messageId);

            String source = getNodeText(networkRequest, "source", null);
            execution.setVariable(prefix + "source", source);
            logger.debug(prefix + "source - " + source);

            String networkId = "";
            if (Boolean.TRUE.equals(utils.nodeExists(networkRequest, "network-id"))) {
                networkId = getNodeText(networkRequest, "network-id", null);
                if ("null".equals(networkId) || "".equals(networkId)) {
                    sendSyncError(execution); // missing value of networkId
                    String dataErrorMessage = "Variable 'network-id' value/element is missing.";
                    logger.debug(" Invalid Request - " + dataErrorMessage);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);

                }
            }

            String lcpCloudRegion = "";
            if (Boolean.TRUE.equals(utils.nodeExists(networkRequest, "aic-cloud-region"))) {
                lcpCloudRegion = getNodeText(networkRequest, "aic-cloud-region", null);
                if (("null".equals(lcpCloudRegion)) || ("".equals(lcpCloudRegion))) {
                    sendSyncError(execution);
                    String dataErrorMessage = "requestDetails has missing 'aic-cloud-region' value/element.";
                    logger.debug(" Invalid Request - " + dataErrorMessage);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
                }
            }

            String serviceInstanceId = "";
            if (Boolean.TRUE.equals(utils.nodeExists(networkRequest, "service-instance-id"))) {
                serviceInstanceId = getNodeText(networkRequest, "service-instance-id", null);
                if (("null".equals(serviceInstanceId)) || ("".equals(lcpCloudRegion))) {
                    sendSyncError(execution);
                    String dataErrorMessage = "Variable 'serviceInstanceId' value/element is missing.";
                    logger.debug(" Invalid Request - " + dataErrorMessage);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
                }
            }

            // PO Authorization Info / headers Authorization=
            String encodedString = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            execution.setVariable("BasicAuthHeaderValuePO", encodedString);
            execution.setVariable("BasicAuthHeaderValueSDNC", encodedString); // Set variables for Generic Get Sub Flow
                                                                              // use
            execution.setVariable(prefix + "serviceInstanceId", serviceInstanceId);
            logger.debug(prefix + "serviceInstanceId - " + serviceInstanceId);

            logger.debug(" Url for SDNC adapter: "
                    + UrnPropertiesReader.getVariable("mso.adapters.sdnc.endpoint", execution));

            String sdncVersion = Objects.toString(execution.getVariable("sdncVersion"), null);
            logger.debug("sdncVersion? : " + sdncVersion); // build "networkOutputs"
            networkId = getNodeText(networkRequest, "network-id", null);
            if ((networkId == null) || ("null".equals(networkId))) {
                networkId = "";
            }
            String networkName = getNodeText(networkRequest, "network-name", null);
            if ((networkName == null) || ("null".equals(networkName))) {
                networkName = "";
            }
            String networkOutputs = "<network-outputs>\n" + "\t                   <network-id>"
                    + MsoUtils.xmlEscape(networkId) + "</network-id>\n" + "\t                   <network-name>"
                    + MsoUtils.xmlEscape(networkName) + "</network-name>\n" + "\t                 </network-outputs>";
            execution.setVariable(prefix + "networkOutputs", networkOutputs);
            logger.debug(prefix + "networkOutputs - " + "\n" + networkOutputs);
            execution.setVariable(prefix + "networkId", networkId);
            execution.setVariable(prefix + "networkName", networkName);

        } catch (BpmnError e) {
            throw e;

        } catch (Exception ex) {
            sendSyncError(execution); // caught exception
            String exceptionMessage =
                    "Exception Encountered in DoUpdateNetworkInstance, PreProcessRequest() - " + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }
    }

    /**
     * Gets the service instance uri from aai
     *
     */
    public void getServiceInstance(DelegateExecution execution) {
        logger.trace("getServiceInstance ");
        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            AAIResourcesClient resourceClient = new AAIResourcesClient();
            AAIResourceUri uri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));

            if (!resourceClient.exists(uri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Service Instance not found in aai");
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

    public void callRESTQueryAAICloudRegion(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAICloudRegion of DoUpdateNetworkInstance ***** ");

        try {
            String networkInputs = Objects.toString(execution.getVariable(prefix + "networkInputs"), null);
            String cloudRegion = getNodeText(networkInputs, "aic-cloud-region", null); // Prepare AA&I url
            AaiUtil aaiUtil = new AaiUtil(this);

            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                    .cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion));
            String queryCloudRegionRequest = aaiUtil.createAaiUri(uri);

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
            // try error
            String exceptionMessage =
                    "Bpmn error encountered in DoUpdateNetworkInstance flow - callRESTQueryAAICloudRegion() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAINetworkId(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAINetworkId of DoUpdateNetworkInstance ***** ");

        try { // get variables
            String networkRequest = Objects.toString(execution.getVariable(prefix + "networkRequest"), null);
            String networkId = getNodeText(networkRequest, "network-id", null);
            execution.setVariable(prefix + "networkId", networkId);

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId))
                    .depth(Depth.ONE);
            AAIResultWrapper network = client.get(uri, NotFoundException.class);

            execution.setVariable(prefix + "aaiIdReturnCode", "200");

            execution.setVariable(prefix + "queryIdAAIResponse", network);

        } catch (NotFoundException e) {
            String dataErrorMessage = "Response Error from QueryAAINetworkId is 404 (Not Found).";
            logger.debug(" AAI Query Failed. " + dataErrorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoUpdateNetworkInstance flow. callRESTQueryAAINetworkId() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTReQueryAAINetworkId(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTReQueryAAINetworkId of DoUpdateNetworkInstance ***** ");

        try { // get variables
            String networkRequest = Objects.toString(execution.getVariable(prefix + "networkRequest"), null);
            String networkId = getNodeText(networkRequest, "network-id", null);

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId))
                    .depth(Depth.ONE);
            AAIResultWrapper network = client.get(uri, NotFoundException.class);

            execution.setVariable(prefix + "aaiRequeryIdReturnCode", "200");
            execution.setVariable(prefix + "requeryIdAAIResponse", network);

            L3Network net = network.asBean(L3Network.class).get();
            String netId = net.getNetworkId();
            String netName = net.getNetworkName();
            String networkOutputs = "<network-outputs>\n" + "                   <network-id>"
                    + MsoUtils.xmlEscape(netId) + "</network-id>\n" + "                   <network-name>"
                    + MsoUtils.xmlEscape(netName) + "</network-name>\n" + "                 </network-outputs>";
            execution.setVariable(prefix + "networkOutputs", networkOutputs);
            logger.debug(" networkOutputs - " + "\n" + networkOutputs);

        } catch (NotFoundException e) {
            String dataErrorMessage = "Response Error from ReQueryAAINetworkId is 404 (Not Found).";
            logger.debug(" AAI ReQuery Failed. - " + dataErrorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoUpdateNetworkInstance flow. callRESTReQueryAAINetworkId() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAINetworkVpnBinding(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAINetworkVpnBinding of DoUpdateNetworkInstance ***** ");

        try { // get variables
            AAIResultWrapper queryIdAAIResponse =
                    (AAIResultWrapper) execution.getVariable(prefix + "requeryIdAAIResponse");
            if (queryIdAAIResponse.getRelationships().isPresent()) {
                List<AAIResourceUri> uris =
                        queryIdAAIResponse.getRelationships().get().getRelatedUris(Types.VPN_BINDING);

                logger.debug(prefix + "vpnCount - " + uris.size());

                if (!uris.isEmpty()) {
                    String routeTargets = "";
                    for (AAIResourceUri u : uris) {

                        AAIResourcesClient client = new AAIResourcesClient();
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
                    logger.debug(" UPDNETI_routeCollection - " + "\n" + routeTargets);

                } else {
                    // reset return code to success
                    execution.setVariable(prefix + "aaiQqueryVpnBindingReturnCode", "200");
                    AaiUtil aaiUriUtil = new AaiUtil(this);
                    String schemaVersion = aaiUriUtil.getNamespace();
                    String aaiStubResponse =
                            "\t<rest:payload contentType=\"text/xml\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\">\n"
                                    + "\t\t\t\t\t\t\t<vpn-binding xmlns=\"" + schemaVersion + "\">\n"
                                    + "\t\t\t\t\t\t      <global-route-target/>\n" + "\t\t\t\t\t\t\t</vpn-binding>\n"
                                    + "\t\t\t\t\t\t</rest:payload>";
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
                    "Bpmn error encountered in DoUpdateNetworkInstance flow. callRESTQueryAAINetworkVpnBinding() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAINetworkPolicy(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAINetworkPolicy of DoUpdateNetworkInstance ***** ");

        try { // get variables
            AAIResultWrapper queryIdAAIResponse =
                    (AAIResultWrapper) execution.getVariable(prefix + "requeryIdAAIResponse");
            if (queryIdAAIResponse.getRelationships().isPresent()) {
                List<AAIResourceUri> uris =
                        queryIdAAIResponse.getRelationships().get().getRelatedUris(Types.NETWORK_POLICY);

                execution.setVariable(prefix + "networkPolicyCount", uris.size());
                logger.debug(prefix + "networkPolicyCount - " + uris.size());

                if (!uris.isEmpty()) {

                    String networkPolicies = ""; // AII loop call using list vpnBindings
                    for (AAIResourceUri u : uris) {

                        AAIResourcesClient client = new AAIResourcesClient();
                        NetworkPolicy p = client.get(u, NotFoundException.class).asBean(NetworkPolicy.class).get();

                        execution.setVariable(prefix + "aaiQqueryNetworkPolicyReturnCode", "200");

                        String networkPolicy = p.getNetworkPolicyFqdn();
                        networkPolicies += "<policyFqdns>" + networkPolicy + "</policyFqdns>" + "\n";

                    } // end loop

                    execution.setVariable(prefix + "networkCollection", networkPolicies);
                    logger.debug(" UPDNETI_networkCollection - " + "\n" + networkPolicies);

                } else {
                    // reset return code to success
                    execution.setVariable(prefix + "aaiQqueryNetworkPolicyReturnCode", "200");
                    AaiUtil aaiUriUtil = new AaiUtil(this);
                    String schemaVersion = aaiUriUtil.getNamespace();
                    String aaiStubResponse =
                            "\t<rest:payload contentType=\"text/xml\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\">\n"
                                    + "\t\t\t\t\t\t\t<network-policy xmlns=\"" + schemaVersion + "\">\n"
                                    + "\t\t\t\t\t\t\t  <network-policy-fqdn/>\n"
                                    + "                            </network-policy>\n" + "\t\t\t\t\t\t</rest:payload>";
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
                    "Bpmn error encountered in DoUpdateNetworkInstance flow. callRESTQueryAAINetworkPolicy() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTQueryAAINetworkTableRef(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.debug(" ***** Inside callRESTQueryAAINetworkTableRef of DoUpdateNetworkInstance ***** ");

        try {
            AAIResultWrapper queryIdAAIResponse =
                    (AAIResultWrapper) execution.getVariable(prefix + "requeryIdAAIResponse");
            if (queryIdAAIResponse.getRelationships().isPresent()) {
                List<AAIResourceUri> uris =
                        queryIdAAIResponse.getRelationships().get().getRelatedUris(Types.ROUTE_TABLE_REFERENCE);

                execution.setVariable(prefix + "networkTableRefCount", uris.size());
                logger.debug(prefix + "networkTableRefCount - " + uris.size());

                logger.debug(" UPDNETI_networkTableRefCount - " + uris.size());
                if (!uris.isEmpty()) {

                    execution.setVariable(prefix + "aaiQqueryNetworkTableRefReturnCode", "200"); // AII loop call using
                                                                                                 // list vpnBindings
                    String networkTableRefs = "";
                    for (AAIResourceUri u : uris) {

                        AAIResourcesClient client = new AAIResourcesClient();
                        RouteTableReference rt =
                                client.get(u, NotFoundException.class).asBean(RouteTableReference.class).get();

                        String networkTableRef = rt.getRouteTableReferenceFqdn();
                        networkTableRefs += "<routeTableFqdns>" + networkTableRef + "</routeTableFqdns>" + "\n";

                    } // end loop

                    execution.setVariable(prefix + "tableRefCollection", networkTableRefs);
                    logger.debug(" UPDNETI_tableRefCollection - " + "\n" + networkTableRefs);

                } else {
                    // reset return code to success
                    execution.setVariable(prefix + "aaiQqueryNetworkTableRefReturnCode", "200");
                    AaiUtil aaiUriUtil = new AaiUtil(this);
                    String schemaVersion = aaiUriUtil.getNamespace();
                    String aaiStubResponse =
                            "\t<rest:payload contentType=\"text/xml\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\">\n"
                                    + "\t\t\t\t\t\t\t<route-table-references xmlns=\"" + schemaVersion + "\">\n"
                                    + "\t\t\t\t\t\t\t  <route-table-reference-fqdn/>\n"
                                    + "                            </route-table-references>\n"
                                    + "\t\t\t\t\t\t</rest:payload>";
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
                    "Bpmn error encountered in DoUpdateNetworkInstance flow. callRESTQueryAAINetworkTableRef() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void callRESTUpdateContrailAAINetwork(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        logger.debug(" ***** Inside callRESTUpdateContrailAAINetwork of DoUpdateNetworkInstance ***** ");
        try { // get variables
            String networkRequest = Objects.toString(execution.getVariable(prefix + "networkRequest"), null);
            String networkId = getNodeText(networkRequest, "network-id", null);
            AAIResultWrapper requeryIdAAIResponse =
                    (AAIResultWrapper) execution.getVariable(prefix + "requeryIdAAIResponse");
            String updateNetworkResponse =
                    Objects.toString(execution.getVariable(prefix + "updateNetworkResponse"), null);
            L3Network oldL3Network = requeryIdAAIResponse.asBean(L3Network.class).get();
            L3Network l3Network = new L3Network();
            if (oldL3Network.getHeatStackId() == null
                    && Boolean.TRUE.equals(utils.nodeExists(updateNetworkResponse, "networkStackId"))) {
                l3Network.setHeatStackId(getNodeText(updateNetworkResponse, "networkStackId", null));
            }
            if (oldL3Network.getNeutronNetworkId() == null
                    && Boolean.TRUE.equals(utils.nodeExists(updateNetworkResponse, "neutronNetworkId"))) {
                l3Network.setNeutronNetworkId(getNodeText(updateNetworkResponse, "neutronNetworkId", null));
            }
            if (oldL3Network.getContrailNetworkFqdn() == null
                    && Boolean.TRUE.equals(utils.nodeExists(updateNetworkResponse, "networkFqdn"))) {
                l3Network.setContrailNetworkFqdn(getNodeText(updateNetworkResponse, "networkFqdn", null));
            }

            String status = getNodeText(updateNetworkResponse, "orchestration-status", null);
            if ("pending-create".equals(status) || "PendingCreate".equals(status)) {
                l3Network.setOrchestrationStatus("Created");
            } else {
                l3Network.setOrchestrationStatus("Active");
            }

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId));
            client.update(uri, l3Network);

            List<Subnet> subnets = oldL3Network.getSubnets().getSubnet();
            for (Subnet s : subnets) {
                String subnetOrchStatus = s.getOrchestrationStatus();
                String subnetId = s.getSubnetId();

                Subnet subnet = new Subnet();
                String neutronSubnetId = networkUtils.extractNeutSubId(updateNetworkResponse, subnetId);
                subnet.setNeutronSubnetId(neutronSubnetId);
                if ("pending-create".equals(subnetOrchStatus) || "PendingCreate".equals(subnetOrchStatus)) {
                    subnet.setOrchestrationStatus("Created");
                } else {
                    subnet.setOrchestrationStatus("Active");
                }

                AAIResourceUri subUri = AAIUriFactory
                        .createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId).subnet(subnetId));
                client.update(subUri, subnet);
            }

            execution.setVariable(prefix + "isPONR", true);

        } catch (BpmnError e) {
            throw e;
        } catch (NotFoundException e) {
            String dataErrorMessage = " Response Error from UpdateContrailAAINetwork is 404 (Not Found).";
            logger.debug(dataErrorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoUpdateNetworkInstance flow. callRESTUpdateContrailAAINetwork() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareUpdateNetworkRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareUpdateNetworkRequest of DoUpdateNetworkInstance ");

        try { // get variables
            String requestId = Objects.toString(execution.getVariable(prefix + "requestId"), null);
            String messageId = Objects.toString(execution.getVariable(prefix + "messageId"), null);
            String source = Objects.toString(execution.getVariable(prefix + "source"), null);
            String requestInput = Objects.toString(execution.getVariable(prefix + "networkRequest"), null);
            Object inventoryResponse = execution.getVariable(prefix + "requeryIdAAIResponse");
            L3Network queryIdResponse = inventoryResponse instanceof AAIResultWrapper
                    ? ((AAIResultWrapper) inventoryResponse).asBean(L3Network.class).orElseThrow()
                    : (L3Network) inventoryResponse;
            String cloudRegionId = Objects.toString(execution.getVariable(prefix + "cloudRegionPo"), null);
            String backoutOnFailure = Objects.toString(execution.getVariable(prefix + "rollbackEnabled"), null);
            String routeCollection = Objects.toString(execution.getVariable(prefix + "routeCollection"), null);
            String policyCollection = Objects.toString(execution.getVariable(prefix + "networkCollection"), null);
            String tableCollection = Objects.toString(execution.getVariable(prefix + "tableRefCollection"), null);
            String updateNetworkRequest = Objects.toString(networkUtils.UpdateNetworkRequestV2(execution, requestId,
                    messageId, requestInput, queryIdResponse, routeCollection, policyCollection, tableCollection,
                    cloudRegionId, backoutOnFailure, source), null);

            // Format Response
            String buildUpdateNetworkRequestAsString = utils.formatXml(updateNetworkRequest);
            buildUpdateNetworkRequestAsString =
                    buildUpdateNetworkRequestAsString.replace(":w1aac13n0", "").replace("w1aac13n0:", "");
            logger.debug(buildUpdateNetworkRequestAsString);

            execution.setVariable(prefix + "updateNetworkRequest", buildUpdateNetworkRequestAsString);
            logger.debug(" UPDNETI_updateNetworkRequest - " + "\n" + buildUpdateNetworkRequestAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoUpdateNetworkInstance flow. prepareUpdateNetworkRequest() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareSDNCRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareSDNCRequest of DoUpdateNetworkInstance ");

        try { // get variables
            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String updateNetworkInput = Objects.toString(execution.getVariable(prefix + "networkRequest"), null);
            String cloudRegionId = Objects.toString(execution.getVariable(prefix + "cloudRegionSdnc"), null);
            String networkId = "";
            if (Boolean.TRUE.equals(utils.nodeExists(updateNetworkInput, "network-id"))) {
                networkId = getNodeText(updateNetworkInput, "network-id", null);
            }
            if (networkId == null) {
                networkId = "";
            }

            String serviceInstanceId = getNodeText(updateNetworkInput, "service-instance-id", null);

            AAIResultWrapper wrapper = (AAIResultWrapper) execution.getVariable(prefix + "queryIdAAIResponse");
            L3Network queryAAIResponse = wrapper.asBean(L3Network.class).get(); // 1. prepare assign topology via SDNC
                                                                                // Adapter SUBFLOW call
            String sndcTopologyCreateRequest = sdncAdapterUtils.sdncTopologyRequestV2(execution, updateNetworkInput,
                    serviceInstanceId, sdncCallback, "changeassign", "NetworkActivateRequest", cloudRegionId, networkId,
                    queryAAIResponse, null);

            String sndcTopologyUpdateRequesAsString = utils.formatXml(sndcTopologyCreateRequest);
            logger.debug(sndcTopologyUpdateRequesAsString);
            execution.setVariable(prefix + "changeAssignSDNCRequest", sndcTopologyUpdateRequesAsString);
            logger.debug(" UPDNETI_changeAssignSDNCRequest - " + "\n" + sndcTopologyUpdateRequesAsString);

        } catch (Exception ex) {
            String exceptionMessage = " Bpmn error encountered in DoUpdateNetworkInstance flow. prepareSDNCRequest() - "
                    + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void validateSDNCResponse(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside validateSDNCResponse of DoUpdateNetworkInstance ");

        String response = Objects.toString(execution.getVariable(prefix + "changeAssignSDNCResponse"), null);
        WorkflowException workflowException = null;
        try {
            workflowException = (WorkflowException) execution.getVariable(prefix + "WorkflowException");
        } catch (Exception ex) {
            logger.debug(" Sdnc 'WorkflowException' object is empty or null. ");
        }

        Object indicator = execution.getVariable("SDNCA_SuccessIndicator");
        boolean successIndicator =
                indicator instanceof CharSequence ? !indicator.toString().isEmpty() : Boolean.TRUE.equals(indicator);

        new SDNCAdapterUtils().validateSDNCResponse(execution, response, workflowException, successIndicator); // reset
                                                                                                               // variable
        String changeAssignSDNCResponseDecodeXml =
                Objects.toString(execution.getVariable(prefix + "changeAssignSDNCResponse"), null);
        changeAssignSDNCResponseDecodeXml =
                changeAssignSDNCResponseDecodeXml.replace("<?xml version=\"1.0\" encoding=\"UTF-8\"?>", "");
        execution.setVariable(prefix + "changeAssignSDNCResponse", changeAssignSDNCResponseDecodeXml);

        if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) { // from sdnc util,
                                                                                          // prefix+"sdncResponseSuccess"
            execution.setVariable(prefix + "isSdncRollbackNeeded", true);
            logger.debug("Successfully Validated SDNC Response");

        } else {
            logger.debug("Did NOT Successfully Validated SDNC Response");
            throw new BpmnError("MSOWorkflowException");
        }

    }

    public void postProcessResponse(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside postProcessResponse of DoUpdateNetworkInstance ");

        try {
            logger.debug(" ***** Is Exception Encountered (isException)? : "
                    + execution.getVariable(prefix + "isException"));
            if (Boolean.FALSE.equals(execution.getVariable(prefix + "isException"))) { // set rollback data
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
                // going to the Main flow: a-la-carte or macro
                logger.debug(" ***** postProcessResponse(), BAD !!!");
                exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);
                throw new BpmnError("MSOWorkflowException");
            }

        } catch (BpmnError b) {
            logger.debug("Rethrowing MSOWorkflowException");
            throw b;

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoUpdateNetworkInstance flow. postProcessResponse() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareSDNCRollbackRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareSDNCRollbackRequest of DoUpdateNetworkInstance ");

        try { // for some reason the WorkflowException object is null after the sdnc rollback call task, need to save
              // WorkflowException.
            execution.setVariable(prefix + "WorkflowException", execution.getVariable("WorkflowException")); // get
                                                                                                             // variables
            String sdncCallback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            String updateNetworkInput = Objects.toString(execution.getVariable(prefix + "networkRequest"), null);
            String cloudRegionId = Objects.toString(execution.getVariable(prefix + "cloudRegionSdnc"), null);
            String changeAssignSDNCResponse =
                    Objects.toString(execution.getVariable(prefix + "changeAssignSDNCResponse"), null);
            String networkId = getNodeText(changeAssignSDNCResponse, "network-id", null);

            String serviceInstanceId = getNodeText(updateNetworkInput, "service-instance-id", null); // 2. prepare
                                                                                                     // rollback
                                                                                                     // topology via
                                                                                                     // SDNC Adapter
                                                                                                     // SUBFLOW call
            String sndcTopologyRollbackRequest =
                    sdncAdapterUtils.sdncTopologyRequestV2(execution, updateNetworkInput, serviceInstanceId,
                            sdncCallback, "rollback", "NetworkActivateRequest", cloudRegionId, networkId, null, null);
            String sndcTopologyRollbackRequestAsString = utils.formatXml(sndcTopologyRollbackRequest);
            execution.setVariable(prefix + "rollbackSDNCRequest", sndcTopologyRollbackRequestAsString);
            logger.debug(" Preparing request for SDNC Topology assign's rollback/compensation . . . - " + "\n"
                    + sndcTopologyRollbackRequestAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoUpdateNetworkInstance flow. prepareSDNCRollbackRequest() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareRollbackData(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareRollbackData() of DoUpdateNetworkInstance ");

        try {

            Map<String, String> rollbackData = readRollbackData(execution);
            execution.setVariable("rollbackData", rollbackData);
            logger.debug("** rollbackData : " + rollbackData);

            execution.setVariable("WorkflowException", execution.getVariable(prefix + "WorkflowException"));
            logger.debug("** WorkflowException : " + execution.getVariable("WorkflowException"));

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoUpdateNetworkInstance flow. prepareRollbackData() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    public void prepareSuccessRollbackData(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside prepareSuccessRollbackData() of DoUpdateNetworkInstance ");

        try {

            if ("1610".equals(Objects.toString(execution.getVariable("sdncVersion"), null))) {
                prepareSDNCRollbackRequest(execution);
            }

            Map<String, String> rollbackData = readRollbackData(execution);
            execution.setVariable("rollbackData", rollbackData);

            logger.debug("** 'rollbackData' for Full Rollback : " + rollbackData);
            execution.setVariable("WorkflowException", null);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DoUpdateNetworkInstance flow. prepareSuccessRollbackData() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);

        }

    }

    private Map<String, String> readRollbackData(DelegateExecution execution) {
        Map<String, String> rollbackData = new HashMap<>();
        for (String request : List.of("rollbackSDNCRequest", "rollbackNetworkRequest")) {
            String value = Objects.toString(execution.getVariable(prefix + request), null);
            if (value != null && !value.isEmpty()) {
                rollbackData.put(request, value);
            }
        }
        return rollbackData;
    }

    public void setExceptionFlag(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);

        logger.trace("Inside setExceptionFlag() of DoUpdateNetworkInstance ");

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
                    "Bpmn error encountered in DoUpdateNetworkInstance flow. setExceptionFlag(): " + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildWorkflowException(execution, 7000, exceptionMessage);
        }

    }

    public void processJavaException(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        try {
            logger.debug("Caught a Java Exception");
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
            execution.setVariable("UnexpectedError", "Exception in processJavaException method"); // Adding this line
                                                                                                  // temporarily until
                                                                                                  // this flows error
                                                                                                  // handling gets
                                                                                                  // updated
            exceptionUtil.buildWorkflowException(execution, 500, "Exception in processJavaException method");
        }
        logger.debug("Completed processJavaException Method");
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String value) {
        prefix = value;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil value) {
        exceptionUtil = value;
    }

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils value) {
        jsonUtil = value;
    }

    public VidUtils getVidUtils() {
        return vidUtils;
    }

    public void setVidUtils(VidUtils value) {
        vidUtils = value;
    }

    public NetworkUtils getNetworkUtils() {
        return networkUtils;
    }

    public void setNetworkUtils(NetworkUtils value) {
        networkUtils = value;
    }

    public SDNCAdapterUtils getSdncAdapterUtils() {
        return sdncAdapterUtils;
    }

    public void setSdncAdapterUtils(SDNCAdapterUtils value) {
        sdncAdapterUtils = value;
    }

    public static final class PrepareSDNCRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().prepareSDNCRequest(execution);
        }
    }

    public static final class ValidateSDNCResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().validateSDNCResponse(execution);
        }
    }

    public static final class PostProcessResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().postProcessResponse(execution);
        }
    }

    public static final class PrepareSDNCRollbackRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().prepareSDNCRollbackRequest(execution);
        }
    }

    public static final class PrepareRollbackData implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().prepareRollbackData(execution);
        }
    }

    public static final class SetExceptionFlag implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().setExceptionFlag(execution);
        }
    }

    public static final class CallRESTReQueryAAINetworkId implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().callRESTReQueryAAINetworkId(execution);
        }
    }

    public static final class CallRESTUpdateContrailAAINetwork implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().callRESTUpdateContrailAAINetwork(execution);
        }
    }

    public static final class ProcessJavaException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().processJavaException(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().preProcessRequest(execution);
        }
    }

    public static final class CallRESTQueryAAICloudRegion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().callRESTQueryAAICloudRegion(execution);
        }
    }

    public static final class CallRESTQueryAAINetworkId implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().callRESTQueryAAINetworkId(execution);
        }
    }

    public static final class PrepareUpdateNetworkRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().prepareUpdateNetworkRequest(execution);
        }
    }

    public static final class CallRESTQueryAAINetworkTableRef implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().callRESTQueryAAINetworkTableRef(execution);
        }
    }

    public static final class CallRESTQueryAAINetworkVpnBinding implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().callRESTQueryAAINetworkVpnBinding(execution);
        }
    }

    public static final class CallRESTQueryAAINetworkPolicy implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().callRESTQueryAAINetworkPolicy(execution);
        }
    }

    public static final class GetServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoUpdateNetworkInstance().getServiceInstance(execution);
        }
    }
}
