/*-
 * ============LICENSE_START=======================================================
 * OPENECOMP - SO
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

import static org.apache.commons.lang3.StringUtils.isBlank;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONObject;
import org.onap.aai.domain.yang.SpPartner;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.resource.ResourceRequestBuilder;
import org.onap.so.bpmn.common.scripts.ExternalAPIUtil;
import org.onap.so.bpmn.common.scripts.ExternalAPIUtilFactory;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Creates an end-to-end service through a third-party ONAP installation. */
public class Create3rdONAPE2EServiceInstance extends ThirdPartyOnapServiceInstance {
    private static final Logger logger = LoggerFactory.getLogger(Create3rdONAPE2EServiceInstance.class);

    public Create3rdONAPE2EServiceInstance() {
        super("Create");
    }

    public void checkSPPartnerInfo(DelegateExecution execution) {
        try {
            String requestId = variable(execution, "mso-request-id");
            ResourceInput resource =
                    ResourceRequestBuilder.getJsonObject(variable(execution, "resourceInput"), ResourceInput.class);
            JSONObject input =
                    new JSONObject(JsonUtils.getJsonValue(resource.getResourceParameters(), "requestInputs"));
            execution.setVariable(prefix + "ResourceInput", resource);

            String modelName = UrnPropertiesReader.getVariable("sp-partner.modelName");
            String urlKey = modelName + "_url";
            if (input.has(urlKey)) {
                String url = jsonText(input, urlKey);
                if (!isBlank(url)) {
                    execution.setVariable(prefix + "SppartnerUrl", url);
                }
            }
            copyPartnerField(execution, input, modelName + "_providingServiceUuid", "SppartnerUUID");
            copyPartnerField(execution, input, modelName + "_providingServiceInvariantUuid", "SppartnerInvarianteUUID");

            String handoverKey = modelName + "_handoverMode";
            copyPartnerField(execution, input, handoverKey, "HandoverMode");
            // The final handover check controls routing even when preceding partner fields are missing.
            execution.setVariable("Is3rdONAPExist", input.has(handoverKey));
            execution.setVariable(prefix + "ServiceInstanceId", resource.getServiceInstanceId());
            execution.setVariable("mso-request-id", requestId);
            execution.setVariable("mso-service-instance-id", resource.getServiceInstanceId());
        } catch (Exception ex) {
            logger.debug("Exception in checkSPPartnerInfo", ex);
        }
    }

    private void copyPartnerField(DelegateExecution execution, JSONObject input, String key, String target) {
        if (input.has(key)) {
            execution.setVariable(prefix + target, jsonText(input, key));
        }
    }

    public void checkLocallCall(DelegateExecution execution) {
        try {
            String request = resourceInput(execution).getRequestsInputs();
            String parameters = JsonUtils.getJsonValue(request, "service.parameters");
            JSONObject inputs = new JSONObject(JsonUtils.getJsonValue(parameters, "requestInputs"));
            execution.setVariable(prefix + "ServiceParameters", inputs.toString());

            String source = inputs.has("CallSource") ? jsonText(inputs, "CallSource") : "UUI";
            boolean local = !"ExternalAPI".equalsIgnoreCase(source);
            if (!local) {
                execution.setVariable(prefix + "SppartnerServiceId", jsonText(inputs, "SppartnerServiceId"));
            }
            execution.setVariable(prefix + "CallSource", source);
            execution.setVariable("IsLocalCall", local);
        } catch (Exception ex) {
            logger.debug("Exception in checkLocallCall", ex);
        }
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        try {
            ResourceInput input = resourceInput(execution);
            setInput(execution, "globalSubscriberId", input.getGlobalSubscriberId(), "globalSubscriberId");
            setInput(execution, "serviceType", input.getServiceType(), "serviceType");

            String resource = input.getResourceInstanceName();
            setInput(execution, "resourceName", resource, "resourceName");
            execution.setVariable("serviceInstanceName", resource.substring(resource.indexOf('_') + 1));
            setInput(execution, prefix + "ServiceInstanceId", input.getServiceInstanceId(), "serviceInstanceId");
            setInput(execution, prefix + "ResourceModelInvariantUuid",
                    input.getResourceModelInfo().getModelInvariantUuid(), "resourceModelInvariantUuid");
            setInput(execution, prefix + "ResourceModelUuid", input.getResourceModelInfo().getModelUuid(),
                    "resourceModelUuid");
            setInput(execution, prefix + "ResourceModelCustomizationUuid",
                    input.getResourceModelInfo().getModelCustomizationUuid(), "resourceModelCustomizationUuid");
        } catch (Exception ex) {
            logger.debug("Exception in preProcessRequest", ex);
        }
    }

    public void allocateCrossONAPResource(DelegateExecution execution) {
        if (!"SOTN".equalsIgnoreCase(variable(execution, prefix + "HandoverMode"))) {
            return;
        }
        JSONObject inputs = new JSONObject(variable(execution, prefix + "ServiceParameters"));
        if (!inputs.has("remote-access-provider-id")) {
            logger.error("No allocated CrossONAPResource found in ServiceParameters");
            return;
        }

        for (String field : new String[] {"provider-id", "client-id", "topology-id", "node-id", "ltp-id"}) {
            String local = "local-access-" + field;
            String remote = "remote-access-" + field;
            Object oldLocal = inputs.get(local);
            inputs.put(local, inputs.get(remote));
            inputs.put(remote, oldLocal);
        }
        execution.setVariable(prefix + "ServiceParameters", inputs.toString());
    }

