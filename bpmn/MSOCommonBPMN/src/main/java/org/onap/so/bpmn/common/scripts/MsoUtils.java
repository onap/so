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

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.XPathExpressionException;
import org.apache.commons.lang3.StringEscapeUtils;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

public class MsoUtils {
    private static final Logger logger = LoggerFactory.getLogger(MsoUtils.class);
    private static final Pattern CALLBACK_HOST = Pattern.compile("(http://)(.*)(:28080*)");

    public void initializeEndPoints(DelegateExecution execution) {
        execution.setVariable("AAIEndPoint", "http://localhost:28080/SoapUIMocks");
    }

    public String getNodeText(Object xmlInput, Object element) {
        Element match = xmlInput == null ? null : first(parse(xmlInput), element);
        return match == null ? null : text(match);
    }

    public List<String> getMultNodes(Object xmlInput, Object element) {
        if (xmlInput == null) {
            return null;
        }
        return descendants(parse(xmlInput), element).stream().map(MsoUtils::text).collect(Collectors.toList());
    }

    public List<Element> getElements(Object xmlInput, String element) {
        return descendants(parse(xmlInput), element);
    }

    public List<Element> getMultNodeObjects(Object xmlInput, Object element) {
        if (xmlInput == null) {
            return null;
        }
        // The XML-parser API matches lexical qualified names and leaves default-namespaced names distinct.
        return descendants(parse(xmlInput), null).stream()
                .filter(node -> (node.getNamespaceURI() == null || node.getPrefix() != null)
                        && Objects.equals(node.getTagName(), element))
                .collect(Collectors.toList());
    }

    public String getNodeXml(Object xmlInput, Object element) {
        return getNodeXml(xmlInput, element, true);
    }

    public String getNodeXml(Object xmlInput, Object element, Object includePreamble) {
        Element match = first(parse(xmlInput), element);
        if (match == null) {
            return "";
        }
        String serialized = serialize(match);
        if (includePreamble == null || Boolean.FALSE.equals(includePreamble) || "".equals(includePreamble)) {
            serialized = removeXmlPreamble(serialized);
        }
        return unescapeNodeContents(match, serialized);
    }

    public String unescapeNodeContents(Element node, String text) {
        return children(node).isEmpty() ? StringEscapeUtils.unescapeXml(text) : text;
    }

