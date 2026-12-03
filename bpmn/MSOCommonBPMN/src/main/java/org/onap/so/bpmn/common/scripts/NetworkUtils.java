/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.bpmn.common.scripts;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.HostRoute;
import org.onap.aai.domain.yang.L3Network;
import org.onap.aai.domain.yang.SegmentationAssignment;
import org.onap.aai.domain.yang.Subnet;
import org.onap.aai.domain.yang.Subnets;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * Builds network adapter payloads and translates network inventory fields.
 */
public class NetworkUtils {

    public MsoUtils utils = new MsoUtils();

    public NetworkUtils() {
        this(null);
    }

    /** Retains the constructor used by existing workflow processors. */
    public NetworkUtils(AbstractServiceTaskProcessor taskProcessor) {}

    /**
     * This method returns the string for Network request V2 for Contrail 3.x will populate cloud-region data in same
     * cloudSiteId filed Network adapter will handle it properly
     *
     * @param requestId either "request-id" or "mso-request-id"
     * @param requestInput the request in the process
     * @param queryIdResponse the response of REST AAI query by Id
     * @param routeCollection the collection
     * @param policyFqdns the policy
     * @param tableCollection the collection
     * @param cloudRegionId the cloud-region-region
     * @return String request
     */
    public Object CreateNetworkRequestV2(Object execution, Object requestId, Object messageId, Object requestInput,
            L3Network queryIdResponse, Object routeCollection, Object policyFqdns, Object tableCollection,
            Object cloudRegionId, Object backoutOnFailure, Object source) {
        String createNetworkRequest = null;
        if (requestInput != null && queryIdResponse != null) {
            String serviceInstanceId = "";
            String sharedValue = "";
            String externalValue = "";

            if ("VID".equals(source)) {
                sharedValue = Boolean.toString(Boolean.TRUE.equals(queryIdResponse.isIsSharedNetwork()));
                externalValue = Boolean.toString(Boolean.TRUE.equals(queryIdResponse.isIsExternalNetwork()));
                serviceInstanceId = (String) utils.getNodeText(requestInput, "service-instance-id");

            } else { // source = "PORTAL"
                sharedValue = (String) getParameterValue(requestInput, "shared");
                externalValue = (String) getParameterValue(requestInput, "external");
                serviceInstanceId = (String) utils.getNodeText(requestInput, "service-instance-id") != null
                        ? (String) utils.getNodeText(requestInput, "service-instance-id")
                        : "";
            }

            String networkParams = "";
            if (Boolean.TRUE.equals(utils.nodeExists(requestInput, "network-params"))) {
                String netParams = ((String) utils.getNodeXml(requestInput, "network-params", false))
                        .replace("tag0:", "").replace(":tag0", "");
                networkParams = (String) buildParams(netParams);
            }

            String failIfExists = "false";
            // requestInput
            String cloudRegion = Objects.toString(cloudRegionId, null);
            String tenantId = (String) utils.getNodeText(requestInput, "tenant-id");

            String networkType = "";
            String modelCustomizationUuid = "";
            if (Boolean.TRUE.equals(utils.nodeExists(requestInput, "networkModelInfo"))) {
                String networkModelInfo = ((String) utils.getNodeXml(requestInput, "networkModelInfo", false))
                        .replace("tag0:", "").replace(":tag0", "");
                networkType = (String) utils.getNodeText(networkModelInfo, "modelName");
                modelCustomizationUuid = (String) utils.getNodeText(networkModelInfo, "modelCustomizationUuid");
            } else {
                networkType = queryIdResponse.getNetworkType();
                modelCustomizationUuid = (String) utils.getNodeText(requestInput, "modelCustomizationId");
            }

            // queryIdResponse
            String networkName = queryIdResponse.getNetworkName();
            String networkId = queryIdResponse.getNetworkId();
            String networkTechnology = queryIdResponse.getNetworkTechnology();

            // contrailNetwork - networkTechnology = "Contrail" vs. "AIC_SR_IOV")
            String contrailNetwork = "";
            if (networkTechnology.contains("Contrail") || networkTechnology.contains("contrail")
                    || networkTechnology.contains("CONTRAIL")) {
                contrailNetwork = ("<contrailNetwork>\n" + "\t\t\t\t\t                       <shared>%s</shared>\n"
                        + "\t\t\t\t\t                       <external>%s</external>\n"
                        + "\t\t\t\t\t                       %s\n" + "\t\t\t\t\t                       %s\n"
                        + "\t\t\t\t\t                       %s\n"
                        + "\t\t\t\t                         </contrailNetwork>").formatted(
                                MsoUtils.xmlEscape(sharedValue), MsoUtils.xmlEscape(externalValue), routeCollection,
                                policyFqdns, tableCollection);
                networkTechnology = "CONTRAIL"; // replace
            }

            // rebuild subnets
            String subnets = "";
            if (queryIdResponse.getSubnets() != null) {
                subnets = (String) buildSubnets(queryIdResponse);
            }

            String physicalNetworkName = "";
            physicalNetworkName = queryIdResponse.getPhysicalNetworkName();

            String vlansCollection = buildVlans(queryIdResponse);

            String notificationUrl = ""; // TODO - is this coming from URN? What variable/value to use?
            // String notificationUrl = execution.getVariable("URN_?????") //TODO - is this coming from URN? What
            // variable/value to use?

            createNetworkRequest = ("\n" + "\t\t\t\t\t\t\t\t<createNetworkRequest>\n"
                    + "\t\t\t\t\t\t\t\t\t<cloudSiteId>%s</cloudSiteId>\n"
                    + "\t\t\t\t\t\t\t\t\t<tenantId>%s</tenantId>\n" + "\t\t\t\t\t\t\t\t\t<networkId>%s</networkId>\n"
                    + "\t\t\t\t\t\t\t\t\t<networkName>%s</networkName>\n"
                    + "\t\t\t\t\t\t\t\t\t<networkType>%s</networkType>\n"
                    + "\t\t\t\t\t\t\t\t\t<modelCustomizationUuid>%s</modelCustomizationUuid>\n"
                    + "\t\t\t\t\t\t\t\t\t<networkTechnology>%s</networkTechnology>\n"
                    + "\t\t\t\t\t\t\t\t\t<providerVlanNetwork>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<physicalNetworkName>%s</physicalNetworkName >\n"
                    + "\t\t\t\t\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t\t\t\t</providerVlanNetwork>\n"
                    + "                                    %s\n" + "\t\t\t\t\t\t\t\t\t%s\n"
                    + "\t\t\t\t\t\t\t\t\t<skipAAI>true</skipAAI>\n" + "\t\t\t\t\t\t\t\t\t<backout>%s</backout>\n"
                    + "\t\t\t\t\t\t\t\t\t<failIfExists>%s</failIfExists>\n" + "\t\t\t\t\t\t\t\t\t%s\n"
                    + "\t\t\t\t\t\t\t\t\t<msoRequest>\n" + "\t\t\t\t\t\t\t\t\t\t<requestId>%s</requestId>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<serviceInstanceId>%s</serviceInstanceId>\n"
                    + "\t\t\t      \t\t\t\t\t</msoRequest>\n" + "\t\t\t\t\t\t\t\t\t<messageId>%s</messageId>\n"
                    + "\t\t\t\t\t\t\t\t\t<notificationUrl>%s</notificationUrl>\n"
                    + "\t\t\t\t\t\t\t\t</createNetworkRequest>\n" + "\t\t\t\t\t\t\t\t")
                            .formatted(MsoUtils.xmlEscape(cloudRegion), MsoUtils.xmlEscape(tenantId),
                                    MsoUtils.xmlEscape(networkId), MsoUtils.xmlEscape(networkName),
                                    MsoUtils.xmlEscape(networkType), MsoUtils.xmlEscape(modelCustomizationUuid),
                                    MsoUtils.xmlEscape(networkTechnology), MsoUtils.xmlEscape(physicalNetworkName),
                                    vlansCollection, contrailNetwork, subnets, MsoUtils.xmlEscape(backoutOnFailure),
                                    MsoUtils.xmlEscape(failIfExists), networkParams, MsoUtils.xmlEscape(requestId),
                                    MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(messageId),
                                    MsoUtils.xmlEscape(notificationUrl))
                            .trim();
        }
        return createNetworkRequest;

    }