    public void prepare3rdONAPRequest(DelegateExecution execution) {
        String partnerUrl = variable(execution, prefix + "SppartnerUrl");
        String path = UrnPropertiesReader.getVariable("extapi.endpoint", execution) + "/serviceOrder";
        execution.setVariable("ExternalAPIURL", path);
        execution.setVariable("SPPartnerUrl", partnerUrl);

        Map<String, String> values = orderValues(execution, "add");
        values.put("serviceId", "null");
        values.put("serviceName", quoted(variable(execution, "serviceInstanceName")));
        values.put("serviceUuId", quoted(variable(execution, prefix + "SppartnerUUID")));

        ExternalAPIUtil external = new ExternalAPIUtilFactory().create();
        StringJoiner requestInputs = new StringJoiner(",\n");
        requestInputs.add(formatRequestInput(external, "CallSource", "ExternalAPI"));
        requestInputs.add(
                formatRequestInput(external, "SppartnerServiceId", variable(execution, prefix + "ServiceInstanceId")));
        requestInputs.add(formatRequestInput(external, "serviceType", variable(execution, "serviceType")));

        JSONObject input = new JSONObject(variable(execution, prefix + "ServiceParameters"));
        for (String key : input.keySet()) {
            requestInputs.add(formatRequestInput(external, key, Objects.toString(input.opt(key), null)));
        }
        values.put("_requestInputs_", requestInputs.toString());
        String payload = external.setTemplate(ExternalAPIUtil.PostServiceOrderRequestsTemplate, values);
        execution.setVariable(prefix + "Payload", payload);
    }

    private String formatRequestInput(ExternalAPIUtil external, String name, String value) {
        Map<String, String> input = new HashMap<>();
        input.put("inputName", quoted(name));
        input.put("inputValue", quoted(value));
        return external.setTemplate(ExternalAPIUtil.RequestInputsTemplate, input);
    }

    public void doCreateE2ESIin3rdONAP(DelegateExecution execution) {
        postServiceOrder(execution);
    }

    public void saveSPPartnerInAAI(DelegateExecution execution) {
        try {
            String partnerId = variable(execution, prefix + "SppartnerServiceId");
            String instanceId = variable(execution, prefix + "ServiceInstanceId");
            String subscriber = variable(execution, "globalSubscriberId");
            String serviceType = variable(execution, "serviceType");

            SpPartner partner = new SpPartner();
            partner.setSpPartnerId(partnerId);
            partner.setUrl(variable(execution, prefix + "SppartnerUrl"));
            partner.setCallsource(variable(execution, prefix + "CallSource"));
            partner.setModelInvariantId(variable(execution, prefix + "ResourceModelInvariantUuid"));
            partner.setModelVersionId(variable(execution, prefix + "ResourceModelUuid"));
            partner.setModelCustomizationId(variable(execution, prefix + "ResourceModelCustomizationUuid"));

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri partnerUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().spPartner(partnerId));
            client.create(partnerUri, partner);

            AAIResourceUri instanceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(subscriber).serviceSubscription(serviceType).serviceInstance(instanceId));
            client.connect(partnerUri, instanceUri);
        } catch (Exception ex) {
            logger.info("Exception in Create3rdONAPE2EServiceInstance.saveSPPartnerInAAI", ex);
        }
    }

    public static final class PrepareThirdPartyRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().prepare3rdONAPRequest(execution);
        }
    }

    public static final class SaveSPPartnerInAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().saveSPPartnerInAAI(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class InitializeProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("progress", "5");
            execution.setVariable("status", "processing");
            execution.setVariable("statusDescription", "Start Creating");
            new Create3rdONAPE2EServiceInstance().prepareUpdateProgress(execution);
        }
    }

    public static final class PostProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().postProcess(execution);
        }
    }

    public static final class CreateThirdPartyService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().doCreateE2ESIin3rdONAP(execution);
        }
    }

    public static final class AllocateCrossONAPResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().allocateCrossONAPResource(execution);
        }
    }

    public static final class CheckSPPartnerInfo implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().checkSPPartnerInfo(execution);
        }
    }

    public static final class GetThirdPartyServiceProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().getE2ESIProgressin3rdONAP(execution);
        }
    }

    public static final class CheckLocalCall implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().checkLocallCall(execution);
        }
    }

    public static final class PrepareLocalProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("progress", "100");
            execution.setVariable("status", "finished");
            execution.setVariable("statusDescription", "Local Creation Only");
            new Create3rdONAPE2EServiceInstance().prepareUpdateProgress(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().sendSyncResponse(execution);
        }
    }

    public static final class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().timeDelay(execution);
        }
    }

    public static final class PrepareFailedProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("progress", "100");
            execution.setVariable("status", "error");
            execution.setVariable("statusDescription", "Create Service Order failed ");
            new Create3rdONAPE2EServiceInstance().prepareUpdateProgress(execution);
        }
    }

    public static final class PrepareUpdateProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Create3rdONAPE2EServiceInstance().prepareUpdateProgress(execution);
        }
    }
}
