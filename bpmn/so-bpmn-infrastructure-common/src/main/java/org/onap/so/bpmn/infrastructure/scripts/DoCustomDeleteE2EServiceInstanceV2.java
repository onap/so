/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * Copyright (C) 2017 Huawei Technologies Co., Ltd. All rights reserved.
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

import static org.apache.commons.lang3.StringUtils.containsIgnoreCase;
import static org.apache.commons.lang3.StringUtils.isBlank;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.UriBuilder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

public class DoCustomDeleteE2EServiceInstanceV2 extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCustomDeleteE2EServiceInstanceV2.class);
    private static final Path RESOURCE_CONFIG = Path.of("/etc/mso/config.d/reources.json");
    private static final String DEFAULT_DELETE_ORDER = """
            [
              {"resourceType":"GRE_SAR"},
              {"resourceType":"VPN_SAR"},
              {"resourceType":"APN_AAR"},
              {"resourceType":"GRE_AAR"},
              {"resourceType":"Overlay"},
              {"resourceType":"Underlay"},
              {"resourceType":"vIMS"},
              {"resourceType":"vCPE"},
              {"resourceType":"vFW"},
              {"resourceType":"vEPC"}
            ]
            """.trim();

    private String prefix = "DDELSI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    public void preProcessRequest(DelegateExecution execution) {
        try {
            execution.getVariable("msoRequestId");
            execution.setVariable("prefix", prefix);
            for (String variable : List.of("globalSubscriberId", "serviceType")) {
                if (execution.getVariable(variable) == null) {
                    execution.setVariable(variable, "");
                }
            }
            if (isBlank((String) execution.getVariable("serviceInstanceId"))) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input serviceInstanceId is null");
            }
            String callbackUrl = (String) execution.getVariable("URN_mso_workflow_sdncadapter_callback");
            if (isBlank(callbackUrl)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "URN_mso_workflow_sdncadapter_callback is null");
            }
            execution.setVariable("sdncCallbackUrl", callbackUrl);
            Map<?, ?> parameters = (Map<?, ?>) execution.getVariable("serviceInputParams");
            execution.setVariable("siParamsXml", serviceParameters(parameters));
            execution.setVariable("operationStatus", "Waiting delete resource...");
            execution.setVariable("progress", "0");
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "Exception in preProcessRequest ", error);
        }
    }

    private static String serviceParameters(Map<?, ?> parameters) {
        if (parameters == null) {
            return "";
        }

        StringBuilder xml = new StringBuilder("<service-input-parameters>");
        for (Map.Entry<?, ?> entry : parameters.entrySet()) {
            String paramName = Objects.toString(entry.getKey(), null);
            String paramValue = Objects.toString(entry.getValue(), null);
            xml.append("""
                    \t<param>
                    \t\t\t\t\t\t\t<name>%s</name>
                    \t\t\t\t\t\t\t<value>%s</value>
                    \t\t\t\t\t\t\t</param>
                    \t\t\t\t\t\t\t
                    """.formatted(MsoUtils.xmlEscape(paramName), MsoUtils.xmlEscape(paramValue)).replaceFirst("\\n\\z", ""));
        }
        return xml.append("</service-input-parameters>").toString();
    }

    public void getServiceInstance(DelegateExecution execution) {
        try {
            String id = (String) execution.getVariable("serviceInstanceId");
            String subscriber = (String) execution.getVariable("globalSubscriberId");
            String serviceType = (String) execution.getVariable("serviceType");
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(subscriber)
                    .serviceSubscription(serviceType).serviceInstance(id));
            String response = new AAIResourcesClient().get(uri, NotFoundException.class).getJson();
            execution.setVariable("serviceInstance", response);
        } catch (BpmnError error) {
            throw error;
        } catch (NotFoundException error) {
            logger.info("SI not found in aai. Silent Success ");
        } catch (Exception error) {
            fail(execution, "Internal Error in getServiceInstance: ", error);
        }
    }

    private void loadResourcesProperties(DelegateExecution execution) {
        execution.getVariable("isDebugEnabled");
        try {
            String configured = Files.readString(RESOURCE_CONFIG, Charset.defaultCharset());
            String properties = JsonUtils.prettyJson(configured);
            execution.setVariable("createResourceSort", JsonUtils.getJsonValue(properties, "CreateResourceSort"));
            execution.setVariable("deleteResourceSort", JsonUtils.getJsonValue(properties, "DeleteResourceSort"));
            execution.setVariable("resourceControllerType",
                    JsonUtils.getJsonValue(properties, "ResourceControllerType"));
        } catch (Exception error) {
            fail(execution, methodError("loadResourcesProperties", execution), error);
        }
    }

    private void sortDeleteResource(DelegateExecution execution) {
        execution.getVariable("isDebugEnabled");
        try {
            loadResourcesProperties(execution);
            String order = (String) execution.getVariable("deleteResourceSort");
            if (isBlank(order)) {
                order = DEFAULT_DELETE_ORDER;
            }
            JSONArray sorted = new JSONArray();
            for (String orderedType : jsonUtil.StringArrayToList(null, order)) {
                String wanted = JsonUtils.getJsonValue(orderedType, "resourceType");
                List<?> available = (List<?>) execution.getVariable(prefix + "resourceList");
                for (Object value : available) {
                    String resource = (String) value;
                    String type = JsonUtils.getJsonValue(resource, "resourceType");
                    if (containsIgnoreCase(type, wanted)) {
                        sorted.put(new JSONObject(resource));
                    }
                }
            }
            execution.setVariable(prefix + "resourceList", jsonUtil.StringArrayToList(null, sorted.toString()));
        } catch (Exception error) {
            fail(execution, methodError("sortDeleteResource", execution), error);
        }
    }

    public void prepareServiceDeleteResource(DelegateExecution execution) {
        try {
            execution.getVariable("serviceInstanceId");
            execution.setVariable(prefix + "resourceList", "");
            execution.setVariable(prefix + "resourceCount", 0);
            execution.setVariable(prefix + "nextResource", 0);
            execution.setVariable(prefix + "resourceFinish", true);

            String record = (String) execution.getVariable("serviceInstance");
            execution.setVariable("serviceInstanceName",
                    JsonUtils.getJsonValue(record, "service-instance.service-instance-name"));
            execution.setVariable("serviceType", JsonUtils.getJsonValue(record, "service-instance.service-type"));
            String relationships = JsonUtils.getJsonValue(record, "service-instance.relationship-list");
            if (isBlank(relationships)) {
                return;
            }

            JSONArray resources = new JSONArray();
            JSONArray services = new JSONArray();
            JSONArray networks = new JSONArray();
            JSONArray allottedResources = new JSONArray();
            String relationship = JsonUtils.getJsonValue(relationships, "relationship");
            if (!isBlank(relationship)) {
                for (String relation : jsonUtil.StringArrayToList(null, relationshipArray(relationship).toString())) {
                    String relatedTo = JsonUtils.getJsonValue(relation, "related-to");
                    if ("allotted-resource".equalsIgnoreCase(relatedTo)) {
                        String link = JsonUtils.getJsonValue(relation, "related-link");
                        getAaiAr(link).ifPresent(resource -> {
                            JSONObject json = new JSONObject().put("resourceType", resource.getType())
                                    .put("resourceInstanceId", resource.getId()).put("resourceRole", resource.getRole())
                                    .put("resourceVersion", resource.getResourceVersion());
                            resources.put(json);
                            allottedResources.put(json);
                        });
                    } else if ("service-instance".equalsIgnoreCase(relatedTo)) {
                        JSONObject resource = readRelatedResource(relation, true);
                        resources.put(resource);
                        services.put(resource);
                    } else if ("configuration".equalsIgnoreCase(relatedTo)) {
                        JSONObject resource = readRelatedResource(relation, false);
                        resources.put(resource);
                        networks.put(resource);
                    }
                }
            }

            execution.setVariable("serviceRelationShip", resources.toString());
            String allResources = (String) execution.getVariable("serviceRelationShip");
            if (!isBlank(allResources)) {
                List<String> list = jsonUtil.StringArrayToList(null, allResources);
                execution.setVariable(prefix + "resourceList", list);
                execution.setVariable(prefix + "resourceCount", list.size());
                execution.setVariable(prefix + "nextResource", 0);
                sortDeleteResource(execution);
                execution.setVariable(prefix + "resourceFinish", list.isEmpty());
            }
            storeResourceList(execution, "serviceResources", services, "serviceResourceList", "serviceResourceCount",
                    "nextServiceResource");
            storeResourceList(execution, "allottedResources", allottedResources, "allottedResourcesList",
                    "allottedResourcesListCount", "nextAllottedResourcesList");
            storeResourceList(execution, "networkResources", networks, "networkResourcesList",
                    "networkResourcesListCount", "nextNetworkResourcesList");
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution,
                    "Bpmn error encountered in DeleteMobileAPNCustService flow. prepareServiceDeleteResource() - ",
                    error);
        }
    }

    private static JSONArray relationshipArray(String relationship) {
        if (relationship.startsWith("{") && relationship.endsWith("}")) {
            return new JSONArray().put(new JSONObject(relationship));
        }
        if (relationship.startsWith("[") && relationship.endsWith("]")) {
            return new JSONArray(relationship);
        }
        return new JSONArray();
    }

    private Optional<AllottedResource> getAaiAr(String link) {
        AAIResourceUri uri =
                AAIUriFactory.createResourceFromExistingURI(Types.ALLOTTED_RESOURCE, UriBuilder.fromPath(link).build());
        return getAAIClient().get(AllottedResource.class, uri);
    }

    private JSONObject readRelatedResource(String relation, boolean service) {
        JSONObject resource = new JSONObject();
        String idKey = service ? "service-instance.service-instance-id" : "configuration.configuration-id";
        String data = JsonUtils.getJsonValue(relation, "relationship-data");
        for (String entry : jsonUtil.StringArrayToList(null, data)) {
            String key = JsonUtils.getJsonValue(entry, "relationship-key");
            String value = JsonUtils.getJsonValue(entry, "relationship-value");
            if (idKey.equals(key)) {
                resource.put("resourceInstanceId", value);
            }
            if (service && "service-subscription.service-type".equals(key)) {
                resource.put("resourceType", value);
            }
        }
        String properties = JsonUtils.getJsonValue(relation, "related-to-property");
        String propertyKey = JsonUtils.getJsonValue(properties, "property-key");
        String expectedKey = service ? "service-instance.service-instance-name" : "configuration.configuration-type";
        if (expectedKey.equals(propertyKey)) {
            resource.put(service ? "resourceName" : "resourceType",
                    JsonUtils.getJsonValue(properties, "property-value"));
        }
        return resource;
    }

    private void storeResourceList(DelegateExecution execution, String variable, JSONArray resources, String listKey,
            String countKey, String indexKey) {
        execution.setVariable(variable, resources.toString());
        String current = (String) execution.getVariable(variable);
        if (!isBlank(current)) {
            List<String> list = jsonUtil.StringArrayToList(null, current);
            execution.setVariable(prefix + listKey, list);
            execution.setVariable(prefix + countKey, list.size());
            execution.setVariable(prefix + indexKey, 0);
        }
    }

    public void preProcessDecomposeNextResource(DelegateExecution execution) {
        int position = ((Number) execution.getVariable(prefix + "nextServiceResource")).intValue();
        List<?> resources = (List<?>) execution.getVariable(prefix + "serviceResourceList");
        String resource = (String) resources.get(position);
        execution.setVariable(prefix + "serviceResource", resource);

        String id = JsonUtils.getJsonValue(resource, "resourceInstanceId");
        execution.setVariable("resourceType", JsonUtils.getJsonValue(resource, "resourceType"));
        execution.setVariable("resourceInstanceId", id);
        execution.setVariable("resourceRole", JsonUtils.getJsonValue(resource, "resourceRole"));
        execution.setVariable("resourceVersion", JsonUtils.getJsonValue(resource, "resourceVersion"));
        String name = JsonUtils.getJsonValue(resource, "resourceName");
        if (isBlank(name)) {
            name = id;
        }
        execution.setVariable(prefix + "resourceName", name);
        execution.setVariable(prefix + "nextServiceResource", position + 1);
        int count = ((Number) execution.getVariable(prefix + "serviceResourceCount")).intValue();
        setProgress(execution, position, count, name);
    }

    public void postProcessDecomposeNextResource(DelegateExecution execution) {
        String name = (String) execution.getVariable(prefix + "resourceName");
        int position = ((Number) execution.getVariable(prefix + "nextServiceResource")).intValue();
        int count = ((Number) execution.getVariable(prefix + "serviceResourceCount")).intValue();
        execution.setVariable(prefix + "resourceFinish", position >= count);
        setProgress(execution, position, count, name);
    }

    private static void setProgress(DelegateExecution execution, int position, int count, String name) {
        if (count > 0) {
            execution.setVariable("progress", Integer.toString(position * 100 / count));
        }
        execution.setVariable("operationStatus", name);
    }

    public void postOtherControllerType(DelegateExecution execution) {
        execution.getVariable("isDebugEnabled");
        logger.debug("Resource name: {} resource Type: {} controller Type: {} can not be processed in the workflow",
                execution.getVariable(prefix + "resourceName"), execution.getVariable(prefix + "resourceType"),
                execution.getVariable("controllerType"));
    }

    public void preSDNCResourceDelete(Object execution, Object resourceName) {
        preSDNCResourceDelete((DelegateExecution) execution, Objects.toString(resourceName, null));
    }

    public void preSDNCResourceDelete(DelegateExecution execution, String resourceName) {
        String networks = (String) execution.getVariable("networkResources");
        execution.setVariable("foundResource", false);
        if (networks == null || "null".equals(networks.trim())) {
            return;
        }

        JSONArray resources = new JSONArray(networks);
        for (int index = 0; index < resources.length(); index++) {
            JSONObject resource = resources.getJSONObject(index);
            if (containsIgnoreCase(resource.optString("resourceType", null), resourceName)) {
                String id = resource.optString("resourceInstanceId", null);
                execution.setVariable("resourceTemplateId", id);
                execution.setVariable("resourceInstanceId", id);
                execution.setVariable("resourceType", resourceName);
                execution.setVariable("foundResource", true);
            }
        }
    }

    public void preProcessSDNCDelete(DelegateExecution execution) {
        try {
            Object serviceInstanceId = execution.getVariable("serviceInstanceId");
            String serviceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), "");
            Object callbackURL = execution.getVariable("sdncCallbackUrl");
            Object requestId = execution.getVariable("msoRequestId");
            String serviceId = Objects.toString(execution.getVariable("productFamilyId"), "");
            Object subscriptionServiceType = execution.getVariable("subscriptionServiceType");
            Object globalSubscriberId = execution.getVariable("globalSubscriberId");
            String modelInfo = (String) execution.getVariable("serviceModelInfo");
            String modelInvariantUuid = modelProperty(modelInfo, "modelInvariantUuid");
            String modelVersion = modelProperty(modelInfo, "modelVersion");
            String modelUuid = modelProperty(modelInfo, "modelUuid");
            String modelName = modelProperty(modelInfo, "modelName");
            Object siParamsXml = execution.getVariable("siParamsXml");
            String serviceType = Objects.toString(execution.getVariable("serviceType"), "");
            String sdncRequestId = UUID.randomUUID().toString();
            String sdncDelete = """
                    <sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5="http://org.onap/so/request/types/v1"
                    \t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1"
                    \t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter="http://org.onap/workflow/sdnc/adapter/schema/v1">
                    \t\t\t\t   <sdncadapter:RequestHeader>
                    \t\t\t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>
                    \t\t\t\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                    \t\t\t\t\t\t\t<sdncadapter:SvcAction>delete</sdncadapter:SvcAction>
                    \t\t\t\t\t\t\t<sdncadapter:SvcOperation>service-topology-operation</sdncadapter:SvcOperation>
                    \t\t\t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>
                    \t\t\t\t\t\t\t<sdncadapter:MsoAction>%s</sdncadapter:MsoAction>
                    \t\t\t\t\t</sdncadapter:RequestHeader>
                    \t\t\t\t<sdncadapterworkflow:SDNCRequestData>
                    \t\t\t\t\t<request-information>
                    \t\t\t\t\t\t<request-id>%s</request-id>
                    \t\t\t\t\t\t<source>MSO</source>
                    \t\t\t\t\t\t<notification-url/>
                    \t\t\t\t\t\t<order-number/>
                    \t\t\t\t\t\t<order-version/>
                    \t\t\t\t\t\t<request-action>DeleteServiceInstance</request-action>
                    \t\t\t\t\t</request-information>
                    \t\t\t\t\t<service-information>
                    \t\t\t\t\t\t<service-id>%s</service-id>
                    \t\t\t\t\t\t<subscription-service-type>%s</subscription-service-type>
                    \t\t\t\t\t\t<onap-model-information>
                    \t\t\t\t\t         <model-invariant-uuid>%s</model-invariant-uuid>
                    \t\t\t\t\t         <model-uuid>%s</model-uuid>
                    \t\t\t\t\t         <model-version>%s</model-version>
                    \t\t\t\t\t         <model-name>%s</model-name>
                    \t\t\t\t\t    </onap-model-information>
                    \t\t\t\t\t\t<service-instance-id>%s</service-instance-id>
                    \t\t\t\t\t\t<subscriber-name/>
                    \t\t\t\t\t\t<global-customer-id>%s</global-customer-id>
                    \t\t\t\t\t</service-information>
                    \t\t\t\t\t<service-request-input>
                    \t\t\t\t\t\t<service-instance-name>%s</service-instance-name>
                    \t\t\t\t\t\t%s
                    \t\t\t\t\t</service-request-input>
                    \t\t\t\t</sdncadapterworkflow:SDNCRequestData>
                    \t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>
                    """.formatted(MsoUtils.xmlEscape(sdncRequestId), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(callbackURL), MsoUtils.xmlEscape(serviceType), MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(subscriptionServiceType), MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelUuid), MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalSubscriberId), MsoUtils.xmlEscape(serviceInstanceName), siParamsXml).stripTrailing();
            sdncDelete = utils.formatXml(sdncDelete);
            String deactivateId = UUID.randomUUID().toString();
            String deactivate = sdncDelete.replace(">delete<", ">deactivate<")
                    .replace(">" + sdncRequestId + "<", ">" + deactivateId + "<");
            execution.setVariable("sdncDelete", sdncDelete);
            execution.setVariable("sdncDeactivate", deactivate);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "Exception Occured in preProcessSDNCDelete.\n", error);
        }
    }

    private static String modelProperty(String model, String property) {
        return isBlank(model) ? "" : Objects.toString(JsonUtils.getJsonValue(model, property), "");
    }

    public void postProcessSDNCDelete(DelegateExecution execution, String response, String action) {
        logger.trace("Post process SDNC {} for {}", action, execution.getId());
    }

    public void preUpdateServiceOperationStatus(DelegateExecution execution) {
        try {
            String serviceId = (String) execution.getVariable("serviceInstanceId");
            String operationId = (String) execution.getVariable("operationId");
            String serviceName = (String) execution.getVariable("serviceInstanceName");
            String operationType = "DELETE";
            String userId = "";
            String progress = (String) execution.getVariable("progress");
            String result = "100".equalsIgnoreCase(progress) ? "finished" : "processing";
            String reason = "";
            String operationContent = "Prepare service delete: " + execution.getVariable("operationStatus");
            serviceId = setOperationVariables(execution, serviceId, operationId, operationType);
            setDbAdapterEndpoint(execution);
            String payload = """
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                                            xmlns:ns="http://org.onap.so/requestsdb">
                                            <soapenv:Header/>
                                            <soapenv:Body>
                                                <ns:updateServiceOperationStatus xmlns:ns="http://org.onap.so/requestsdb">
                                                <serviceId>%s</serviceId>
                                                <operationId>%s</operationId>
                                                <serviceName>%s</serviceName>
                                                <operationType>%s</operationType>
                                                <userId>%s</userId>
                                                <result>%s</result>
                                                <operationContent>%s</operationContent>
                                                <progress>%s</progress>
                                                <reason>%s</reason>
                                            </ns:updateServiceOperationStatus>
                                        </soapenv:Body>
                                    </soapenv:Envelope>
                    """.formatted(MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(operationId), MsoUtils.xmlEscape(serviceName), MsoUtils.xmlEscape(operationType), MsoUtils.xmlEscape(userId), MsoUtils.xmlEscape(result), MsoUtils.xmlEscape(operationContent), MsoUtils.xmlEscape(progress), MsoUtils.xmlEscape(reason)).stripTrailing();
            execution.setVariable("CVFMI_updateServiceOperStatusRequest", utils.formatXml(payload));
        } catch (Exception error) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preUpdateServiceOperationStatus.", "BPMN",
                    ErrorCode.UnknownError.getValue(), error);
            execution.setVariable("CVFMI_ErrorResponse",
                    "Error Occurred during preUpdateServiceOperationStatus Method:\n" + error.getMessage());
        }
    }

    public void preInitResourcesOperStatus(DelegateExecution execution) {
        try {
            String serviceId = (String) execution.getVariable("serviceInstanceId");
            String operationId = (String) execution.getVariable("operationId");
            String operationType = "DELETE";
            serviceId = setOperationVariables(execution, serviceId, operationId, operationType);

            String relationship = (String) execution.getVariable("serviceRelationShip");
            StringBuilder ids = new StringBuilder();
            if (!isBlank(relationship) && !"null".equals(relationship.trim())) {
                JSONArray resources = new JSONArray(relationship);
                for (int index = 0; index < resources.length(); index++) {
                    ids.append(resources.getJSONObject(index).optString("resourceInstanceId", null)).append(':');
                }
            }
            String resourceTemplateUUIDs = ids.toString();
            setDbAdapterEndpoint(execution);
            String payload = """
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
            execution.setVariable("CVFMI_initResOperStatusRequest", utils.formatXml(payload));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "Exception in DoCustomDeleteE2EServiceInstanceV2.preInitResourcesOperStatus. ", error);
        }
    }

    private static String setOperationVariables(DelegateExecution execution, String serviceId, String operationId,
            String operationType) {
        String encodedServiceId = UriUtils.encode(serviceId, StandardCharsets.UTF_8);
        execution.setVariable("serviceInstanceId", encodedServiceId);
        execution.setVariable("operationId", operationId);
        execution.setVariable("operationType", operationType);
        return encodedServiceId;
    }

    private static void setDbAdapterEndpoint(DelegateExecution execution) {
        String endpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
        execution.setVariable("CVFMI_dbAdapterEndpoint", endpoint);
    }

    public void preProcessVFCResourceDelete(Object execution) {
        preProcessVFCResourceDelete((DelegateExecution) execution);
    }

    public void preProcessVFCResourceDelete(DelegateExecution execution) {
        execution.getVariable("serviceResource");
        String id = (String) execution.getVariable("resourceInstanceId");
        execution.setVariable("resourceTemplateId", id);
        execution.getVariable("resourceType");
        String name = (String) execution.getVariable(prefix + "resourceName");
        execution.setVariable("resourceName", isBlank(name) ? id : name);
    }

    public void postProcessVFCDelete(DelegateExecution execution, String response, String action) {
        logger.trace("Post process VFC {} for {}", action, execution.getId());
    }

    private String methodError(String method, DelegateExecution execution) {
        return "Bpmn error encountered in " + getClass().getSimpleName() + "." + method + "(execution="
                + execution.getId() + ") - ";
    }

    private void fail(DelegateExecution execution, String context, Exception error) {
        String message = context + error.getMessage();
        logger.debug(message, error);
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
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

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().preProcessRequest(execution);
        }
    }

    public static final class LoadInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().getServiceInstance(execution);
        }
    }

    public static final class DeleteInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstance().deleteServiceInstance(execution);
        }
    }

    public static final class PostProcessVfc implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().postProcessVFCDelete(execution,
                    (String) execution.getVariable("vfcDeleteResponse"), "delete");
        }
    }

    public static final class PostProcessSdnc implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().postProcessSDNCDelete(execution,
                    (String) execution.getVariable("sdncDeleteResponse"), "delete");
        }
    }

    public static final class PrepareUnderlay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().preSDNCResourceDelete(execution, "underlay");
        }
    }

    public static final class PrepareVfc implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().preProcessVFCResourceDelete(execution);
        }
    }

    public static final class PrepareDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().preProcessDecomposeNextResource(execution);
        }
    }

    public static final class PostProcessDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().postProcessDecomposeNextResource(execution);
        }
    }

    public static final class PrepareServiceResources implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().prepareServiceDeleteResource(execution);
        }
    }

    public static final class PrepareStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().preUpdateServiceOperationStatus(execution);
        }
    }

    public static final class PrepareFinalStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("progress", "100");
            execution.setVariable("operationStatus", "End");
            new DoCustomDeleteE2EServiceInstanceV2().preUpdateServiceOperationStatus(execution);
        }
    }

    public static final class PrepareResourceStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstanceV2().preInitResourcesOperStatus(execution);
        }
    }
}
