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
import jakarta.ws.rs.core.Response;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Deletes an end-to-end service through a third-party ONAP installation. */
public class Delete3rdONAPE2EServiceInstance extends ThirdPartyOnapServiceInstance {
    private static final Logger logger = LoggerFactory.getLogger(Delete3rdONAPE2EServiceInstance.class);

    public Delete3rdONAPE2EServiceInstance() {
        super("Delete");
    }

    public void checkSPPartnerInfoFromAAI(DelegateExecution execution) {
        try {
            String requestId = variable(execution, "mso-request-id");
            ResourceInput input =
                    ResourceRequestBuilder.getJsonObject(variable(execution, "resourceInput"), ResourceInput.class);
            execution.setVariable(prefix + "ResourceInput", input);
            execution.setVariable(prefix + "SppartnerId", input.getResourceInstancenUuid());
            getSPPartnerInAAI(execution);

            String partnerUrl =
                    execution.hasVariable(prefix + "CallSource") ? variable(execution, prefix + "SppartnerUrl") : "";
            execution.setVariable("Is3rdONAPExist", !isBlank(partnerUrl));
            execution.setVariable(prefix + "ServiceInstanceId", input.getServiceInstanceId());
            execution.setVariable("mso-request-id", requestId);
            execution.setVariable("mso-service-instance-id", input.getServiceInstanceId());
        } catch (Exception ex) {
            logger.debug("Exception in checkSPPartnerInfoFromAAI", ex);
        }
    }

    public void checkLocallCall(DelegateExecution execution) {
        String source = variable(execution, prefix + "CallSource");
        execution.setVariable("IsLocalCall", !"ExternalAPI".equalsIgnoreCase(source));
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        try {
            ResourceInput input = resourceInput(execution);
            setInput(execution, "globalSubscriberId", input.getGlobalSubscriberId(), "globalSubscriberId");
            setInput(execution, "serviceType", input.getServiceType(), "serviceType");
            setInput(execution, "operationId", input.getOperationId(), "operationId");
            setInput(execution, "resourceName", input.getResourceInstanceName(), "resourceName");
            setInput(execution, "resourceTemplateId", input.getResourceModelInfo().getModelCustomizationUuid(),
                    "resourceTemplateId");
        } catch (Exception ex) {
            logger.debug("Exception in preProcessRequest", ex);
        }
    }

    public void prepare3rdONAPRequest(DelegateExecution execution) {
        String path = variable(execution, prefix + "SppartnerUrl") + "/serviceOrder";
        execution.setVariable("ExternalAPIURL", path);

        Map<String, String> values = orderValues(execution, "delete");
        String serviceId = variable(execution, prefix + "SppartnerId");
        queryServicefrom3rdONAP(execution);
        String specificationId = variable(execution, prefix + "ServiceSpecificationId");

        values.put("serviceId", quoted(serviceId));
        values.put("serviceName", "null");
        values.put("serviceUuId", quoted(specificationId));
        values.put("_requestInputs_", "");

        ExternalAPIUtil external = new ExternalAPIUtilFactory().create();
        String payload = external.setTemplate(ExternalAPIUtil.PostServiceOrderRequestsTemplate, values);
        execution.setVariable(prefix + "Payload", payload);
    }

    private void queryServicefrom3rdONAP(DelegateExecution execution) {
        try {
            String subscriber = variable(execution, "globalSubscriberId");
            String serviceId = variable(execution, prefix + "SppartnerId");
            String path = variable(execution, prefix + "SppartnerUrl") + "/service?relatedParty.id=" + subscriber;
            Response response = new ExternalAPIUtilFactory().create().executeExternalAPIGetCall(execution, path);
            int status = response.getStatus();
            execution.setVariable(prefix + "GetServiceResponseCode", status);
            String responseBody = response.readEntity(String.class);
            execution.setVariable(prefix + "GetServiceResponse", responseBody);

            if (!successful(status)) {
                logger.error("Get Service Received a Bad Response Code. Response Code is: {}", status);
                return;
            }
            JSONArray services = new JSONArray(responseBody);
            for (int i = 0; i < services.length(); i++) {
                JSONObject service = services.getJSONObject(i);
                if (StringUtils.equalsIgnoreCase(serviceId, jsonText(service, "id"))) {
                    String specificationId = jsonText(service.getJSONObject("serviceSpecification"), "id");
                    execution.setVariable(prefix + "ServiceSpecificationId", specificationId);
                    break;
                }
            }
        } catch (Exception ex) {
            logger.error("Could not query service from third-party ONAP", ex);
        }
    }

    public void doDeleteE2ESIin3rdONAP(DelegateExecution execution) {
        postServiceOrder(execution);
    }

    private void getSPPartnerInAAI(DelegateExecution execution) {
        try {
            String id = variable(execution, prefix + "SppartnerId");
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().spPartner(id));
            SpPartner partner = client.get(uri).asBean(SpPartner.class).get();

            execution.setVariable(prefix + "SuccessIndicator", true);
            execution.setVariable(prefix + "FoundIndicator", true);
            execution.setVariable(prefix + "SppartnerUrl", partner.getUrl());
            execution.setVariable(prefix + "CallSource", partner.getCallsource());
            execution.setVariable(prefix + "SppartnerVersion", partner.getResourceVersion());
        } catch (Exception ex) {
            logger.debug("Exception in Delete3rdONAPE2EServiceInstance.getSPPartnerInAAI", ex);
        }
    }

    public void deleteSPPartnerInAAI(DelegateExecution execution) {
        try {
            String id = variable(execution, prefix + "SppartnerId");
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().spPartner(id));
            client.delete(uri);
            execution.setVariable(prefix + "SuccessIndicator", true);
        } catch (Exception ex) {
            logger.debug("Exception in Delete3rdONAPE2EServiceInstance.deleteSPPartnerInAAI", ex);
        }
    }

    public static final class PrepareThirdPartyRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().prepare3rdONAPRequest(execution);
        }
    }

    public static final class DeleteSPPartnerInAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().deleteSPPartnerInAAI(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class InitializeProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("progress", "5");
            execution.setVariable("status", "processing");
            execution.setVariable("statusDescription", "Start Creating");
            new Delete3rdONAPE2EServiceInstance().prepareUpdateProgress(execution);
        }
    }

    public static final class PostProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().postProcess(execution);
        }
    }

    public static final class DeleteThirdPartyService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().doDeleteE2ESIin3rdONAP(execution);
        }
    }

    public static final class CheckSPPartnerInfoFromAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().checkSPPartnerInfoFromAAI(execution);
        }
    }

    public static final class GetThirdPartyServiceProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().getE2ESIProgressin3rdONAP(execution);
        }
    }

    public static final class CheckLocalCall implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().checkLocallCall(execution);
        }
    }

    public static final class PrepareLocalProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("progress", "100");
            execution.setVariable("status", "finished");
            execution.setVariable("statusDescription", "Local Deletion Only");
            new Delete3rdONAPE2EServiceInstance().prepareUpdateProgress(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().sendSyncResponse(execution);
        }
    }

    public static final class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().timeDelay(execution);
        }
    }

    public static final class PrepareFailedProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("progress", "100");
            execution.setVariable("status", "error");
            execution.setVariable("statusDescription", "Delete Service Order failed ");
            new Delete3rdONAPE2EServiceInstance().prepareUpdateProgress(execution);
        }
    }

    public static final class PrepareUpdateProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new Delete3rdONAPE2EServiceInstance().prepareUpdateProgress(execution);
        }
    }
}
