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

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.Function;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

public class CatalogDbUtils {
    private static final Logger logger = LoggerFactory.getLogger(CatalogDbUtils.class);
    private static final String V1 = "v1";
    private static final String SERVICE_RESOURCES = "serviceResources";
    private static final String SERVICE_VNFS = "serviceVnfs";
    private static final String SERVICE_NETWORKS = "serviceNetworks";
    private static final String SERVICE_ALLOTTED_RESOURCES = "serviceAllottedResources";

    private final HttpClientFactory httpClientFactory;
    private final JsonUtils jsonUtils;

    public CatalogDbUtils(HttpClientFactory httpClientFactory, JsonUtils jsonUtils) {
        this.httpClientFactory = httpClientFactory;
        this.jsonUtils = jsonUtils;
    }

    public JSONArray getAllVnfsByVnfModelCustomizationUuid(DelegateExecution execution, String customizationUuid,
            String catalogUtilsVersion) {
        String body = getResponseFromCatalogDb(execution,
                "/serviceVnfs?vnfModelCustomizationUuid=" + encode(customizationUuid));
        if (body == null) {
            return null;
        }
        if (!catalogUtilsVersion.equals(V1)) {
            return new JSONObject(body).getJSONArray(SERVICE_VNFS);
        }
        try {
            return mapResources(new JSONObject(body), SERVICE_VNFS, this::vnf);
        } catch (RuntimeException e) {
            logger.error("Unable to read catalog VNF response", e);
            return null;
        }
    }

    public JSONObject getServiceResourcesByServiceModelUuid(DelegateExecution execution, String uuid, String version) {
        return serviceResources(execution, "/serviceResources?serviceModelUuid=" + encode(uuid), version);
    }

    public String getServiceResourcesByServiceModelInvariantUuidString(DelegateExecution execution, String uuid) {
        return getResponseFromCatalogDb(execution, invariantQuery(uuid));
    }

    public JSONObject getServiceResourcesByServiceModelInvariantUuid(DelegateExecution execution, String uuid,
            String version) {
        return serviceResources(execution, invariantQuery(uuid), version);
    }

    public JSONObject getServiceResourcesByServiceModelInvariantUuidAndServiceModelVersion(DelegateExecution execution,
            String uuid, String modelVersion, String version) {
        return serviceResources(execution, invariantQuery(uuid) + "&serviceModelVersion=" + encode(modelVersion),
                version);
    }

    public JSONObject getResourceRecipe(DelegateExecution execution, String resourceModelUuid, String action) {
        String body = getResponseFromCatalogDb(execution,
                "/resourceRecipe?resourceModelUuid=" + encode(resourceModelUuid) + "&action=" + encode(action));
        return body == null ? null : new JSONObject(body);
    }

    private static String invariantQuery(String uuid) {
        return "/serviceResources?serviceModelInvariantUuid=" + encode(uuid);
    }

    private static String encode(String parameter) {
        return UriUtils.encode(parameter, StandardCharsets.UTF_8);
    }

    private JSONObject serviceResources(DelegateExecution execution, String query, String version) {
        String body = getResponseFromCatalogDb(execution, query);
        if (body == null) {
            return null;
        }
        if (!version.equals(V1)) {
            return new JSONObject(body);
        }
        JSONObject mapped = new JSONObject();
        try {
            JSONObject service = new JSONObject(body).getJSONObject(SERVICE_RESOURCES);
            JSONObject resources = new JSONObject().put("modelInfo", modelInfo("", service));
            resources.put(SERVICE_VNFS, mapResources(service, SERVICE_VNFS, this::vnf));
            resources.put(SERVICE_NETWORKS, mapResources(service, SERVICE_NETWORKS, this::network));
            resources.put(SERVICE_ALLOTTED_RESOURCES, mapResources(service, SERVICE_ALLOTTED_RESOURCES,
                    resource -> new JSONObject().put("modelInfo", modelInfo("allottedResource", resource))));
            mapped.put(SERVICE_RESOURCES, resources);
        } catch (RuntimeException e) {
            logger.error("Unable to map catalog service response", e);
        }
        return mapped;
    }