    /**
     * This method returns the string for Network request V2 for Contrail 3.x will populate cloud-region data in same
     * cloudSiteId filed Network adapter will handle it properly
     *
     * @param requestId either "request-id" or "mso-request-id"
     * @param requestInput the request in the process
     * @param queryIdResponse the response of REST AAI query by Id
     * @param routeCollection the collection
     * @param policyFqdns the policy
     * @param cloudRegionId the cloud-region-region
     * @return String request
     */
    public Object UpdateNetworkRequestV2(Object execution, Object requestId, Object messageId, Object requestInput,
            L3Network queryIdResponse, Object routeCollection, Object policyFqdns, Object tableCollection,
            Object cloudRegionId, Object backoutOnFailure, Object source) {
        String updateNetworkRequest = null;
        if (requestInput != null && queryIdResponse != null) {
            String serviceInstanceId = "";
            String sharedValue = "";
            String externalValue = "";

            if ("VID".equals(source)) {
                sharedValue = Boolean.toString(Boolean.TRUE.equals(queryIdResponse.isIsSharedNetwork()));
                externalValue = Boolean.toString(Boolean.TRUE.equals(queryIdResponse.isIsExternalNetwork()));
                serviceInstanceId = (String) utils.getNodeText(requestInput, "service-instance-id");

            } else { // source = "PORTAL"
                sharedValue = (String) getParameterValue(requestInput, "shared");
                externalValue = (String) getParameterValue(requestInput, "external");
                serviceInstanceId = (String) utils.getNodeText(requestInput, "service-instance-id") != null
                        ? (String) utils.getNodeText(requestInput, "service-instance-id")
                        : "";
            }

            String failIfExists = "false";
            // requestInput
            String cloudRegion = Objects.toString(cloudRegionId, null);
            String tenantId = (String) utils.getNodeText(requestInput, "tenant-id");

            // queryIdResponse
            String networkName = queryIdResponse.getNetworkName();
            String networkId = queryIdResponse.getNetworkId();

            String networkType = "";
            String modelCustomizationUuid = "";
            if (Boolean.TRUE.equals(utils.nodeExists(requestInput, "networkModelInfo"))) {
                String networkModelInfo = ((String) utils.getNodeXml(requestInput, "networkModelInfo", false))
                        .replace("tag0:", "").replace(":tag0", "");
                networkType = (String) utils.getNodeText(networkModelInfo, "modelName");
                modelCustomizationUuid = (String) utils.getNodeText(networkModelInfo, "modelCustomizationUuid");
            } else {
                networkType = queryIdResponse.getNetworkType();
                modelCustomizationUuid = (String) utils.getNodeText(requestInput, "modelCustomizationId");
            }

            // rebuild subnets
            String subnets = "";
            if (queryIdResponse.getSubnets() != null) {
                subnets = (String) buildSubnets(queryIdResponse);
            }

            String networkParams = "";
            if (Boolean.TRUE.equals(utils.nodeExists(requestInput, "network-params"))) {
                String netParams = ((String) utils.getNodeXml(requestInput, "network-params", false))
                        .replace("tag0:", "").replace(":tag0", "");
                networkParams = (String) buildParams(netParams);
            }

            String networkStackId = queryIdResponse.getHeatStackId();
            if (networkStackId == null || networkStackId.isEmpty() || "null".equals(networkStackId)) {
                networkStackId = "force_update";
            }

            String physicalNetworkName = queryIdResponse.getPhysicalNetworkName();
            String vlansCollection = buildVlans(queryIdResponse);

            updateNetworkRequest = ("<updateNetworkRequest>\n" + "\t\t\t\t\t\t\t\t<cloudSiteId>%s</cloudSiteId>\n"
                    + "\t\t\t\t\t\t\t\t<tenantId>%s</tenantId>\n" + "\t\t\t\t\t\t\t\t<networkId>%s</networkId>\n"
                    + "\t\t\t\t\t\t        <networkStackId>%s</networkStackId>\n"
                    + "\t\t\t\t\t\t\t\t<networkName>%s</networkName>\n"
                    + "\t\t\t\t\t\t\t\t<networkType>%s</networkType>\n"
                    + "\t\t\t\t\t\t\t\t<modelCustomizationUuid>%s</modelCustomizationUuid>\n"
                    + "\t\t\t\t\t\t\t\t<networkTypeVersion/>\n"
                    + "\t\t\t\t\t\t\t\t<networkTechnology>CONTRAIL</networkTechnology>\n"
                    + "\t\t\t\t\t\t\t\t<providerVlanNetwork>\n"
                    + "\t\t\t\t\t\t\t\t\t<physicalNetworkName>%s</physicalNetworkName>\n" + "\t\t\t\t\t\t\t\t\t%s\n"
                    + "\t\t\t\t\t\t\t\t</providerVlanNetwork>\n" + "\t\t\t\t\t\t\t\t<contrailNetwork>\n"
                    + "\t\t\t\t\t\t\t\t\t<shared>%s</shared>\n" + "\t\t\t\t\t\t\t\t\t<external>%s</external>\n"
                    + "\t\t\t\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t\t\t\t%s\n"
                    + "\t\t\t\t\t\t\t\t</contrailNetwork>\n" + "\t\t\t\t\t\t\t\t%s\n"
                    + "\t\t\t\t\t\t\t\t<skipAAI>true</skipAAI>\n" + "\t\t\t\t\t\t\t\t<backout>%s</backout>\n"
                    + "\t\t\t\t\t\t\t\t<failIfExists>%s</failIfExists>\n" + "\t\t\t\t\t\t\t\t\t%s\n" + "\n"
                    + "\t\t\t\t\t\t\t\t<msoRequest>\n" + "\t\t\t\t\t\t\t\t  <requestId>%s</requestId>\n"
                    + "\t\t\t\t\t\t\t\t  <serviceInstanceId>%s</serviceInstanceId>\n"
                    + "\t\t\t\t\t\t\t\t</msoRequest>\n" + "\t\t\t\t\t\t \t\t<messageId>%s</messageId>\n"
                    + "\t\t\t\t\t\t \t\t<notificationUrl></notificationUrl>\n"
                    + " \t\t\t\t\t\t\t</updateNetworkRequest>")
                            .formatted(MsoUtils.xmlEscape(cloudRegion), MsoUtils.xmlEscape(tenantId),
                                    MsoUtils.xmlEscape(networkId), MsoUtils.xmlEscape(networkStackId),
                                    MsoUtils.xmlEscape(networkName), MsoUtils.xmlEscape(networkType),
                                    MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(physicalNetworkName),
                                    vlansCollection, MsoUtils.xmlEscape(sharedValue), MsoUtils.xmlEscape(externalValue),
                                    routeCollection, policyFqdns, tableCollection, subnets,
                                    MsoUtils.xmlEscape(backoutOnFailure), MsoUtils.xmlEscape(failIfExists),
                                    networkParams, MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(serviceInstanceId),
                                    MsoUtils.xmlEscape(messageId))
                            .trim();

        }
        return updateNetworkRequest;

    }

