/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================
 * Licensed under the Apache License, Version 2.0 (the "License")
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


import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.aai.domain.yang.RelatedToProperty;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.RelationshipData;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.domain.GroupResource;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.domain.ResourceType;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.onap.logging.filter.base.ONAPComponents;
import org.springframework.web.util.UriUtils;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import static org.apache.commons.lang3.StringUtils.isBlank;
import org.onap.so.client.restproperties.AAIPropertiesImpl;
import java.io.IOException;
import java.io.StringReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Prepares and deletes an E2E service instance and its related resources. */
public class DoDeleteE2EServiceInstance extends AbstractServiceTaskProcessor {

    private String prefix = "DDEESI_";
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

    private static final Logger logger = LoggerFactory.getLogger(DoDeleteE2EServiceInstance.class);


    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(" ***** preProcessRequest *****");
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
            String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
            if (serviceType == null) {
                execution.setVariable("serviceType", "");
            }

            // Generated in parent for AAI PUT
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            if (isBlank(serviceInstanceId)) {
                msg = "Input serviceInstanceId is null";
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            String sdncCallbackUrl = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (isBlank(sdncCallbackUrl)) {
                msg = "URN_mso_workflow_sdncadapter_callback is null";
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
            execution.setVariable("sdncCallbackUrl", sdncCallbackUrl);
            logger.info("SDNC Callback URL: " + sdncCallbackUrl);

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
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug("***** Exit preProcessRequest *****");
    }

    public void postProcessAAIGET(DelegateExecution execution) {
        logger.debug(" ***** postProcessAAIGET ***** ");
        String msg = "";

        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
            String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
            AAIResourcesClient resourceClient = new AAIResourcesClient();
            AAIResourceUri serviceInstanceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(serviceInstanceId));
            if (!resourceClient.exists(serviceInstanceUri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Service Instance was not found in aai");
            }
            AAIResultWrapper wrapper = resourceClient.get(serviceInstanceUri, NotFoundException.class);
            Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
            // found in AAI
            if (si.isPresent() && StringUtils.isNotEmpty(si.get().getServiceInstanceName())) {
                logger.debug("Found Service-instance in AAI");
                execution.setVariable("serviceInstanceName", si.get().getServiceInstanceName());
                // get model invariant id
                // Get Template uuid and version
                if ((null != si.get().getModelInvariantId()) && (null != si.get().getModelVersionId())) {
                    logger.debug("SI Data model-invariant-id and model-version-id exist");
                    // Set Original Template info
                    execution.setVariable("model-invariant-id-original", si.get().getModelInvariantId());
                    execution.setVariable("model-version-id-original", si.get().getModelVersionId());
                }
                if ((null != si.get().getRelationshipList())
                        && (null != si.get().getRelationshipList().getRelationship())) {
                    logger.debug("SI Data relationship-list exists");
                    List<Relationship> relationshipList = si.get().getRelationshipList().getRelationship();
                    JSONArray jArray = new JSONArray();
                    for (Relationship relationship : relationshipList) {
                        var jObj = getRelationShipData(relationship);
                        jArray.put(jObj);
                    }
                    execution.setVariable("serviceRelationShip", jArray.toString());
                }
            } else {
                msg = "Service-instance: " + serviceInstanceId + " NOT found in AAI.";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (NotFoundException e) {
            logger.debug("Service Instance does not exist AAI");
            exceptionUtil.buildAndThrowWorkflowException(execution, 404, "Service Instance was not found in aai");
        } catch (Exception ex) {
            msg = "Exception in DoDeleteE2EServiceInstance.postProcessAAIGET. " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(" *** Exit postProcessAAIGET *** ");
    }

    private JSONObject getRelationShipData(Relationship relationship) {
        JSONObject jObj = new JSONObject();
        var rt = relationship.getRelatedTo();
        var rl = relationship.getRelatedLink();
        logger.debug("ServiceInstance Related NS/Configuration :" + rl);
        List<RelationshipData> rl_datas = relationship.getRelationshipData();
        for (RelationshipData rl_data : rl_datas) {
            var eKey = rl_data.getRelationshipKey();
            var eValue = rl_data.getRelationshipValue();
            if ((rt.equals("service-instance") && eKey.equals("service-instance.service-instance-id"))
                    // for overlay/underlay
                    || (rt.equals("configuration") && eKey.equals("configuration.configuration-id"))) {
                jObj.put("resourceInstanceId", eValue);
            } else if (rt.equals("allotted-resource") && eKey.equals("allotted-resource.id")) {
                jObj.put("resourceInstanceId", eValue);
            }
            // for sp-partner and others
            else if (eKey.endsWith("-id")) {
                jObj.put("resourceInstanceId", eValue);
                String resourceName = rt + eValue;
                jObj.put("resourceType", resourceName);
            }
            jObj.put("resourceLinkUrl", rl);
        }
        List<RelatedToProperty> rl_props = relationship.getRelatedToProperty();
        for (RelatedToProperty rl_prop : rl_props) {
            var eKey = rl_prop.getPropertyKey();
            var eValue = rl_prop.getPropertyValue();
            if ((rt.equals("service-instance") && eKey.equals("service-instance.service-instance-name"))
                    // for overlay/underlay
                    || (rt.equals("configuration") && eKey.equals("configuration.configuration-type"))) {
                jObj.put("resourceType", eValue);
            }
        }
        logger.debug("Relationship related to Resource:" + jObj.toString());
        return jObj;
    }

    private Relationship getRelationShipFromNode(Element relationshipNode) {
        Relationship relationship = new Relationship();
        for (Element node : childElements(relationshipNode)) {
            switch (node.getLocalName()) {
                case "related-to":;
                    relationship.setRelatedTo(node.getTextContent());
                    break;
                case "related-link":;
                    relationship.setRelatedLink(node.getTextContent());
                    break;
                case "relationship-label":;
                    relationship.setRelationshipLabel(node.getTextContent());
                    break;
                case "relationship-data":;
                    RelationshipData relationshipData = new RelationshipData();
                    for (Element data : childElements(node)) {
                        if ("relationship-key".equals(data.getLocalName())) {
                            relationshipData.setRelationshipKey(data.getTextContent());
                        } else if ("relationship-value".equals(data.getLocalName())) {
                            relationshipData.setRelationshipValue(data.getTextContent());
                        }
                    }
                    relationship.getRelationshipData().add(relationshipData);
                    break;
                case "related-to-property":;
                    RelatedToProperty property = new RelatedToProperty();
                    for (Element data : childElements(node)) {
                        if ("property-key".equals(data.getLocalName())) {
                            property.setPropertyKey(data.getTextContent());
                        } else if ("property-value".equals(data.getLocalName())) {
                            property.setPropertyValue(data.getTextContent());
                        }
                    }
                    relationship.getRelatedToProperty().add(property);
                    break;
                default:;
                    break;
            }
        }
        return relationship;
    }

    private static List<Element> childElements(Element element) {
        List<Element> children = new ArrayList<>();
        for (Node node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element) {
                children.add((Element) node);
            }
        }
        return children;
    }

    public void getCurrentNS(DelegateExecution execution) {
        logger.info("======== Start getCurrentNS Process ======== ");

        int currentIndex = ((Number) execution.getVariable("currentNSIndex")).intValue();
        List<?> nsSequence = (List<?>) execution.getVariable("nsSequence");
        String nsResourceType = Objects.toString(nsSequence.get(currentIndex), null);

        // GET AAI by Name, not ID, for process convenient
        execution.setVariable("GENGS_type", "service-instance");
        execution.setVariable("GENGS_serviceInstanceId", "");
        execution.setVariable("GENGS_serviceInstanceName", nsResourceType);

        logger.debug("======== COMPLETED getCurrentNS Process ======== ");
    }

    public void prepareDecomposeService(DelegateExecution execution) {
        try {
            logger.debug(" ***** Inside prepareDecomposeService of create generic e2e service ***** ");
            String modelInvariantUuid = Objects.toString(execution.getVariable("model-invariant-id-original"), null);
            String modelVersionId = Objects.toString(execution.getVariable("model-version-id-original"), null);

            String serviceModelInfo = """
                    {
                    "modelInvariantUuid":"%s",
                    "modelUuid":"%s",
                    "modelVersion":""
                     }
                    """.formatted(modelInvariantUuid, modelVersionId).stripTrailing();
            execution.setVariable("serviceModelInfo", serviceModelInfo);

            logger.debug(" ***** Completed prepareDecomposeService of  create generic e2e service ***** ");
        } catch (Exception ex) {
            // try error in method block
            String exceptionMessage = "Bpmn error encountered in  create generic e2e service flow. Unexpected Error from method prepareDecomposeService() - " + ex.getMessage();
            logger.error(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);
        }
    }

    private void generateRelatedResourceInfo(String response, JSONObject object, boolean processRelationship)
            throws ParserConfigurationException, SAXException, IOException {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Element root =
                factory.newDocumentBuilder().parse(new InputSource(new StringReader(response))).getDocumentElement();
        for (Element node : childElements(root)) {
            String key = node.getLocalName();
            if ("relationship-list".equals(key) && processRelationship) {
                JSONArray relationships = new JSONArray();
                for (Element entry : childElements(node)) {
                    relationships.put(getRelationShipData(getRelationShipFromNode(entry)));
                }
                object.put(key, relationships);
            } else {
                object.put(key, node.getTextContent());
            }
        }
    }

    private JSONObject getRelatedResourceInAAI(DelegateExecution execution, JSONObject jObj,
            boolean processRelationship) throws ParserConfigurationException, SAXException, IOException {
        logger.debug(" ***** Started getRelatedResourceInAAI *****");

        String aai_endpoint = UrnPropertiesReader.getVariable("aai.endpoint", execution);
        String urlLink = Objects.toString(jObj.get("resourceLinkUrl"), null);
        String serviceAaiPath = aai_endpoint + urlLink;

        URL url = new URL(serviceAaiPath);
        HttpClient client = new HttpClientFactory().newXmlClient(url, ONAPComponents.AAI);
        client.addBasicAuthHeader(new AAIPropertiesImpl().getAuth(), null);
        client.addAdditionalHeader("X-FromAppId", "MSO");
        client.addAdditionalHeader("X-TransactionId", Objects.toString(utils.getRequestID(), null));
        client.setAcceptType(MediaType.APPLICATION_XML);

        Response response = client.get();
        int responseCode = response.getStatus();
        execution.setVariable(prefix + "GeRelatedResourceResponseCode", responseCode);
        logger.debug("  Get RelatedResource code is: " + responseCode);

        String aaiResponse = response.readEntity(String.class);
        execution.setVariable(prefix + "GetRelatedResourceResponse", aaiResponse);

        // Process Response
        if (responseCode == 200 || responseCode == 201 || responseCode == 202)
        // 200 OK 201 CREATED 202 ACCEPTED
        {
            logger.debug("GET RelatedResource Received a Good Response");
            execution.setVariable(prefix + "SuccessIndicator", true);
            execution.setVariable(prefix + "FoundIndicator", true);

            generateRelatedResourceInfo(aaiResponse, jObj, processRelationship);

            // get model-invariant-uuid and model-uuid
            String modelInvariantId = "";
            String modelUuid = "";
            String modelCustomizationId = "";
            if (jObj.has("model-invariant-id")) {
                modelInvariantId = Objects.toString(jObj.get("model-invariant-id"), null);
                modelUuid = Objects.toString(jObj.get("model-version-id"), null);
                if (jObj.has("model-customization-id")) {
                    modelCustomizationId = Objects.toString(jObj.get("model-customization-id"), null);
                } else {
                    logger.info("resource customization id is not found for :" + url);
                }
            }

            jObj.put("modelInvariantId", modelInvariantId);
            jObj.put("modelVersionId", modelUuid);
            jObj.put("modelCustomizationId", modelCustomizationId);
            logger.info("resource detail from AAI:" + jObj);
        } else {
            String exceptionMessage =
                    "Get RelatedResource Received a Bad Response Code. Response Code is: " + responseCode;
            logger.error(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);
        }

        logger.debug(" ***** Exit getRelatedResourceInAAI *****");
        return jObj;
    }

    public void postDecomposeService(DelegateExecution execution) {
        logger.debug(" ***** Inside postDecomposeService() of  delete generic e2e service flow ***** ");
        try {
            ServiceDecomposition serviceDecomposition =
                    (ServiceDecomposition) execution.getVariable("serviceDecomposition");

            // service model info
            execution.setVariable("serviceModelInfo", serviceDecomposition.getModelInfo());

            List<Resource> deleteResourceList = serviceDecomposition.getServiceResources();
            List<ImmutablePair<Resource, List<Resource>>> deleteRealResourceList =
                    new ArrayList<ImmutablePair<Resource, List<Resource>>>();
            if (serviceDecomposition.getServiceType().equals("MDONS_OTN")) {
                for (Resource resource : deleteResourceList) {
                    String serviceName = Objects.toString(execution.getVariable("serviceInstanceName"), null);
                    String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
                    resource.setResourceId(serviceInstanceId);
                    resource.setResourceInstanceName(serviceName);
                    var delMap = new ImmutablePair<Resource, List<Resource>>(resource, null);
                    deleteRealResourceList.add(delMap);
                }
            } else {
                String serviceRelationShip = Objects.toString(execution.getVariable("serviceRelationShip"), null);
                if (serviceRelationShip != null) {
                    JSONArray relationships = new JSONArray(serviceRelationShip);
                    for (int i = 0; i < relationships.length(); i++) {
                        JSONObject obj = getRelatedResourceInAAI(execution, relationships.getJSONObject(i), true);
                        for (Resource resource : deleteResourceList) {

                            boolean matches = processMatchingResource(resource, obj);
                            if ((matches) && resource.getResourceType().equals(ResourceType.VNF)) {
                                List<Resource> delGroupList = new ArrayList<Resource>();
                                JSONArray vfRelationship = obj.getJSONArray("relationship-list");
                                for (int idx = 0; idx < vfRelationship.length(); idx++) {
                                    JSONObject vfItem = vfRelationship.getJSONObject(idx);
                                    JSONObject groupObject = getRelatedResourceInAAI(execution, vfItem, false);
                                    List<GroupResource> groups = ((VnfResource) resource).getGroups();
                                    for (GroupResource group : groups) {
                                        if (processMatchingResource(group, groupObject)) {
                                            delGroupList.add(group);
                                        }
                                    }
                                }
                                var delMap = new ImmutablePair<Resource, List<Resource>>(resource, delGroupList);

                                deleteRealResourceList.add(delMap);
                            }
                        }
                    }
                }
            }

            // only delete real existing resources
            execution.setVariable("deleteResourceList", deleteRealResourceList);

            boolean isDeleteResourceListValid = false;
            if (deleteRealResourceList.size() > 0) {
                isDeleteResourceListValid = true;
            }
            execution.setVariable("isDeleteResourceListValid", isDeleteResourceListValid);

            logger.debug("delete resource list : " + deleteRealResourceList);
        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in  create generic e2e service flow. processDecomposition() - "
                            + ex.getMessage();
            logger.error(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);
        }
        logger.debug(" ***** exit postDecomposeService() of  delete generic e2e service flow ***** ");
    }

    private boolean processMatchingResource(Resource resource, JSONObject obj) {
        boolean matches = false;
        String modelName = resource.getModelInfo().getModelName();

        String modelCustomizationUuid = resource.getModelInfo().getModelCustomizationUuid();
        String modelUuid = resource.getModelInfo().getModelUuid();
        if (StringUtils.containsIgnoreCase(Objects.toString(obj.get("resourceType"), null), modelName)) {
            resource.setResourceId(Objects.toString(obj.get("resourceInstanceId"), null));
            // deleteRealResourceList.add(resource)
            matches = true;
        } else if (modelCustomizationUuid.equals(obj.get("modelCustomizationId"))
                || modelUuid.equals(obj.get("model-version-id"))) {
            resource.setResourceId(Objects.toString(obj.get("resourceInstanceId"), null));
            resource.setResourceInstanceName(Objects.toString(obj.get("resourceType"), null));
            // deleteRealResourceList.add(resource)
            matches = true;
        }
        return matches;
    }

    public void preInitResourcesOperStatus(DelegateExecution execution) {
        logger.debug(" ======== STARTED preInitResourcesOperStatus Process ======== ");
        try {
            String serviceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            String operationId = Objects.toString(execution.getVariable("operationId"), null);
            String operationType = Objects.toString(execution.getVariable("operationType"), null);
            String resourceTemplateUUIDs = "";
            logger.debug("Generated new operation for Service Instance serviceId:" + serviceId + " operationId:" + operationId + " operationType:" + operationType);
            serviceId = UriUtils.encode(serviceId,"UTF-8");
            execution.setVariable("serviceInstanceId", serviceId);
            execution.setVariable("operationId", operationId);
            execution.setVariable("operationType", operationType);
            List<?> deleteResourceList = (List<?>) execution.getVariable("deleteResourceList");

            String serviceRelationShip = Objects.toString(execution.getVariable("serviceRelationShip"), null);
            for (Object entry : deleteResourceList) {
                Resource resource = (Resource) ((ImmutablePair<?, ?>) entry).getKey();
                resourceTemplateUUIDs = resourceTemplateUUIDs + resource.getModelInfo().getModelCustomizationUuid() + ":";
            }

            String dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
            execution.setVariable("URN_mso_adapters_openecomp_db_endpoint", dbAdapterEndpoint);

            String payload =
                    """
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                            xmlns:ns="http://org.onap.so/requestsdb">
                            <soapenv:Header/>
                            <soapenv:Body>
                                <ns:initResourceOperationStatus xmlns:ns="http://org.onap.so/requestsdb">
                                <serviceId>%s</serviceId>
                                <operationId>%s</operationId>
                                <operationType>%s</operationType>
                                <resourceTemplateUUIDs>%s</resourceTemplateUUIDs>
                            </ns:initResourceOperationStatus>
                        </soapenv:Body>
                    </soapenv:Envelope>
                    """.formatted(MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(operationId), MsoUtils.xmlEscape(operationType), MsoUtils.xmlEscape(resourceTemplateUUIDs)).stripTrailing();

            payload = utils.formatXml(payload);
            execution.setVariable("CVFMI_initResOperStatusRequest", payload);
            logger.debug("Outgoing initResourceOperationStatus: \n" + payload);
            logger.debug("CreateVfModuleInfra Outgoing initResourceOperationStatus Request: " + payload);

        } catch (Exception e) {
            logger.debug("Exception Occured Processing preInitResourcesOperStatus. Exception is:\n" + e);
            execution.setVariable("CVFMI_ErrorResponse", "Error Occurred during preInitResourcesOperStatus Method:\n" + e.getMessage());
        }
        logger.debug("======== COMPLETED preInitResourcesOperStatus Process ======== ");
    }

    public void prepareUpdateServiceOperationStatus(DelegateExecution execution) {
        logger.debug(" ======== STARTED prepareUpdateServiceOperationStatus Process ======== ");
        try {
            String serviceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            String operationId = Objects.toString(execution.getVariable("operationId"), null);
            String userId = "";
            String result = Objects.toString(execution.getVariable("result"), null);
            String progress = Objects.toString(execution.getVariable("progress"), null);
            String reason = "";
            String operationContent = Objects.toString(execution.getVariable("operationContent"), null);

            serviceId = UriUtils.encode(serviceId,"UTF-8");

            String dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
            execution.setVariable("CVFMI_dbAdapterEndpoint", dbAdapterEndpoint);
            logger.debug("DB Adapter Endpoint is: " + dbAdapterEndpoint);

            String payload =
                    """
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                            xmlns:ns="http://org.onap.so/requestsdb">
                            <soapenv:Header/>
                            <soapenv:Body>
                                <ns:updateServiceOperationStatus xmlns:ns="http://org.onap.so/requestsdb">
                                <serviceId>%s</serviceId>
                                <operationId>%s</operationId>
                                <operationType>DELETE</operationType>
                                <userId>%s</userId>
                                <result>%s</result>
                                <operationContent>%s</operationContent>
                                <progress>%s</progress>
                                <reason>%s</reason>
                            </ns:updateServiceOperationStatus>
                        </soapenv:Body>
                    </soapenv:Envelope>
                    """.formatted(MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(operationId), MsoUtils.xmlEscape(userId), MsoUtils.xmlEscape(result), MsoUtils.xmlEscape(operationContent), MsoUtils.xmlEscape(progress), MsoUtils.xmlEscape(reason)).stripTrailing();

            payload = utils.formatXml(payload);
            execution.setVariable("CVFMI_updateServiceOperStatusRequest", payload);
            logger.debug("Outgoing updateServiceOperStatusRequest: \n" + payload);

        } catch (Exception e) {
            logger.error("Exception Occured Processing prepareUpdateServiceOperationStatus. Exception is:\n" + e);
            execution.setVariable("CVFMI_ErrorResponse", "Error Occurred during prepareUpdateServiceOperationStatus Method:\n" + e.getMessage());
        }
        logger.debug("======== COMPLETED prepareUpdateServiceOperationStatus Process ======== ");
    }

    /**
     * post config request.
     */
    public void postConfigRequest(Object execution) {
        // to do
    }

    /**
     * Deletes the service instance in aai
     */
    public void deleteServiceInstance(DelegateExecution execution) {
        logger.trace("Entered deleteServiceInstance");
        try {
            String globalCustId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
            String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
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


    public static class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static class PostProcessAAIGET implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteE2EServiceInstance().postProcessAAIGET(execution);
        }
    }

    public static class DeleteServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteE2EServiceInstance().deleteServiceInstance(execution);
        }
    }

    public static class PreInitResourcesOperStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteE2EServiceInstance().preInitResourcesOperStatus(execution);
        }
    }

    public static class PrepareDecomposeService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteE2EServiceInstance().prepareDecomposeService(execution);
        }
    }

    public static class PostDecomposeService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteE2EServiceInstance().postDecomposeService(execution);
        }
    }

    public static class PrepareUpdateServiceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteE2EServiceInstance().prepareUpdateServiceOperationStatus(execution);
        }
    }

}