    public boolean nodeExists(Object xmlInput, Object element) {
        try {
            return first(parse(xmlInput), element) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public String nodeToString(Element node) {
        return formatXml(removeXmlPreamble(serialize(node, false)));
    }

    public Element getChildNode(Element parent, String name) {
        return getIdenticalChildren(parent, name).stream().findFirst().orElse(null);
    }

    public String getChildNodeText(Element parent, String name) {
        return children(parent).stream().filter(child -> name.equals(localName(child))).map(MsoUtils::text).findFirst()
                .orElse(null);
    }

    public List<Element> getIdenticalChildren(Element parent, String name) {
        return children(parent).stream().filter(child -> name.equals(child.getTagName())).collect(Collectors.toList());
    }

    public String getSubscriberName(Object xmlInput, Object element) {
        return getNodeText(xmlInput, element);
    }

    public String getTenantInformation(Object xmlInput, Object element) {
        return serialize(first(parse(xmlInput), "service-information"));
    }

    public String getServiceInstanceId(Object xmlInput, Object element) {
        return text(first(parse(xmlInput), element));
    }

    public String searchResourceLink(Object xmlInput, Object resourceType) {
        return descendants(parse(xmlInput), null).stream()
                .filter(e -> Objects.equals(getChildNodeText(e, "resource-type"), resourceType))
                .map(e -> emptyIfNull(getChildNodeText(e, "resource-link"))).findFirst().orElse(null);
    }

    public Element searchMetaData(Object xmlInput, Object name, Object value) {
        return searchMetaDataNode(parse(xmlInput), name, value);
    }

    public Element searchMetaDataNode(Object xml, Object name, Object value) {
        return descendants((Element) xml, null).stream()
                .filter(e -> Objects.equals(emptyIfNull(getChildNodeText(e, "metaname")), name)
                        && Objects.equals(emptyIfNull(getChildNodeText(e, "metaval")), value))
                .map(e -> e.getParentNode().getParentNode()).filter(Element.class::isInstance).map(Element.class::cast)
                .findFirst().orElse(null);
    }

    public String getMetaVal(Object node, Object name) {
        if (!(node instanceof Element)) {
            return null;
        }
        return descendants((Element) node, null).stream()
                .filter(e -> Objects.equals(emptyIfNull(getChildNodeText(e, "metaname")), name))
                .map(e -> emptyIfNull(getChildNodeText(e, "metaval"))).findFirst().orElse(null);
    }

    public String getHeaderNameValue(Object xmlInput, Object attribute) {
        if (xmlInput == null) {
            return null;
        }
        return descendants(parse(xmlInput), null).stream()
                .filter(e -> Objects.equals(e.getAttribute("name"), attribute)).map(e -> e.getAttribute("value"))
                .findFirst().orElse("");
    }

    public String getChildNodes(Object xmlInput, Object element) {
        Element match = first(parse(xmlInput), element);
        return match == null ? ""
                : children(match).stream().map(this::serialize).map(this::removeXmlPreamble)
                        .collect(Collectors.joining(System.lineSeparator()));
    }

    public static String xmlEscape(Object value) {
        return XmlTool.encode(value);
    }

    public String removeXmlPreamble(Object xml) {
        return xml == null ? null : XmlTool.removePreamble(xml).trim();
    }

    public String removeXmlNamespaces(Object xml) {
        return XmlTool.removeNamespaces(xml);
    }

    @Deprecated
    public String formatXML(Object xmlInput) {
        return xmlInput == null ? null : serialize(parse(xmlInput), false);
    }

    public String formatXml(Object xml) {
        try {
            return XmlTool.normalize(xml);
        } catch (IOException | TransformerException | ParserConfigurationException | SAXException
                | XPathExpressionException e) {
            throw new IllegalArgumentException("Unable to format XML", e);
        }
    }

    public List<String> getPBGFList(Object xmlInput) {
        return getPBGFList("false", xmlInput);
    }

    public List<String> getPBGFList(Object debugEnabled, Object xmlInput) {
        if (!nodeExists(xmlInput, "nbnc-response-information")) {
            return null;
        }
        Element root = first(parse(xmlInput), "nbnc-response-information");
        List<String> results = new ArrayList<>();
        for (Element vdc : children(root)) {
            if (!"virtual-datacenter-list".equals(vdc.getLocalName())) {
                continue;
            }
            Element routerList =
                    children(vdc).stream().filter(e -> "router-list".equals(e.getLocalName())).findFirst().orElse(null);
            if (routerList == null) {
                continue;
            }
            List<Element> physical = descendants(routerList, null).stream()
                    .filter(e -> emptyIfNull(getChildNodeText(e, "border-element-tangibility")).contains("PHYSICAL"))
                    .collect(Collectors.toList());
            Element first = physical.iterator().next();
            Element firstId = first(first, "border-element-id");
            for (Element additional : physical.subList(1, physical.size())) {
                firstId.setTextContent(
                        firstId.getTextContent() + " " + emptyIfNull(getChildNodeText(first, "border-element-type"))
                                + " and " + emptyIfNull(getChildNodeText(additional, "border-element-id")) + " "
                                + emptyIfNull(getChildNodeText(additional, "border-element-type")));
            }
            Element vlan = first(first, "vlan-id");
            if (vlan != null && vlan.getTextContent().contains(".")) {
                vlan.setTextContent(vlan.getTextContent().split("\\.", 2)[0]);
            }
            results.add(serialize(first));
        }
        return results;
    }

    static Element parse(Object xml) {
        if (!(xml instanceof CharSequence)) {
            throw new IllegalArgumentException("Expected XML text");
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setCoalescing(true);
            factory.setIgnoringComments(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml.toString())))
                    .getDocumentElement();
        } catch (IOException | ParserConfigurationException | SAXException e) {
            throw new IllegalArgumentException("Unable to parse XML", e);
        }
    }

    private static String localName(Element element) {
        return element.getLocalName() == null ? element.getTagName() : element.getLocalName();
    }

    private static Element first(Element root, Object name) {
        if (Objects.equals(root.getLocalName(), name)) {
            return root;
        }
        org.w3c.dom.NodeList matches = root.getElementsByTagNameNS("*", String.valueOf(name));
        return (Element) matches.item(0);
    }

    private static List<Element> descendants(Element root, Object name) {
        List<Element> matches = new ArrayList<>();
        if (name == null || Objects.equals(root.getLocalName(), name)) {
            matches.add(root);
        }
        org.w3c.dom.NodeList descendants = root.getElementsByTagNameNS("*", name == null ? "*" : name.toString());
        for (int i = 0; i < descendants.getLength(); i++) {
            matches.add((Element) descendants.item(i));
        }
        return matches;
    }

