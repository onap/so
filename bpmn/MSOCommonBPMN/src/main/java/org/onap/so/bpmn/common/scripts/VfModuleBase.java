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

package org.onap.so.bpmn.common.scripts;

import groovy.util.XmlParser;
import java.io.IOException;
import java.io.StringReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.function.BiConsumer;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

public abstract class VfModuleBase extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(VfModuleBase.class);


    private static final List<String> RESOURCE_IDENTITIES =
            List.of("vnf_id", "vnf_name", "vf_module_id", "vf_module_name");
    protected XmlParser xmlParser;

    /**
     * Retains the XML parser for compatibility with the legacy node lookup API.
     */
    protected XmlParser getXmlParser() {
        if (xmlParser == null) {
            try {
                xmlParser = new XmlParser();
            } catch (ParserConfigurationException | SAXException e) {
                throw new IllegalStateException(e);
            }
        }
        return xmlParser;
    }

    protected VfModule findVfModule(String genericVnf, String vfModuleId) {
        try {
            groovy.util.Node vnf = getXmlParser().parseText(genericVnf);
            groovy.util.Node modules = utils.getChildNode(vnf, "vf-modules");
            if (modules == null) {
                return null;
            }
            groovy.util.NodeList candidates = utils.getIdenticalChildren(modules, "vf-module");
            for (Object candidate : candidates) {
                groovy.util.Node module = (groovy.util.Node) candidate;
                groovy.util.Node id = utils.getChildNode(module, "vf-module-id");
                if (id != null && id.text().equals(vfModuleId)) {
                    return new VfModule(module, candidates.size() == 1);
                }
            }
            return null;
        } catch (IOException | SAXException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    protected String transformNetworkParamsToVnfNetworks(String paramsRootXml) {
        return transformInputParameters(paramsRootXml, "Exception transforming network params to vnfNetworks",
                (xml, param) -> {
                    String name = param.getAttributeNode("name").getValue();
                    if (name.endsWith("_network")) {
                        String role = name.substring(0, name.length() - "_network".length());
                        xml.append("\n\t\t\t\t\t\t<vnf-networks>\n\t\t\t\t\t\t\t<network-role>")
                                .append(MsoUtils.xmlEscape(role))
                                .append("</network-role>\n\t\t\t\t\t\t\t<network-name>")
                                .append(MsoUtils.xmlEscape(parameterText(param)))
                                .append("</network-name>\n\t\t\t\t\t\t</vnf-networks>\n\t\t\t\t\t");
                    }
                });
    }

    protected String transformParamsToEntries(String paramsRootXml) {
        return transformInputParameters(paramsRootXml, "Exception transforming params to entries",
                (xml, param) -> appendInputEntry(xml, param, false));
    }

    protected String transformVolumeParamsToEntries(String paramsRootXml) {
        return transformInputParameters(paramsRootXml, "Exception transforming params to entries",
                (xml, param) -> appendInputEntry(xml, param, true));
    }

    private String transformInputParameters(String paramsRootXml, String failureMessage,
            BiConsumer<StringBuilder, Element> append) {
        if (paramsRootXml == null || paramsRootXml.isEmpty()) {
            return "";
        }
        StringBuilder xml = new StringBuilder();
        try {
            Document root = parseXml(utils.removeXmlNamespaces(paramsRootXml));
            for (Node node = root.getDocumentElement().getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node.getNodeType() == Node.ELEMENT_NODE && "param".equals(node.getNodeName())) {
                    append.accept(xml, (Element) node);
                }
            }
        } catch (Exception e) {
            logger.warn(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_WARNING.toString(), failureMessage, "BPMN",
                    ErrorCode.UnknownError.getValue(), failureMessage + e);
        }
        return xml.toString();
    }

    private static void appendInputEntry(StringBuilder xml, Element param, boolean volume) {
        String key = param.getAttribute("name");
        if (volume && RESOURCE_IDENTITIES.contains(key)) {
            return;
        }
        String indent = volume ? "\t\t\t\t\t\t" : "\t\t\t\t\t";
        xml.append('\n').append(indent).append("<entry>\n").append(indent).append("\t<key>")
                .append(MsoUtils.xmlEscape(key)).append("</key>\n").append(indent).append("\t<value>")
                .append(MsoUtils.xmlEscape(parameterText(param))).append("</value>\n").append(indent)
                .append("</entry>\n").append(indent, 0, indent.length() - 1);
    }

    private static String parameterText(Element element) {
        StringBuilder text = new StringBuilder();
        for (Node node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                text.append(parameterText((Element) node));
            } else if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
                String value = node.getNodeValue();
                if (!value.trim().isEmpty()) {
                    text.append(value);
                }
            }
        }
        return text.toString();
    }

    private static Document parseXml(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setIgnoringComments(true);
            factory.setCoalescing(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    /*
     * Parses VNF parameters passed in on the incoming requests and SDNC parameters returned from SDNC get response and
     * puts them into the format expected by VNF adapter.
     *
     * @param vnfParamsMap - map of VNF parameters passed in the request body
     *
     * @param sdncGetResponse - response string from SDNC GET topology request
     *
     * @param vnfId
     *
     * @param vnfName
     *
     * @param vfModuleId
     *
     * @param vfModuleName
     *
     * @param vfModuleIndex - can be null
     *
     * @return a String of key/value entries for vfModuleParams
     */


    protected String buildVfModuleParams(Map<String, String> vnfParamsMap, String sdncGetResponse, String vnfId,
            String vnfName, String vfModuleId, String vfModuleName, String vfModuleIndex, String environmentContext,
            String workloadContext) {

        String data = (String) utils.getNodeXml(sdncGetResponse, "response-data");

        String serviceData = (String) utils.getNodeXml(data, "service-data");
        serviceData = utils.removeXmlPreamble(serviceData);
        serviceData = utils.removeXmlNamespaces(serviceData);
        String vnfRequestInfo = (String) utils.getNodeXml(serviceData, "vnf-request-information");
        String oldVnfId = (String) utils.getNodeXml(vnfRequestInfo, "vnf-id");
        oldVnfId = utils.removeXmlPreamble(oldVnfId);
        oldVnfId = utils.removeXmlNamespaces(oldVnfId);
        utils.getNodeText(serviceData.replace(oldVnfId, ""), "vnf-id");
        Document topology = parseXml(data);
        Map<Object, String> paramsMap = initialParameters(vnfId, vnfName, vfModuleId, vfModuleName, vfModuleIndex,
                environmentContext, workloadContext);
        addAvailabilityZones(topology, paramsMap);
        addNetworks(topology, topology, paramsMap);
        addVms(topology, "vnf-vms", paramsMap);
        addControllerParameters(data, topology, "vnf-parameters", "vnf-parameter-name", "vnf-parameter-value",
                paramsMap);
        return formatParameters(paramsMap, vnfParamsMap, false, "\t\t\t\t\t\t");
    }

    /*
     * Parses VNF parameters passed in on the incoming requests and SDNC parameters returned from SDNC get response for
     * both VNF and VF Module and puts them into the format expected by VNF adapter.
     *
     * @param vnfParamsMap - map of VNF parameters passed in the request body
     *
     * @param vnfSdncGetResponse - response string from SDNC GET VNF topology request
     *
     * @param vfmoduleSdncGetResponse - response string from SDNC GET VF Module topology request
     *
     * @param vnfId
     *
     * @param vnfName
     *
     * @param vfModuleId
     *
     * @param vfModuleName
     *
     * @param vfModuleIndex - can be null
     *
     * @return a String of key/value entries for vfModuleParams
     */

    protected String buildVfModuleParamsFromCombinedTopologies(Map<String, String> vnfParamsMap,
            String vnfSdncGetResponse, String vfmoduleSdncGetResponse, String vnfId, String vnfName, String vfModuleId,
            String vfModuleName, String vfModuleIndex, String environmentContext, String workloadContext) {

        Map<Object, String> paramsMap = initialParameters(vnfId, vnfName, vfModuleId, vfModuleName, vfModuleIndex,
                environmentContext, workloadContext);
        String vnfData = (String) utils.getNodeXml(vnfSdncGetResponse, "response-data");

        Document responseXmlVnf = parseXml(vnfData);
        addAvailabilityZones(responseXmlVnf, paramsMap);

        String vfModuleData = (String) utils.getNodeXml(vfmoduleSdncGetResponse, "response-data");

        String vfModuleTopology = (String) utils.getNodeXml(vfModuleData, "vf-module-topology");
        vfModuleTopology = utils.removeXmlPreamble(vfModuleTopology);
        vfModuleTopology = utils.removeXmlNamespaces(vfModuleTopology);
        utils.getNodeXml(vfModuleTopology, "vf-module-topology-identifier");

        Document responseXmlVfModule = parseXml(vfModuleData);
        addNetworks(responseXmlVnf, responseXmlVfModule, paramsMap);
        addVms(responseXmlVfModule, "vm", paramsMap);
        addControllerParameters(vnfData, responseXmlVnf, "param", "name", "value", paramsMap);
        addControllerParameters(vfModuleData, responseXmlVfModule, "param", "name", "value", paramsMap);
        return formatParameters(paramsMap, vnfParamsMap, true, "\t\t\t\t\t");
    }

    private static Map<Object, String> initialParameters(String vnfId, String vnfName, String vfModuleId,
            String vfModuleName, String vfModuleIndex, String environmentContext, String workloadContext) {
        Map<Object, String> paramsMap = new HashMap<>();

        if (vfModuleIndex != null) {
            paramsMap.put("vf_module_index", String.valueOf(vfModuleIndex));
        }

        paramsMap.put("vnf_id", String.valueOf(vnfId));
        paramsMap.put("vnf_name", String.valueOf(vnfName));
        paramsMap.put("vf_module_id", String.valueOf(vfModuleId));
        paramsMap.put("vf_module_name", String.valueOf(vfModuleName));
        paramsMap.put("environment_context", String.valueOf(environmentContext));
        paramsMap.put("workload_context", String.valueOf(workloadContext));
        return paramsMap;
    }

    private void addAvailabilityZones(Document responseXml, Map<Object, String> paramsMap) {
        NodeList aZonesList = responseXml.getElementsByTagNameNS("*", "availability-zones");
        for (int index = 0; index < aZonesList.getLength(); index++) {
            Element zone = (Element) aZonesList.item(index);
            paramsMap.put(new InterpolatedParameterName("availability_zone_" + index),
                    utils.getElementText(zone, "availability-zone"));
        }
    }

    private void addNetworks(Document vnfTopology, Document vmTopology, Map<Object, String> paramsMap) {
        NodeList vmNetworksListGlobal = vmTopology.getElementsByTagNameNS("*", "vm-networks");
        Map<String, String> networkRoleMap = new HashMap<String, String>();
        for (int n = 0; n < vmNetworksListGlobal.getLength(); n++) {
            Node nodeNetworkKey = vmNetworksListGlobal.item(n);
            if (nodeNetworkKey.getNodeType() == Node.ELEMENT_NODE) {
                Element eElementNetworkKey = (Element) nodeNetworkKey;
                String networkRole = utils.getElementText(eElementNetworkKey, "network-role");
                String networkRoleValue = utils.getElementText(eElementNetworkKey, "network-role-tag");
                if (networkRoleValue.isEmpty()) {
                    networkRoleValue = networkRole;
                }
                networkRoleMap.put(networkRole, networkRoleValue);
            }
        }

        NodeList vnfNetworkList = vnfTopology.getElementsByTagNameNS("*", "vnf-networks");
        for (int x = 0; x < vnfNetworkList.getLength(); x++) {
            Node node = vnfNetworkList.item(x);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element eElement = (Element) node;
                String vnfNetworkKey = utils.getElementText(eElement, "network-role-tag");
                String networkRole = utils.getElementText(eElement, "network-role");
                if (vnfNetworkKey.isEmpty()) {
                    vnfNetworkKey = networkRoleMap.get(networkRole);
                    if (vnfNetworkKey == null || vnfNetworkKey.isEmpty()) {
                        vnfNetworkKey = networkRole;
                    }
                }
                String vnfNetworkNeutronIdValue = utils.getElementText(eElement, "neutron-id");
                String vnfNetworkNetNameValue = utils.getElementText(eElement, "network-name");
                String vnfNetworkSubNetIdValue = utils.getElementText(eElement, "subnet-id");
                String vnfNetworkV6SubNetIdValue = utils.getElementText(eElement, "ipv6-subnet-id");
                String vnfNetworkNetFqdnValue = utils.getElementText(eElement, "contrail-network-fqdn");
                paramsMap.put(new InterpolatedParameterName(String.valueOf(vnfNetworkKey) + "_net_id"),
                        String.valueOf(vnfNetworkNeutronIdValue));
                paramsMap.put(new InterpolatedParameterName(String.valueOf(vnfNetworkKey) + "_net_name"),
                        String.valueOf(vnfNetworkNetNameValue));
                paramsMap.put(new InterpolatedParameterName(String.valueOf(vnfNetworkKey) + "_subnet_id"),
                        String.valueOf(vnfNetworkSubNetIdValue));
                paramsMap.put(new InterpolatedParameterName(String.valueOf(vnfNetworkKey) + "_v6_subnet_id"),
                        String.valueOf(vnfNetworkV6SubNetIdValue));
                paramsMap.put(new InterpolatedParameterName(String.valueOf(vnfNetworkKey) + "_net_fqdn"),
                        String.valueOf(vnfNetworkNetFqdnValue));

                NodeList sriovVlanFilterList = eElement.getElementsByTagNameNS("*", "sriov-vlan-filter-list");
                StringBuffer sriovFilterBuf = new StringBuffer();
                String values = "";
                for (int i = 0; i < sriovVlanFilterList.getLength(); i++) {
                    Node node1 = sriovVlanFilterList.item(i);
                    if (node1.getNodeType() == Node.ELEMENT_NODE) {
                        Element eElement1 = (Element) node1;
                        String value = utils.getElementText(eElement1, "sriov-vlan-filter");
                        if (i != sriovVlanFilterList.getLength() - 1) {
                            values = sriovFilterBuf.append(value + ",").toString();
                        } else {
                            values = sriovFilterBuf.append(value).toString();
                        }
                    }
                }
                if (!values.isEmpty()) {
                    paramsMap.put(new InterpolatedParameterName(String.valueOf(vnfNetworkKey) + "_ATT_VF_VLAN_FILTER"),
                            String.valueOf(values));
                }
            }
        }
    }

    private void addVms(Document vmTopology, String vmTag, Map<Object, String> paramsMap) {
        String key;
        String value;
        String networkKey;
        String floatingIPKey;
        String floatingIPKeyValue;
        String floatingIPV6Key;
        String floatingIPV6KeyValue;
        NodeList vmsList = vmTopology.getElementsByTagNameNS("*", vmTag);
        for (int x = 0; x < vmsList.getLength(); x++) {
            Node node = vmsList.item(x);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element eElement = (Element) node;
                key = utils.getElementText(eElement, "vm-type");
                String values = null;
                String position = "0";
                StringBuilder sb1 = new StringBuilder();
                NodeList valueList = eElement.getElementsByTagNameNS("*", "vm-names");
                NodeList vmNetworksList = eElement.getElementsByTagNameNS("*", "vm-networks");
                for (int i = 0; i < valueList.getLength(); i++) {
                    Node node1 = valueList.item(i);
                    if (node1.getNodeType() == Node.ELEMENT_NODE) {
                        Element eElement1 = (Element) node1;
                        value = utils.getElementText(eElement1, "vm-name");
                        if (i != valueList.getLength() - 1) {
                            values = sb1.append(value + ",").toString();
                        } else {
                            values = sb1.append(value).toString();
                        }
                        position = Integer.toString(i);
                        paramsMap.put(
                                new InterpolatedParameterName(
                                        String.valueOf(key) + "_name_" + String.valueOf(position)),
                                String.valueOf(value));
                    }
                }
                for (int n = 0; n < vmNetworksList.getLength(); n++) {
                    Node nodeNetworkKey = vmNetworksList.item(n);
                    if (nodeNetworkKey.getNodeType() == Node.ELEMENT_NODE) {
                        Element eElementNetworkKey = (Element) nodeNetworkKey;
                        String ipAddressValues = null;
                        String ipV6AddressValues = null;
                        String networkPosition = "0";
                        StringBuilder sb2 = new StringBuilder();
                        StringBuilder sb3 = new StringBuilder();
                        StringBuilder sb4 = new StringBuilder();
                        networkKey = utils.getElementText(eElementNetworkKey, "network-role-tag");
                        if (networkKey.isEmpty()) {
                            networkKey = utils.getElementText(eElementNetworkKey, "network-role");
                        }
                        floatingIPKey = key + "_" + networkKey + "_floating_ip";
                        floatingIPKeyValue = utils.getElementText(eElementNetworkKey, "floating-ip");
                        if (!floatingIPKeyValue.isEmpty()) {
                            paramsMap.put(new InterpolatedParameterName(String.valueOf(floatingIPKey)),
                                    String.valueOf(floatingIPKeyValue));
                        }
                        floatingIPV6Key = key + "_" + networkKey + "_floating_v6_ip";
                        floatingIPV6KeyValue = utils.getElementText(eElementNetworkKey, "floating-ip-v6");
                        if (!floatingIPV6KeyValue.isEmpty()) {
                            paramsMap.put(new InterpolatedParameterName(String.valueOf(floatingIPV6Key)),
                                    String.valueOf(floatingIPV6KeyValue));
                        }
                        NodeList networkIpsList = eElementNetworkKey.getElementsByTagNameNS("*", "network-ips");
                        for (int a = 0; a < networkIpsList.getLength(); a++) {
                            Node ipAddress = networkIpsList.item(a);
                            if (ipAddress.getNodeType() == Node.ELEMENT_NODE) {
                                Element eElementIpAddress = (Element) ipAddress;
                                String ipAddressValue = utils.getElementText(eElementIpAddress, "ip-address");
                                if (a != networkIpsList.getLength() - 1) {
                                    ipAddressValues = sb2.append(ipAddressValue + ",").toString();
                                } else {
                                    ipAddressValues = sb2.append(ipAddressValue).toString();
                                }
                                networkPosition = Integer.toString(a);
                                paramsMap.put(
                                        new InterpolatedParameterName(
                                                String.valueOf(key) + "_" + String.valueOf(networkKey) + "_ip_"
                                                        + String.valueOf(networkPosition)),
                                        String.valueOf(ipAddressValue));
                            }
                        }

                        paramsMap.put(
                                new InterpolatedParameterName(
                                        String.valueOf(key) + "_" + String.valueOf(networkKey) + "_ips"),
                                String.valueOf(ipAddressValues));

                        NodeList interfaceRoutePrefixesList =
                                eElementNetworkKey.getElementsByTagNameNS("*", "interface-route-prefixes");
                        String interfaceRoutePrefixValues = sb3.append("[").toString();
                        for (int a = 0; a < interfaceRoutePrefixesList.getLength(); a++) {
                            Node interfaceRoutePrefix = interfaceRoutePrefixesList.item(a);
                            if (interfaceRoutePrefix.getNodeType() == Node.ELEMENT_NODE) {
                                Element eElementInterfaceRoutePrefix = (Element) interfaceRoutePrefix;
                                String interfaceRoutePrefixValue = utils.getElementText(eElementInterfaceRoutePrefix,
                                        "interface-route-prefix-cidr");
                                if (interfaceRoutePrefixValue == null || interfaceRoutePrefixValue.isEmpty()) {
                                    interfaceRoutePrefixValue = utils.getElementText(eElementInterfaceRoutePrefix,
                                            "interface-route-prefix");
                                }
                                if (a != interfaceRoutePrefixesList.getLength() - 1) {
                                    interfaceRoutePrefixValues =
                                            sb3.append("{\"interface_route_table_routes_route_prefix\": \""
                                                    + interfaceRoutePrefixValue + "\"}" + ",").toString();
                                } else {
                                    interfaceRoutePrefixValues =
                                            sb3.append("{\"interface_route_table_routes_route_prefix\": \""
                                                    + interfaceRoutePrefixValue + "\"}").toString();
                                }
                            }
                        }
                        interfaceRoutePrefixValues = sb3.append("]").toString();
                        if (interfaceRoutePrefixesList.getLength() > 0) {
                            paramsMap.put(
                                    new InterpolatedParameterName(
                                            String.valueOf(key) + "_" + String.valueOf(networkKey) + "_route_prefixes"),
                                    String.valueOf(interfaceRoutePrefixValues));
                        }

                        NodeList networkIpsV6List = eElementNetworkKey.getElementsByTagNameNS("*", "network-ips-v6");
                        for (int a = 0; a < networkIpsV6List.getLength(); a++) {
                            Node ipV6Address = networkIpsV6List.item(a);
                            if (ipV6Address.getNodeType() == Node.ELEMENT_NODE) {
                                Element eElementIpV6Address = (Element) ipV6Address;
                                String ipV6AddressValue = utils.getElementText(eElementIpV6Address, "ip-address-ipv6");
                                if (a != networkIpsV6List.getLength() - 1) {
                                    ipV6AddressValues = sb4.append(ipV6AddressValue + ",").toString();
                                } else {
                                    ipV6AddressValues = sb4.append(ipV6AddressValue).toString();
                                }
                                networkPosition = Integer.toString(a);
                                paramsMap.put(
                                        new InterpolatedParameterName(
                                                String.valueOf(key) + "_" + String.valueOf(networkKey) + "_v6_ip_"
                                                        + String.valueOf(networkPosition)),
                                        String.valueOf(ipV6AddressValue));
                            }
                        }
                        paramsMap.put(
                                new InterpolatedParameterName(
                                        String.valueOf(key) + "_" + String.valueOf(networkKey) + "_v6_ips"),
                                String.valueOf(ipV6AddressValues));
                    }
                }
                paramsMap.put(new InterpolatedParameterName(String.valueOf(key) + "_names"), String.valueOf(values));
            }
        }
    }

    private void addControllerParameters(String response, Document topology, String container, String nameTag,
            String valueTag, Map<Object, String> paramsMap) {
        String children = utils.getChildNodes(response, container);
        if (children == null || children.isEmpty()) {
            return;
        }
        NodeList parameters = topology.getElementsByTagNameNS("*", container);
        for (int i = 0; i < parameters.getLength(); i++) {
            Element param = (Element) parameters.item(i);
            String name = utils.getElementText(param, nameTag);
            if (!RESOURCE_IDENTITIES.contains(name)) {
                paramsMap.put(new InterpolatedParameterName(name), utils.getElementText(param, valueTag));
            }
        }
    }

    private static String formatParameters(Map<Object, String> params, Map<String, String> requestParams,
            boolean includeOofDirectives, String indent) {
        StringJoiner controller = directiveAttributes();
        params.forEach((key, value) -> controller.add(directiveAttribute(key.toString(), value)));
        params.put("sdnc_directives", controller.toString());

        StringJoiner user = directiveAttributes();
        if (requestParams != null) {
            for (Map.Entry<?, ?> entry : requestParams.entrySet()) {
                String name = String.valueOf(entry.getKey());
                String value = String.valueOf(entry.getValue());
                params.put(new InterpolatedParameterName(name), value);
                if (includeOofDirectives || !"oof_directives".equals(name)) {
                    user.add(directiveAttribute(name, value));
                }
            }
        }
        params.put("user_directives", user.toString());

        StringBuilder xml = new StringBuilder();
        params.forEach((key, value) -> xml.append("<entry>\n").append(indent).append("\t<key>")
                .append(MsoUtils.xmlEscape(key.toString())).append("</key>\n").append(indent).append("\t<value>")
                .append(MsoUtils.xmlEscape(value)).append("</value>\n").append(indent).append("</entry>\n")
                .append(indent));
        return xml.toString();
    }

    private static StringJoiner directiveAttributes() {
        return new StringJoiner(",", "{ \"attributes\": [", "]}").setEmptyValue("{}");
    }

    private static String directiveAttribute(String name, String value) {
        return "{\"attribute_name\":\"" + name + "\",\"attribute_value\":\"" + value + "\"}";
    }

    /**
     * Dynamic Groovy keys were distinct from the fixed String keys in the parameter map. Keep their hash and equality
     * so colliding names retain both entries and the previous wire order.
     */
    private static final class InterpolatedParameterName implements Comparable<InterpolatedParameterName> {
        private final String name;

        private InterpolatedParameterName(String name) {
            this.name = name;
        }

        @Override
        public int compareTo(InterpolatedParameterName other) {
            return name.compareTo(other.name);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof InterpolatedParameterName && name.equals(((InterpolatedParameterName) other).name);
        }

        @Override
        public int hashCode() {
            return name.hashCode() + 37;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /*
     * VBNG specific method that parses VNF parameters passed in on the incoming requests and SDNC parameters returned
     * from SDNC get response and puts them into the format expected by VNF adapter.
     *
     * @param vnfParamsMap - map of VNF parameters passed in the request body
     *
     * @param sdncGetResponse - response string from SDNC GET topology request
     *
     * @param vnfId
     *
     * @param vnfName
     *
     * @param vfModuleId
     *
     * @param vfModuleName
     *
     * @return a String of key/value entries for vfModuleParams
     */

    protected String buildVfModuleParamsVbng(String vnfParams, String sdncGetResponse, String vnfId, String vnfName,
            String vfModuleId, String vfModuleName) {

        // Get SDNC Response Data

        String data = (String) utils.getNodeXml(sdncGetResponse, "response-data");



        String vnfInfo =
                "<entry>\n\t\t\t\t<key>vnf_id</key>\n\t\t\t\t<value>" + String.valueOf(MsoUtils.xmlEscape(vnfId))
                        + "</value>\n\t\t\t</entry>\n\t\t\t<entry>\n\t\t\t\t<key>vnf_name</key>\n\t\t\t\t<value>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfName))
                        + "</value>\n\t\t\t</entry>\n\t\t\t<entry>\n\t\t\t\t<key>vf_module_id</key>\n\t\t\t\t<value>"
                        + String.valueOf(MsoUtils.xmlEscape(vfModuleId))
                        + "</value>\n\t\t\t</entry>\n\t\t\t<entry>\n\t\t\t\t<key>vf_module_name</key>\n\t\t\t\t<value>"
                        + String.valueOf(MsoUtils.xmlEscape(vfModuleName)) + "</value>\n\t\t\t</entry>";

        logger.debug("vnfInfo: " + vnfInfo);

        Document responseXml = parseXml(data);


        // Availability Zones Data
        String aZones = "";
        StringBuilder sbAZone = new StringBuilder();
        NodeList aZonesList = responseXml.getElementsByTagNameNS("*", "availability-zones");
        String aZonePosition = "0";
        for (int z = 0; z < aZonesList.getLength(); z++) {
            Node node = aZonesList.item(z);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element eElement = (Element) node;
                String aZoneValue = utils.getElementText(eElement, "availability-zone");
                aZonePosition = Integer.toString(z);
                String aZoneXml = "<entry>\n\t\t\t\t\t\t<key>availability_zone_"
                        + String.valueOf(MsoUtils.xmlEscape(aZonePosition)) + "</key>\n\t\t\t\t\t\t<value>"
                        + String.valueOf(MsoUtils.xmlEscape(aZoneValue)) + "</value>\n\t\t\t\t\t</entry>";
                aZones = sbAZone.append(aZoneXml).toString();
            }
        }

        // Map of network-roles and network-tags from vm-networks

        NodeList vmNetworksListGlobal = responseXml.getElementsByTagNameNS("*", "vm-networks");
        Map<String, String> networkRoleMap = new HashMap<String, String>();
        for (int n = 0; n < vmNetworksListGlobal.getLength(); n++) {
            Node nodeNetworkKey = vmNetworksListGlobal.item(n);
            if (nodeNetworkKey.getNodeType() == Node.ELEMENT_NODE) {
                Element eElementNetworkKey = (Element) nodeNetworkKey;
                String networkRole = utils.getElementText(eElementNetworkKey, "network-role");
                String networkRoleValue = utils.getElementText(eElementNetworkKey, "network-role-tag");
                if (networkRoleValue.isEmpty()) {
                    networkRoleValue = networkRole;
                }
                networkRoleMap.put(networkRole, networkRoleValue);
            }
        }

        // VNF Networks Data
        String vnfNetworkNetId = "";
        String vnfNetworkNetName = "";
        String vnfNetworkSubNetId = "";
        String vnfNetworkV6SubNetId = "";
        String vnfNetworkNetFqdn = "";
        String vnfNetworksSriovVlanFilters = "";
        StringBuilder sbNet = new StringBuilder();
        StringBuilder sbNet2 = new StringBuilder();
        StringBuilder sbNet3 = new StringBuilder();
        StringBuilder sbNet4 = new StringBuilder();
        StringBuilder sbNet5 = new StringBuilder();
        StringBuilder sbNet6 = new StringBuilder();
        NodeList vnfNetworkList = responseXml.getElementsByTagNameNS("*", "vnf-networks");
        for (int x = 0; x < vnfNetworkList.getLength(); x++) {
            Node node = vnfNetworkList.item(x);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element eElement = (Element) node;
                String vnfNetworkKey = utils.getElementText(eElement, "network-role-tag");
                String networkRole = utils.getElementText(eElement, "network-role");
                if (vnfNetworkKey.isEmpty()) {
                    vnfNetworkKey = networkRoleMap.get(networkRole);
                    if (vnfNetworkKey == null || vnfNetworkKey.isEmpty()) {
                        vnfNetworkKey = networkRole;
                    }
                }
                String vnfNetworkNeutronIdValue = utils.getElementText(eElement, "neutron-id");
                String vnfNetworkNetNameValue = utils.getElementText(eElement, "network-name");
                String vnfNetworkSubNetIdValue = utils.getElementText(eElement, "subnet-id");
                String vnfNetworkV6SubNetIdValue = utils.getElementText(eElement, "ipv6-subnet-id");
                String vnfNetworkNetFqdnValue = utils.getElementText(eElement, "contrail-network-fqdn");
                String vnfNetworkNetIdXml = "<entry>\n\t\t\t\t\t\t\t<key>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfNetworkKey)) + "_net_id</key>\n\t\t\t\t\t\t\t<value>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfNetworkNeutronIdValue))
                        + "</value>\n\t\t\t\t\t\t</entry>";
                vnfNetworkNetId = sbNet.append(vnfNetworkNetIdXml).toString();
                String vnfNetworkNetNameXml = "<entry>\n\t\t\t\t\t\t<key>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfNetworkKey)) + "_net_name</key>\n\t\t\t\t\t\t<value>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfNetworkNetNameValue)) + "</value>\n\t\t\t\t</entry>";
                vnfNetworkNetName = sbNet2.append(vnfNetworkNetNameXml).toString();
                String vnfNetworkSubNetIdXml = "<entry>\n\t\t\t\t\t\t<key>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfNetworkKey)) + "_subnet_id</key>\n\t\t\t\t\t\t<value>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfNetworkSubNetIdValue)) + "</value>\n\t\t\t\t</entry>";
                vnfNetworkSubNetId = sbNet3.append(vnfNetworkSubNetIdXml).toString();
                String vnfNetworkV6SubNetIdXml = "<entry>\n\t\t\t\t\t\t<key>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfNetworkKey)) + "_v6_subnet_id</key>\n\t\t\t\t\t\t<value>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfNetworkV6SubNetIdValue)) + "</value>\n\t\t\t\t</entry>";
                vnfNetworkV6SubNetId = sbNet5.append(vnfNetworkV6SubNetIdXml).toString();
                String vnfNetworkNetFqdnXml = "<entry>\n\t\t\t\t\t\t<key>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfNetworkKey)) + "_net_fqdn</key>\n\t\t\t\t\t\t<value>"
                        + String.valueOf(MsoUtils.xmlEscape(vnfNetworkNetFqdnValue)) + "</value>\n\t\t\t\t</entry>";
                vnfNetworkNetFqdn = sbNet4.append(vnfNetworkNetFqdnXml).toString();
                NodeList sriovVlanFilterList = eElement.getElementsByTagNameNS("*", "sriov-vlan-filter-list");
                StringBuffer sriovFilterBuf = new StringBuffer();
                String values = "";
                for (int i = 0; i < sriovVlanFilterList.getLength(); i++) {
                    Node node1 = sriovVlanFilterList.item(i);
                    if (node1.getNodeType() == Node.ELEMENT_NODE) {
                        Element eElement1 = (Element) node1;
                        String value = utils.getElementText(eElement1, "sriov-vlan-filter");
                        if (i != sriovVlanFilterList.getLength() - 1) {
                            values = sriovFilterBuf.append(value + ",").toString();
                        } else {
                            values = sriovFilterBuf.append(value).toString();
                        }
                    }
                }
                if (!values.isEmpty()) {
                    String vnfNetworkSriovVlanFilterXml =
                            "<entry>\n\t\t\t\t\t\t<key>" + String.valueOf(MsoUtils.xmlEscape(vnfNetworkKey))
                                    + "_ATT_VF_VLAN_FILTER</key>\n\t\t\t\t\t\t<value>"
                                    + String.valueOf(MsoUtils.xmlEscape(values)) + "</value>\n\t\t\t\t\t</entry>";
                    vnfNetworksSriovVlanFilters = sbNet6.append(vnfNetworkSriovVlanFilterXml).toString();
                }
            }
        }

        // VNF-VMS Data
        String vnfVMS = "";
        String vnfVMSPositions = "";
        String vmNetworks = "";
        String vmNetworksPositions = "";
        String vmNetworksPositionsV6 = "";
        String interfaceRoutePrefixes = "";
        String key;
        String value;
        String networkKey;
        String floatingIPKey;
        String floatingIPKeyValue;
        String floatingIPV6Key;
        String floatingIPV6KeyValue;
        StringBuilder sb = new StringBuilder();
        StringBuilder sbPositions = new StringBuilder();
        StringBuilder sbVmNetworks = new StringBuilder();
        StringBuilder sbNetworksPositions = new StringBuilder();
        StringBuilder sbInterfaceRoutePrefixes = new StringBuilder();
        StringBuilder sbNetworksPositionsV6 = new StringBuilder();

        NodeList vmsList = responseXml.getElementsByTagNameNS("*", "vnf-vms");
        for (int x = 0; x < vmsList.getLength(); x++) {
            Node node = vmsList.item(x);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element eElement = (Element) node;
                key = utils.getElementText(eElement, "vm-type");
                String values = null;
                String position = "0";
                StringBuilder sb1 = new StringBuilder();
                NodeList valueList = eElement.getElementsByTagNameNS("*", "vm-names");
                NodeList vmNetworksList = eElement.getElementsByTagNameNS("*", "vm-networks");
                for (int i = 0; i < valueList.getLength(); i++) {
                    Node node1 = valueList.item(i);
                    if (node1.getNodeType() == Node.ELEMENT_NODE) {
                        Element eElement1 = (Element) node1;
                        value = utils.getElementText(eElement1, "vm-name");
                        if (i != valueList.getLength() - 1) {
                            values = sb1.append(value + ",").toString();
                        } else {
                            values = sb1.append(value).toString();
                        }
                        position = Integer.toString(i);
                        throw new IllegalStateException(
                                "No such property: nfVMSPositions for class: " + getClass().getName());
                    }
                }
                for (int n = 0; n < vmNetworksList.getLength(); n++) {
                    String floatingIpKeyValueStr = "";
                    String floatingIpV6KeyValueStr = "";
                    Node nodeNetworkKey = vmNetworksList.item(n);
                    if (nodeNetworkKey.getNodeType() == Node.ELEMENT_NODE) {
                        Element eElementNetworkKey = (Element) nodeNetworkKey;
                        String ipAddressValues = null;
                        String ipV6AddressValues = null;
                        String networkPosition = "0";
                        StringBuilder sb2 = new StringBuilder();
                        StringBuilder sb3 = new StringBuilder();
                        StringBuilder sb4 = new StringBuilder();
                        networkKey = utils.getElementText(eElementNetworkKey, "network-role-tag");
                        if (networkKey.isEmpty()) {
                            networkKey = utils.getElementText(eElementNetworkKey, "network-role");
                        }
                        floatingIPKey = key + "_" + networkKey + "_floating_ip";
                        floatingIPKeyValue = utils.getElementText(eElementNetworkKey, "floating-ip");
                        if (!floatingIPKeyValue.isEmpty()) {
                            floatingIpKeyValueStr = "<entry>\n\t\t\t\t\t\t\t\t<key>" + String.valueOf(floatingIPKey)
                                    + "</key>\n\t\t\t\t\t\t\t\t<value>" + String.valueOf(floatingIPKeyValue)
                                    + "</value>\n\t\t\t\t\t\t\t</entry>";
                        }
                        floatingIPV6Key = key + "_" + networkKey + "_floating_v6_ip";
                        floatingIPV6KeyValue = utils.getElementText(eElementNetworkKey, "floating-ip-v6");
                        if (!floatingIPV6KeyValue.isEmpty()) {
                            floatingIpV6KeyValueStr = "<entry>\n\t\t\t\t\t\t\t\t<key>" + String.valueOf(floatingIPV6Key)
                                    + "</key>\n\t\t\t\t\t\t\t\t<value>" + String.valueOf(floatingIPV6KeyValue)
                                    + "</value>\n\t\t\t\t\t\t\t</entry>";
                        }
                        NodeList networkIpsList = eElementNetworkKey.getElementsByTagNameNS("*", "network-ips");
                        for (int a = 0; a < networkIpsList.getLength(); a++) {
                            Node ipAddress = networkIpsList.item(a);
                            if (ipAddress.getNodeType() == Node.ELEMENT_NODE) {
                                Element eElementIpAddress = (Element) ipAddress;
                                String ipAddressValue = utils.getElementText(eElementIpAddress, "ip-address");
                                if (a != networkIpsList.getLength() - 1) {
                                    ipAddressValues = sb2.append(ipAddressValue + ",").toString();
                                } else {
                                    ipAddressValues = sb2.append(ipAddressValue).toString();
                                }
                                networkPosition = Integer.toString(a);
                                String vmNetworksPositionsXml =
                                        "<entry>\n\t\t\t\t\t\t\t\t\t\t<key>" + String.valueOf(MsoUtils.xmlEscape(key))
                                                + "_" + String.valueOf(MsoUtils.xmlEscape(networkKey)) + "_ip_"
                                                + String.valueOf(MsoUtils.xmlEscape(networkPosition))
                                                + "</key>\n\t\t\t\t\t\t\t\t\t\t<value>"
                                                + String.valueOf(MsoUtils.xmlEscape(ipAddressValue))
                                                + "</value>\n\t\t\t\t\t\t\t\t\t</entry>";
                                vmNetworksPositions = sbNetworksPositions.append(vmNetworksPositionsXml).toString();
                            }
                        }
                        vmNetworksPositions = sbNetworksPositions.append(floatingIpKeyValueStr)
                                .append(floatingIpV6KeyValueStr).toString();
                        String vmNetworksXml = "<entry>\n\t\t\t\t\t\t\t\t<key>"
                                + String.valueOf(MsoUtils.xmlEscape(key)) + "_"
                                + String.valueOf(MsoUtils.xmlEscape(networkKey)) + "_ips</key>\n\t\t\t\t\t\t\t\t<value>"
                                + String.valueOf(MsoUtils.xmlEscape(ipAddressValues))
                                + "</value>\n\t\t\t\t\t\t\t</entry>";
                        vmNetworks = sbVmNetworks.append(vmNetworksXml).toString();
                        NodeList interfaceRoutePrefixesList =
                                eElementNetworkKey.getElementsByTagNameNS("*", "interface-route-prefixes");
                        String interfaceRoutePrefixValues = sb3.append("[").toString();
                        for (int a = 0; a < interfaceRoutePrefixesList.getLength(); a++) {
                            Node interfaceRoutePrefix = interfaceRoutePrefixesList.item(a);
                            if (interfaceRoutePrefix.getNodeType() == Node.ELEMENT_NODE) {
                                Element eElementInterfaceRoutePrefix = (Element) interfaceRoutePrefix;
                                String interfaceRoutePrefixValue = utils.getElementText(eElementInterfaceRoutePrefix,
                                        "interface-route-prefix-cidr");
                                if (interfaceRoutePrefixValue == null || interfaceRoutePrefixValue.isEmpty()) {
                                    interfaceRoutePrefixValue = utils.getElementText(eElementInterfaceRoutePrefix,
                                            "interface-route-prefix");
                                }
                                if (a != interfaceRoutePrefixesList.getLength() - 1) {
                                    interfaceRoutePrefixValues =
                                            sb3.append("{\"interface_route_table_routes_route_prefix\": \""
                                                    + interfaceRoutePrefixValue + "\"}" + ",").toString();
                                } else {
                                    interfaceRoutePrefixValues =
                                            sb3.append("{\"interface_route_table_routes_route_prefix\": \""
                                                    + interfaceRoutePrefixValue + "\"}").toString();
                                }
                            }
                        }
                        interfaceRoutePrefixValues = sb3.append("]").toString();
                        if (interfaceRoutePrefixesList.getLength() > 0) {
                            String interfaceRoutePrefixesXml =
                                    "<entry>\n\t\t\t\t\t\t\t\t\t\t\t<key>" + String.valueOf(MsoUtils.xmlEscape(key))
                                            + "_" + String.valueOf(MsoUtils.xmlEscape(networkKey))
                                            + "_route_prefixes</key>\n\t\t\t\t\t\t\t\t\t\t\t<value>"
                                            + String.valueOf(MsoUtils.xmlEscape(interfaceRoutePrefixValues))
                                            + "</value>\n\t\t\t\t\t\t\t\t\t\t</entry>";
                            interfaceRoutePrefixes =
                                    sbInterfaceRoutePrefixes.append(interfaceRoutePrefixesXml).toString();
                        }

                        NodeList networkIpsV6List = eElementNetworkKey.getElementsByTagNameNS("*", "network-ips-v6");
                        for (int a = 0; a < networkIpsV6List.getLength(); a++) {
                            Node ipV6Address = networkIpsV6List.item(a);
                            if (ipV6Address.getNodeType() == Node.ELEMENT_NODE) {
                                Element eElementIpV6Address = (Element) ipV6Address;
                                String ipV6AddressValue = utils.getElementText(eElementIpV6Address, "ip-address-ipv6");
                                if (a != networkIpsV6List.getLength() - 1) {
                                    ipV6AddressValues = sb4.append(ipV6AddressValue + ",").toString();
                                } else {
                                    ipV6AddressValues = sb4.append(ipV6AddressValue).toString();
                                }
                                networkPosition = Integer.toString(a);
                                String vmNetworksPositionsV6Xml =
                                        "<entry>\n\t\t\t\t\t\t\t\t\t\t<key>" + String.valueOf(MsoUtils.xmlEscape(key))
                                                + "_" + String.valueOf(MsoUtils.xmlEscape(networkKey)) + "_v6_ip_"
                                                + String.valueOf(MsoUtils.xmlEscape(networkPosition))
                                                + "</key>\n\t\t\t\t\t\t\t\t\t\t<value>"
                                                + String.valueOf(MsoUtils.xmlEscape(ipV6AddressValue))
                                                + "</value>\n\t\t\t\t\t\t\t\t\t\t</entry>";
                                vmNetworksPositionsV6 =
                                        sbNetworksPositionsV6.append(vmNetworksPositionsV6Xml).toString();
                            }
                        }
                        String vmNetworksV6Xml =
                                "<entry>\n\t\t\t\t\t\t\t\t<key>" + String.valueOf(MsoUtils.xmlEscape(key)) + "_"
                                        + String.valueOf(MsoUtils.xmlEscape(networkKey))
                                        + "_v6_ips</key>\n\t\t\t\t\t\t\t\t<value>"
                                        + String.valueOf(MsoUtils.xmlEscape(ipV6AddressValues))
                                        + "</value>\n\t\t\t\t\t\t\t</entry>";
                        vmNetworks = sbVmNetworks.append(vmNetworksV6Xml).toString();
                    }
                }
                String vnfXml = "<entry>\n\t\t\t\t<key>" + String.valueOf(MsoUtils.xmlEscape(key))
                        + "_names</key>\n\t\t\t\t<value>" + String.valueOf(MsoUtils.xmlEscape(values))
                        + "</value>\n\t\t\t\t\t</entry>";
                vnfVMS = sb.append(vnfXml).toString();
            }
        }
        // SDNC Response Params
        String sdncResponseParams = "";
        String vnfParamsChildNodes = utils.getChildNodes(data, "vnf-parameters");
        if (vnfParamsChildNodes == null || vnfParamsChildNodes.length() < 1) {
            // No SDNC params
        } else {
            NodeList paramsList = responseXml.getElementsByTagNameNS("*", "vnf-parameters");
            for (int z = 0; z < paramsList.getLength(); z++) {
                Node node = paramsList.item(z);
                Element eElement = (Element) node;
                String vnfParameterName = utils.getElementText(eElement, "vnf-parameter-name");
                if (!RESOURCE_IDENTITIES.contains(vnfParameterName)) {
                    String vnfParameterValue = utils.getElementText(eElement, "vnf-parameter-value");
                    String paraEntry = "<entry>\n\t\t\t\t\t\t\t<key>"
                            + String.valueOf(MsoUtils.xmlEscape(vnfParameterName)) + "</key>\n\t\t\t\t\t\t\t<value>"
                            + String.valueOf(MsoUtils.xmlEscape(vnfParameterValue)) + "</value>\n\t\t\t\t\t\t</entry>";
                    sdncResponseParams = sb.append(paraEntry).toString();
                }
            }
        }


        String vfModuleParams = "\n\t\t" + String.valueOf(vnfInfo) + "\n\t\t" + String.valueOf(aZones) + "\n\t\t"
                + String.valueOf(vnfNetworkNetId) + "\n\t\t" + String.valueOf(vnfNetworkNetName) + "\n\t\t"
                + String.valueOf(vnfNetworkSubNetId) + "\n\t\t" + String.valueOf(vnfNetworkV6SubNetId) + "\n\t\t"
                + String.valueOf(vnfNetworkNetFqdn) + "\n\t\t" + String.valueOf(vnfNetworksSriovVlanFilters)
                + "\n        " + String.valueOf(vnfVMS) + "\n        " + String.valueOf(vnfVMSPositions) + "\n\t\t"
                + String.valueOf(vmNetworks) + "\n\t\t" + String.valueOf(vmNetworksPositions) + "\n\t\t"
                + String.valueOf(vmNetworksPositionsV6) + "\n\t\t" + String.valueOf(interfaceRoutePrefixes) + "\n\t\t"
                + String.valueOf(vnfParams) + "\n\t\t" + String.valueOf(sdncResponseParams);

        return vfModuleParams;

    }

}
