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

import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoCreateE2EServiceInstanceRollback extends DoCreateServiceInstanceRollback {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateE2EServiceInstanceRollback.class);

    public void deleteServiceInstance(DelegateExecution execution) {
        try {
            String customer = Objects.toString(execution.getVariable("globalSubscriberId"), null);
            String subscription = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
            String service = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            var uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(customer)
                    .serviceSubscription(subscription).serviceInstance(service));
            new AAIResourcesClient().delete(uri);
        } catch (Exception error) {
            logger.debug("Error occured within deleteServiceInstance method", error);
        }
    }

    public static class DeleteInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstanceRollback().deleteServiceInstance(execution);
        }
    }
}