    static List<Element> children(Element parent) {
        List<Element> result = new ArrayList<>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element) {
                result.add((Element) node);
            }
        }
        return result;
    }

    static String text(Element element) {
        StringBuilder text = new StringBuilder();
        for (Node node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
            switch (node.getNodeType()) {
                case Node.ELEMENT_NODE:
                    text.append(text((Element) node));
                    break;
                case Node.TEXT_NODE:
                case Node.CDATA_SECTION_NODE:
                    if (!node.getNodeValue().trim().isEmpty()) {
                        text.append(node.getNodeValue());
                    }
                    break;
                default:
                    break;
            }
        }
        return text.toString();
    }

    private static String emptyIfNull(String text) {
        return text == null ? "" : text;
    }

    private String serialize(Element element) {
        return serialize(element, true);
    }

    private String serialize(Element element, boolean legacySlurperPrefixes) {
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            Transformer transform = factory.newTransformer();
            transform.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            transform.setOutputProperty(OutputKeys.INDENT, "yes");
            transform.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            StringWriter output = new StringWriter();
            Document fragment = element.getOwnerDocument().getImplementation().createDocument(null, null, null);
            Element copied = (Element) fragment.importNode(element, true);
            fragment.appendChild(copied);
            if (legacySlurperPrefixes) {
                Map<String, String> hints = new LinkedHashMap<>();
                collectNamespaceHints(element.getOwnerDocument().getDocumentElement(), hints);
                applyNamespacePrefixes(copied, Map.of(XMLConstants.XML_NS_PREFIX, XMLConstants.XML_NS_URI), hints);
            } else {
                preserveNodePrinterWhitespace(copied, 0);
            }
            transform.transform(new DOMSource(fragment), new StreamResult(output));
            return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + output;
        } catch (TransformerException e) {
            throw new IllegalArgumentException("Unable to serialize XML", e);
        }
    }

    private static void preserveNodePrinterWhitespace(Element element, int depth) {
        Document document = element.getOwnerDocument();
        List<Element> childElements = children(element);
        for (Node node = element.getFirstChild(); node != null;) {
            Node next = node.getNextSibling();
            if (node.getNodeType() == Node.PROCESSING_INSTRUCTION_NODE
                    || (node.getNodeType() == Node.TEXT_NODE && node.getNodeValue().trim().isEmpty())) {
                element.removeChild(node);
            }
            node = next;
        }
        if (childElements.isEmpty()) {
            return;
        }

        // Child elements are indented even inside mixed content; formatXML and cleanNode output depend on it.
        element.insertBefore(document.createTextNode("\n"), element.getFirstChild());
        for (Element child : childElements) {
            preserveNodePrinterWhitespace(child, depth + 1);
            element.insertBefore(document.createTextNode("  ".repeat(depth + 1)), child);
            element.insertBefore(document.createTextNode("\n"), child.getNextSibling());
        }
        element.appendChild(document.createTextNode("  ".repeat(depth)));
        element.normalize();
    }

    private static void collectNamespaceHints(Element element, Map<String, String> hints) {
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node attribute = attributes.item(i);
            if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attribute.getNamespaceURI())) {
                String prefix =
                        XMLConstants.XMLNS_ATTRIBUTE.equals(attribute.getNodeName()) ? "" : attribute.getLocalName();
                hints.put(prefix, attribute.getNodeValue());
            }
        }
        for (Element child : children(element)) {
            collectNamespaceHints(child, hints);
        }
    }

    private static void applyNamespacePrefixes(Element element, Map<String, String> inherited,
            Map<String, String> hints) {
        Map<String, String> bindings = new LinkedHashMap<>(inherited);
        NamedNodeMap attributes = element.getAttributes();
        List<Node> originalAttributes = new ArrayList<>();
        for (int i = 0; i < attributes.getLength(); i++) {
            originalAttributes.add(attributes.item(i));
        }
        for (Node attribute : originalAttributes) {
            if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attribute.getNamespaceURI())) {
                attributes.removeNamedItemNS(attribute.getNamespaceURI(), attribute.getLocalName());
            } else {
                applyNamespacePrefix(attribute, bindings, hints);
            }
        }
        applyNamespacePrefix(element, bindings, hints);
        for (Node child = element.getFirstChild(); child != null;) {
            Node next = child.getNextSibling();
            if (child instanceof Element) {
                applyNamespacePrefixes((Element) child, bindings, hints);
            } else if (child.getNodeType() == Node.PROCESSING_INSTRUCTION_NODE) {
                element.removeChild(child);
            }
            child = next;
        }
    }

    private static void applyNamespacePrefix(Node node, Map<String, String> bindings, Map<String, String> hints) {
        String namespace = node.getNamespaceURI();
        if (namespace == null || namespace.isEmpty()) {
            return;
        }
        // Reuse a prefix already in scope. This also preserves the legacy aliasing of attributes.
        boolean isElement = node instanceof Element;
        for (Map.Entry<String, String> binding : bindings.entrySet()) {
            if (namespace.equals(binding.getValue()) && (isElement || !binding.getKey().isEmpty())) {
                node.setPrefix(binding.getKey().isEmpty() ? null : binding.getKey());
                return;
            }
        }

        String prefix = node.getPrefix();
        if (isElement && prefix == null && bindings.containsKey("tag0") && namespace.equals(hints.get(""))) {
            // The final default namespace declaration can remain unprefixed under an already tagged namespace.
            bindings.put("", namespace);
            return;
        }
        if (prefix == null || !namespace.equals(hints.get(prefix))) {
            // Fragment consumers rely on tag0 for the first default namespace extracted from a payload.
            int index = 0;
            do {
                prefix = "tag" + index++;
            } while (bindings.containsKey(prefix));
        }
        node.setPrefix(prefix);
        bindings.put(prefix, namespace);
    }

    public String generateCurrentTimeInUtc() {
        return formatCurrentTime("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "UTC");
    }

    public String generateCurrentTimeInGMT() {
        return formatCurrentTime("E, d MMM yyyy h:m:s z", "GMT");
    }

    private static String formatCurrentTime(String format, String zone) {
        SimpleDateFormat dateFormat = new SimpleDateFormat(format);
        dateFormat.setTimeZone(TimeZone.getTimeZone(zone));
        return dateFormat.format(new Date());
    }

    public String getBasicAuth(Object auth, Object msoKey) {
        return auth == null || auth.toString().isEmpty() ? null
                : "Basic " + Base64.getEncoder().encodeToString(auth.toString().getBytes());
    }

    /** @deprecated Encryption has been retired. */
    @Deprecated
    public Object encrypt(Object plaintext, Object msoKey) {
        return plaintext;
    }

    /** @deprecated Encryption has been retired. */
    @Deprecated
    public Object decrypt(Object ciphertext, Object msoKey) {
        return ciphertext;
    }

    public String getQualifiedHostNameForCallback(String callbackUrl) {
        String host = System.getProperty("jboss.qualified.host.name");
        if (host == null || callbackUrl == null) {
            return callbackUrl;
        }
        return CALLBACK_HOST.matcher(callbackUrl)
                .replaceAll(match -> Matcher.quoteReplacement(match.group(1) + host + match.group(3)));
    }

    public String getElementText(Element element, String tagName) {
        Node match = element.getElementsByTagNameNS("*", tagName).item(0);
        return match == null ? "" : match.getTextContent();
    }

    public String getLowestUnusedIndex(String xml) {
        if (xml == null || xml.isEmpty()) {
            return "0";
        }
        List<String> indexes = getMultNodes(xml, "module-index");
        indexes.sort((left, right) -> Integer.compare(Integer.parseInt(left.trim()), Integer.parseInt(right.trim())));
        for (int i = 0; i < indexes.size(); i++) {
            if (Integer.parseInt(indexes.get(i)) != i) {
                return Integer.toString(i);
            }
        }
        return Integer.toString(indexes.size());
    }

    public String getRequestID() {
        String requestId = MDC.get("RequestId");
        if (requestId == null || requestId.isEmpty()) {
            requestId = UUID.randomUUID().toString();
            MDC.put("RequestId", requestId);
        }
        return requestId;
    }

    public boolean cleanNode(Element node) {
        NamedNodeMap attributes = node.getAttributes();
        for (int i = attributes.getLength() - 1; i >= 0; i--) {
            Node attribute = attributes.item(i);
            if (attribute.getNodeValue().isEmpty()) {
                attributes.removeNamedItem(attribute.getNodeName());
            }
        }
        for (Element child : children(node)) {
            if (!cleanNode(child)) {
                node.removeChild(child);
            }
        }
        return node.hasAttributes() || !children(node).isEmpty() || !text(node).isEmpty();
    }

    public String cleanNode(String xml) {
        Element root = parse(xml);
        cleanNode(root);
        return serialize(root, false);
    }

    public String buildElements(Object input, List<String> names, String parentName) {
        return wrap(parentName, input == null ? "" : selectedText(parse(input), names, false));
    }

    public String buildElementsUnbounded(Object input, List<String> names, String parentName) {
        return input == null ? "" : selectedGroups(parse(input), parentName, names);
    }

    public String buildL2HomingInformation(Object input) {
        return input == null ? ""
                : buildElements(input, List.of("evc-name", "topology", "preferred-aic-clli", "aic-version"),
                        "l2-homing-information");
    }

    public String buildInternetEvcAccessInformation(Object input) {
        return input == null ? ""
                : buildElements(input, List.of("internet-evc-speed-value", "internet-evc-speed-units", "ip-version"),
                        "internet-evc-access-information");
    }

    public String buildUcpeVmsServiceInformation(Object input) {
        if (input == null) {
            return "";
        }
        Element service = first(parse(input), "ucpe-vms-service-information");
        Element transport = first(service, "transport-service-information");
        return wrap("ucpe-vms-service-information",
                wrap("transport-service-information",
                        selectedText(transport, List.of("transport-service-type"), false) + selectedGroups(transport,
                                "access-circuit-info", List.of("access-circuit-id", "dual-mode")))
                        + wrap("ucpe-information",
                                selectedText(service,
                                        List.of("ucpe-host-name", "ucpe-activation-code",
                                                "out-of-band-management-modem"),
                                        false))
                        + wrap("vnf-list",
                                selectedGroups(service, "vnf-information",
                                        List.of("vnf-instance-id", "vnf-sequence-number", "vnf-type", "vnf-vendor",
                                                "vnf-model", "vnf-id", "prov-status", "operational-state",
                                                "orchestration-status", "equipment-role"))));
    }

    public String buildInternetServiceChangeDetails(Object input) {
        if (input == null) {
            return "";
        }
        String start = "";
        try {
            Element change = first(parse(input), "internet-service-change-details");
            start = "<tns:internet-service-change-details>";
            return start
                    + selectedText(change,
                            List.of("internet-evc-speed-value", "internet-evc-speed-units", "v4-vr-lan-address",
                                    "v4-vr-lan-prefix-length"),
                            false)
                    + publicPrefixes(change, "v4") + publicPrefixes(change, "v6")
                    + "</tns:internet-service-change-details>";
        } catch (RuntimeException e) {
            logger.debug("Unable to extract optional internet service change details", e);
            return start;
        }
    }

    public String buildVrLan(Object input) {
        if (input == null) {
            return "";
        }
        Element lan = first(parse(input), "vr-lan");
        Element nat = first(lan, "nat");
        Element routes = first(lan, "static-routes");
        String body = vrLanInterface(first(lan, "vr-lan-interface")) + dhcp(first(lan, "dhcp")) + pat(first(lan, "pat"))
                + nat(nat) + firewall(first(lan, "firewall-lite")) + staticRoutes(routes);
        return wrap("vr-lan", selectedText(lan, List.of("routing-protocol"), false) + wrap("vr-lan-interface", body));
    }

    public String buildVrLanInterfacePartial(Object input) {
        return input == null ? "" : vrLanInterface(parse(input));
    }

    private static String vrLanInterface(Element input) {
        return selectedText(input,
                List.of("vr-designation", "v4-vr-lan-prefix", "v4-vr-lan-address", "v4-vr-lan-prefix-length",
                        "v6-vr-lan-prefix", "v6-vr-lan-address", "v6-vr-lan-prefix-length", "v4-vce-loopback-address",
                        "v6-vce-wan-address"),
                false) + wrap("v4-public-lan-prefixes", publicPrefixes(input, "v4"))
                + wrap("v6-public-lan-prefixes", publicPrefixes(input, "v6"));
    }

    private static String publicPrefixes(Element input, String protocol) {
        return selectedGroups(input, "t-provided-" + protocol + "-lan-public-prefixes",
                List.of("request-index", protocol + "-next-hop-address", protocol + "-lan-public-prefix",
                        protocol + "-lan-public-prefix-length"));
    }

    public String buildDhcp(Object input) {
        return input == null ? "" : dhcp(parse(input));
    }

    private static String dhcp(Element input) {
        return wrap("dhcp", selectedText(input, List.of("v4-dhcp-server-enabled", "v6-dhcp-server-enabled"), false)
                + dhcpPools(input, "v4") + dhcpPools(input, "v6"));
    }

    private static String dhcpPools(Element input, String protocol) {
        String poolName = protocol + "-dhcp-pools";
        StringBuilder result = new StringBuilder(selectedText(input, List.of("use-" + protocol + "-default-pool",
                protocol + "-dhcp-default-pool-prefix", protocol + "-dhcp-default-pool-prefix-length"), false));
        String exclusions = "excluded-" + protocol + "-address";
        result.append(selectedGroups(input, "excluded-" + protocol + "-dhcp-addresses-from-default-pool",
                List.of(exclusions)));
        for (Element pool : descendants(input, poolName)) {
            result.append(wrap(poolName,
                    selectedText(pool, List.of(protocol + "-dhcp-pool-prefix", protocol + "-dhcp-pool-prefix-length"),
                            false) + selectedGroups(pool, "excluded-" + protocol + "-addresses", List.of(exclusions))
                            + selectedText(pool, List.of(protocol + "-dhcp-relay-gateway-address",
                                    protocol + "-dhcp-relay-next-hop-address"), false)));
        }
        return result.toString();
    }

    public String buildPat(Object input) {
        return input == null ? "" : pat(parse(input));
    }

    private static String pat(Element input) {
        return wrap("pat", selectedText(input,
                List.of("v4-pat-enabled", "use-v4-default-pool", "v4-pat-default-pool-prefix",
                        "v4-pat-default-pool-prefix-length"),
                false)
                + selectedGroups(input, "v4-pat-pools",
                        List.of("v4-pat-pool-prefix", "v4-pat-pool-prefix-length", "v4-pat-pool-next-hop-address")));
    }

    public String buildNat(Object input) {
        return input == null ? "" : nat(parse(input));
    }

    private static String nat(Element input) {
        return input == null ? ""
                : wrap("nat",
                        selectedText(input, List.of("v4-nat-enabled"), false)
                                + selectedGroups(input, "v4-nat-mapping-entries",
                                        List.of("v4-nat-internal", "v4-nat-next-hop-address", "v4-nat-external")));
    }

    public String buildFirewallLite(Object input) {
        return input == null ? "" : firewall(parse(input));
    }

    private static String firewall(Element input) {
        return wrap("firewall-lite",
                selectedText(input, List.of("stateful-firewall-lite-v4-enabled", "stateful-firewall-lite-v6-enabled"),
                        false) + firewallFilters(input, "v4") + firewallFilters(input, "v6"));
    }

    private static String firewallFilters(Element input, String protocol) {
        String filterName = protocol + "-firewall-packet-filters";
        StringBuilder result = new StringBuilder();
        for (Element filter : descendants(input, filterName)) {
            result.append(wrap(filterName,
                    selectedText(filter,
                            List.of(protocol + "-firewall-prefix", protocol + "-firewall-prefix-length",
                                    "allow-icmp-ping"),
                            false) + selectedGroups(filter, "udp-ports", List.of("port-number"))
                            + selectedGroups(filter, "tcp-ports", List.of("port-number"))));
        }
        return result.toString();
    }

    public String buildStaticRoutes(Object input) {
        return input == null ? "" : staticRoutes(parse(input));
    }

    private static String staticRoutes(Element input) {
        return input == null ? "" : wrap("static-routes", staticRoutes(input, "v4") + staticRoutes(input, "v6"));
    }

    private static String staticRoutes(Element input, String protocol) {
        return selectedGroups(input, protocol + "-static-routes", List.of(protocol + "-static-route-prefix",
                protocol + "-static-route-prefix-length", protocol + "-next-hop-address"));
    }

    private static String selectedText(Element input, List<String> names, boolean directChildren) {
        List<Element> candidates = directChildren ? children(input) : descendants(input, null);
        StringBuilder output = new StringBuilder();
        for (String name : names) {
            candidates.stream().filter(e -> name.equals(e.getLocalName())).findFirst()
                    .ifPresent(e -> output.append(wrap(name, text(e))));
        }
        return output.toString();
    }

    private static String selectedGroups(Element input, String parent, List<String> names) {
        return input == null ? ""
                : descendants(input, parent).stream().map(e -> wrap(parent, selectedText(e, names, true)))
                        .collect(Collectors.joining());
    }

    private static String wrap(String name, String content) {
        return name.isEmpty() ? content : "<tns2:" + name + ">" + content + "</tns2:" + name + ">";
    }
}