    /**
     * This method returns the value for the name paramName. Ex: <network-params> <param name="shared">1</param>
     * <param name="external">0</external> </network-params>
     *
     * @param xmlInput the XML document
     * @param paramName the param name (ex: "shared")
     * @return a param value for "shared" (ex: "1")
     */
    public Object getParameterValue(Object xmlInput, Object paramName) {
        if (xmlInput == null) {
            return "";
        }
        NodeList parameters = parseXml(xmlInput).getElementsByTagNameNS("*", "*");
        for (int i = 0; i < parameters.getLength(); i++) {
            Element element = (Element) parameters.item(i);
            if (element.getAttribute("name").equals(paramName)) {
                return elementText(element);
            }
        }
        return "";
    }

    /**
     * Builds adapter parameters in input order. Repeated names use the first value.
     */
    public Object buildParams(Object networkParams) {
        NodeList parameters = parseXml(networkParams).getElementsByTagNameNS("*", "*");
        Map<String, String> values = new LinkedHashMap<>();
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < parameters.getLength(); i++) {
            Element element = (Element) parameters.item(i);
            // The previous parameter builder returned an empty fragment for mixed content.
            if (hasMixedContent(element)) {
                return "";
            }
            String name = element.getAttribute("name");
            if (!name.isEmpty()) {
                String first = values.computeIfAbsent(name, key -> elementText(element));
                output.append("<").append(name).append(">").append(MsoUtils.xmlEscape(first)).append("</").append(name)
                        .append(">");
            }
        }
        return output.length() == 0 ? "" : "<networkParams>" + output + "</networkParams>";
    }

    @Deprecated
    public Object buildNetworkElements(Object l3Network, Object createNetworkContrailResponse, Object networkList) {
        if (l3Network == null) {
            return "";
        }
        Document network = parseXml(l3Network);
        StringBuilder elements = new StringBuilder();
        for (Object field : elementsOf(networkList)) {
            String name = String.valueOf(field);
            Node element = network.getElementsByTagNameNS("*", name).item(0);
            String value = element == null ? fallbackNetworkIdentifier(createNetworkContrailResponse, name)
                    : elementText(element);
            if ("orchestration-status".equals(name)) {
                value = "pending-create".equals(value) || "PendingCreate".equals(value) ? "Created" : "Active";
            }
            if (value != null) {
                elements.append("<").append(name).append(">").append(value).append("</").append(name).append(">");
            }
        }
        return elements.toString();
    }

    private String fallbackNetworkIdentifier(Object adapterResponse, String name) {
        String adapterName;
        switch (name) {
            case "heat-stack-id":
                adapterName = "networkStackId";
                break;
            case "neutron-network-id":
                adapterName = "neutronNetworkId";
                break;
            case "contrail-network-fqdn":
                adapterName = "networkFqdn";
                break;
            default:
                return null;
        }
        String value = adapterResponse == null ? null : (String) utils.getNodeText(adapterResponse, adapterName);
        return value == null || value.isEmpty() ? null : value;
    }

    private static Iterable<?> elementsOf(Object elements) {
        if (elements instanceof Iterable<?>) {
            return (Iterable<?>) elements;
        }
        if (elements instanceof Object[]) {
            return Arrays.asList((Object[]) elements);
        }
        if (elements == null) {
            return Collections.emptyList();
        }
        return Collections.singletonList(elements);
    }

    private static boolean hasMixedContent(Element element) {
        boolean hasChildElement = false;
        boolean hasText = false;
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            hasChildElement |= child.getNodeType() == Node.ELEMENT_NODE;
            hasText |= child.getNodeType() == Node.TEXT_NODE && !child.getNodeValue().trim().isEmpty();
        }
        return hasChildElement && hasText;
    }

    private static String elementText(Node node) {
        StringBuilder text = new StringBuilder();
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                text.append(elementText(child));
            } else if (child.getNodeType() == Node.TEXT_NODE || child.getNodeType() == Node.CDATA_SECTION_NODE) {
                String value = child.getNodeValue();
                if (!value.trim().isEmpty()) {
                    text.append(value);
                }
            }
        }
        return text.toString();
    }

    private static Document parseXml(Object input) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setCoalescing(true);
            factory.setIgnoringComments(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(Objects.toString(input, null))));
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new IllegalArgumentException("Invalid network XML", e);
        }
    }

    public Object buildSubnets(L3Network network) {
        String rebuildingSubnets = "";
        Subnets subnets = network.getSubnets();
        try {
            for (Subnet s : subnets.getSubnet()) {
                String orchestrationStatus = s.getOrchestrationStatus();
                if ("pending-delete".equals(orchestrationStatus) || "PendingDelete".equals(orchestrationStatus)) {
                    // Pending deletion subnets are excluded from the adapter request.
                } else {
                    List<String> subnetList = List.of("dhcp-start", "dhcp-end", "network-start-address", "cidr-mask",
                            "dhcp-enabled", "gateway-address", "ip-version", "subnet-id", "subnet-name",
                            "ip-assignment-direction", "host-routes");
                    rebuildingSubnets += buildSubNetworkElements(s, subnetList, "subnets");
                }
            }
        } catch (Exception ex) {
            // Preserve any subnet fragments assembled before missing inventory data.
        }
        return rebuildingSubnets;
    }

    // build subnet sub-network single elements
    public Object buildSubNetworkElements(Subnet subnet, Object elementList, Object parentName) {

        String value = "";
        String xmlBuild = "";
        if (!"".equals(parentName)) {
            xmlBuild += "<" + parentName + ">";
        }
        if (subnet != null) {
            String networkStartAddress = "";
            for (Object field : elementsOf(elementList)) {
                String element = String.valueOf(field);
                if ("dhcp-start".equals(element)) {
                    value = subnet.getDhcpStart();
                    xmlBuild += "<allocationPools>";
                    if (value == null) {
                        xmlBuild += "<start>" + "" + "</start>";
                    } else {
                        xmlBuild += "<start>" + value + "</start>";
                    }
                }
                if ("dhcp-end".equals(element)) {
                    value = subnet.getDhcpEnd();
                    if (value == null) {
                        xmlBuild += "<end>" + "" + "</end>";
                    } else {
                        xmlBuild += "<end>" + value + "</end>";
                    }
                    xmlBuild += "</allocationPools>";
                }
                if ("network-start-address".equals(element) || "cidr-mask".equals(element)) {
                    if ("network-start-address".equals(element)) {
                        networkStartAddress = subnet.getNetworkStartAddress();
                    }
                    if ("cidr-mask".equals(element)) {
                        xmlBuild += "<cidr>" + networkStartAddress + "/" + subnet.getCidrMask() + "</cidr>";
                    }
                }
                if ("dhcp-enabled".equals(element)) {
                    xmlBuild += "<enableDHCP>" + subnet.isDhcpEnabled() + "</enableDHCP>";
                }
                if ("gateway-address".equals(element)) {
                    xmlBuild += "<gatewayIp>" + subnet.getGatewayAddress() + "</gatewayIp>";
                }
                if ("ip-version".equals(element)) {
                    String ipVersion = getIpvVersion(subnet.getIpVersion());
                    xmlBuild += "<ipVersion>" + ipVersion + "</ipVersion>";
                }
                if ("subnet-id".equals(element)) {
                    xmlBuild += "<subnetId>" + subnet.getSubnetId() + "</subnetId>";
                }
                if (("subnet-name".equals(element)) && (subnet.getSubnetName() != null)) {
                    xmlBuild += "<subnetName>" + subnet.getSubnetName() + "</subnetName>";
                }
                if (("ip-assignment-direction".equals(element)) && (subnet.getIpAssignmentDirection() != null)) {
                    xmlBuild += "<addrFromStart>" + subnet.getIpAssignmentDirection() + "</addrFromStart>";
                }
                if ("host-routes".equals(element)) {
                    String routes = "";
                    if (subnet.getHostRoutes() != null) {
                        routes = (String) buildHostRoutes(subnet);
                    }
                    xmlBuild += routes;
                }

            }
        }
        if (!"".equals(parentName)) {
            xmlBuild += "</" + parentName + ">";
        }
        return xmlBuild;
    }

    // rebuild host-routes
    public Object buildHostRoutes(Subnet subnet) {
        String buildHostRoutes = "";
        List<HostRoute> routes = subnet.getHostRoutes().getHostRoute();
        if (!routes.isEmpty()) {
            for (HostRoute route : routes) {
                buildHostRoutes += "<hostRoutes>";
                buildHostRoutes += "<prefix>" + route.getRoutePrefix() + "</prefix>";
                buildHostRoutes += "<nextHop>" + route.getNextHop() + "</nextHop>";
                buildHostRoutes += "</hostRoutes>";
            }
        }

        return buildHostRoutes;
    }

    private String buildVlans(L3Network queryIdResponse) { // get seg ids in put in vlan tags
        String vlans = "<vlans>";
        if (queryIdResponse.getSegmentationAssignments() != null) {
            List<SegmentationAssignment> segmentations =
                    queryIdResponse.getSegmentationAssignments().getSegmentationAssignment();
            if (!segmentations.isEmpty()) {
                for (SegmentationAssignment seg : segmentations) {
                    String vlan = seg.getSegmentationId() + ",";
                    vlans += vlan;
                }
            }
        }

        if (vlans.endsWith(",")) {
            vlans = vlans.substring(0, vlans.length() - 1);
        }

        vlans += "</vlans>";

        return vlans;
    }

    // TODO: This method still needs to be tested before using.
    /**
     *
     * This method is similar to the gennetwork:ContrailNetworUpdateCompletedObject BPEL method. It extracts all of the
     * required subnet information for each subnet listed with an orch status equal to the one provided and puts the
     * corresponding infomation with the appropriate node for updating aai. The method sets the orch status for each
     * subnet to active
     *
     * @param subnetsXml the entire subnets xml
     * @param requestInput the request in the process
     * @param queryIdResponse the response of REST AAI query by Id
     * @param queryVpnBindingResponse the response of REST AAI query by vpn binding
     * @param routeCollection the collection of vpnBinding"s "global-route-target'
     * @return String request
     */
    public String networkUpdateSubnetInfo(String subnetsXml, String networkResponseXml) {

        String subnets = "";
        StringBuilder sb = new StringBuilder();
        Document xml = parseXml(subnetsXml);
        NodeList nodeList = xml.getElementsByTagNameNS("*", "subnet");
        for (int x = 0; x < nodeList.getLength(); x++) {
            Node node = nodeList.item(x);
            String subnet = "";
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element eElement = (Element) node;
                String subnetOrchStatus =
                        eElement.getElementsByTagNameNS("*", "orchestration-status").item(0).getTextContent();
                if (subnetOrchStatus.equals("pending-create")) {

                    String subnetId = eElement.getElementsByTagNameNS("*", "subnet-id").item(0).getTextContent();
                    String netAddress =
                            eElement.getElementsByTagNameNS("*", "network-start-address").item(0).getTextContent();
                    String mask = eElement.getElementsByTagNameNS("*", "cidr-mask").item(0).getTextContent();
                    String dhcpEnabledSubnet =
                            eElement.getElementsByTagNameNS("*", "dhcp-enabled").item(0).getTextContent();
                    String gatewayAddress =
                            eElement.getElementsByTagNameNS("*", "gateway-address").item(0).getTextContent();
                    String ipVersion = eElement.getElementsByTagNameNS("*", "ip-version").item(0).getTextContent();
                    String relationshipList =
                            eElement.getElementsByTagNameNS("*", "relationship-list").item(0).getTextContent(); // TODO:
                                                                                                                // test
                                                                                                                // this
                    String neutronSubnetId = extractNeutSubId(networkResponseXml, subnetId);
                    subnet = ("<subnet>\n" + "\t\t\t\t\t<subnetId>%s</subnetId>\n"
                            + "\t\t\t\t\t<neutron-subnet-id>%s</neutron-subnet-id>\n"
                            + "\t\t\t\t\t<gateway-address>%s</gateway-address>\n"
                            + "\t\t\t\t\t<network-start-address>%s</network-start-address>\n"
                            + "\t\t\t\t\t<cidr-mask>%s</cidr-mask>\n" + "\t\t\t\t\t<ip-Version>%s</ip-Version>\n"
                            + "\t\t\t\t\t<orchestration-status>active</orchestration-status>\n"
                            + "\t\t\t\t\t<dhcp-enabled>%s</dhcp-enabled>\n"
                            + "\t\t\t\t\t<relationship-list>%s</relationship-list>\n" + "\t\t\t\t\t</subnet>")
                                    .formatted(MsoUtils.xmlEscape(subnetId), MsoUtils.xmlEscape(neutronSubnetId),
                                            MsoUtils.xmlEscape(gatewayAddress), MsoUtils.xmlEscape(netAddress),
                                            MsoUtils.xmlEscape(mask), MsoUtils.xmlEscape(ipVersion),
                                            MsoUtils.xmlEscape(dhcpEnabledSubnet), relationshipList);

                } else if (subnetOrchStatus.equals("pending-delete")) {
                    StringWriter writer = new StringWriter();
                    try {
                        Transformer transformer = TransformerFactory.newInstance().newTransformer();
                        transformer.transform(new DOMSource(node), new StreamResult(writer));
                    } catch (TransformerException e) {
                        throw new IllegalArgumentException("Unable to serialize network subnet", e);
                    }
                    subnet = writer.toString();

                } else {
                    subnet = "";
                }
            }
            sb.append(subnet);
        }

        subnets = utils.removeXmlPreamble(sb.toString());

        String subnetsList = ("<subnets>\n" + "\t\t\t%s\n" + "\t\t\t</subnets>").formatted(subnets);

        return subnetsList;
    }

    /**
     *
     * This method extracts the "value" node text for the the given subnet Id.
     *
     * @param String inputSource - xml that contains the subnet id key and value
     * @param String subnetId - for which you want the value of
     *
     * @return String value - node text of node named value associated with the given subnet id
     */
    public String extractNeutSubId(String inputSource, String subnetId) {

        String value = "";
        Document xml = parseXml(inputSource);
        NodeList nodeList = xml.getElementsByTagNameNS("*", "entry");
        for (int x = 0; x < nodeList.getLength(); x++) {
            Node node = nodeList.item(x);
            String subnet = "";
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element eElement = (Element) node;
                String key = eElement.getElementsByTagNameNS("*", "key").item(0).getTextContent();
                if (key.equals(subnetId)) {
                    value = eElement.getElementsByTagNameNS("*", "value").item(0).getTextContent();
                }
            }
        }
        return value;
    }

    public boolean isRollbackEnabled(DelegateExecution execution, String payloadXml) {

        boolean rollbackEnabled = false;
        boolean rollbackValueSet = false;
        if (Boolean.TRUE.equals(utils.nodeExists(payloadXml, "backout-on-failure"))) {
            String backoutValue = (String) utils.getNodeText(payloadXml, "backout-on-failure");
            if (backoutValue != null && !backoutValue.isEmpty()) {
                if (backoutValue.equalsIgnoreCase("false")) {
                    rollbackEnabled = false;
                } else {
                    rollbackEnabled = true;
                }
                rollbackValueSet = true;
            }
        }

        if (!rollbackValueSet) {

            String value = (String) UrnPropertiesReader.getVariable("mso.rollback", execution);
            if (value != null) {
                String normalized = value.trim();
                rollbackEnabled = "true".equalsIgnoreCase(normalized) || "y".equalsIgnoreCase(normalized)
                        || "1".equals(normalized);
            }
        }
        return rollbackEnabled;
    }

    /**
     * This method extracts the version for the the given ip-version.
     *
     * @param String ipvVersion - IP protocols version (ex: ipv4 or ipv6 or 4 or 6)
     * @return String version - digit version (ex: 4 or 6)
     */

    public String getIpvVersion(String ipvVersion) {

        String version = "";
        try {
            if (isNumber(ipvVersion)) {
                version = ipvVersion;
            } else {
                version = ipvVersion.substring(ipvVersion.indexOf("ipv") + 3);
                if (!isNumber(version)) {
                    version = ipvVersion;
                }
            }
        } catch (Exception ex) {
            version = ipvVersion;
        }
        return version;
    }

    private static boolean isNumber(String value) {
        try {
            new BigDecimal(value.trim());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

}