    private JSONArray mapResources(JSONObject body, String name, Function<JSONObject, JSONObject> mapper) {
        JSONArray mapped = null;
        try {
            JSONArray resources = body.getJSONArray(name);
            mapped = new JSONArray();
            for (int i = 0; i < resources.length(); i++) {
                mapped.put(mapper.apply(resources.getJSONObject(i)));
            }
        } catch (RuntimeException e) {
            logger.error("Unable to map catalog resource array {}", name, e);
        }
        return mapped;
    }

    private JSONObject network(JSONObject resource) {
        return new JSONObject().put("modelInfo", modelInfo("network", resource)).put("networkType",
                value(resource, "networkType"));
    }

    private JSONObject vnf(JSONObject resource) {
        JSONObject mapped = new JSONObject().put("modelInfo", modelInfo("vnf", resource));
        JSONArray modules = resource.optJSONArray("vfModules");
        if (modules != null) {
            JSONArray results = new JSONArray();
            for (int i = 0; i < modules.length(); i++) {
                JSONObject module = modules.getJSONObject(i);
                results.put(new JSONObject().put("modelInfo", modelInfo("vfModule", module))
                        .put("vfModuleType", value(module, "type"))
                        .put("isBase", jsonUtils.getJsonBooleanValueForKey(module, "isBase"))
                        .put("vfModuleLabel", value(module, "label"))
                        .put("initialCount", jsonUtils.getJsonIntValueForKey(module, "initialCount").intValue()));
            }
            mapped.put("vfModules", results);
        }
        return mapped;
    }

    private JSONObject modelInfo(String type, JSONObject resource) {
        JSONObject model = new JSONObject();
        try {
            model.put("modelType", type);
            model.put("modelInvariantId", value(resource, "modelInvariantUuid"));
            if ("allottedResource".equals(type) || "vnf".equals(type)) {
                model.put("modelInstanceName", value(resource, "modelInstanceName"));
            }
            String versionIdKey = "vfModule".equals(type) || "vnf".equals(type) ? "asdcUuid" : "modelUuid";
            model.put("modelVersionId", value(resource, versionIdKey));
            model.put("modelName", value(resource, "modelName"));
            model.put("modelVersion", value(resource, "modelVersion"));
            if (!"vfModule".equals(type)) {
                model.put("modelCustomizationName", value(resource, "modelCustomizationName"));
            }
            model.put("modelCustomizationId", value(resource, "modelCustomizationUuid"));
        } catch (RuntimeException e) {
            logger.error("Unable to map catalog model information", e);
        }
        return model;
    }

    private String value(JSONObject object, String key) {
        return jsonUtils.getJsonValueForKey(object, key);
    }

    private String getResponseFromCatalogDb(DelegateExecution execution, String query) {
        String endpoint = UrnPropertiesReader.getVariable("mso.catalog.db.endpoint", execution);
        try {
            HttpClient client =
                    httpClientFactory.newJsonClient(new URL(endpoint + "/v2" + query), ONAPComponents.CATALOG_DB);
            client.addAdditionalHeader("X-FromAppId", "BPMN");
            client.addAdditionalHeader("Accept", MediaType.APPLICATION_JSON);
            String currentCredentials = (String) execution.getVariable("BasicAuthHeaderValueDB");
            String credentials = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            execution.setVariable("BasicAuthHeaderValueDB", credentials);
            client.addAdditionalHeader("Authorization", StringUtils.defaultIfEmpty(currentCredentials, credentials));

            Response response = client.get();
            String body = response.readEntity(String.class);
            return response.getStatus() == 200 ? body : null;
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("Invalid catalog endpoint", e);
        }
    }
}
