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

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;

public class HealthCheckActivate extends AbstractServiceTaskProcessor {
    public void preProcessRequest(DelegateExecution execution) {
        // This legacy workflow had no preprocessing.
    }

    public void sendResponse(DelegateExecution execution) {
        Object status = execution.getVariable("healthyStatus");
        Object response = execution.getVariable("healthcheckmessage");
        sendWorkflowResponse(execution, "true".equals(status) ? 200 : 503,
                response == null ? null : (CharSequence.class.cast(response)).toString());
    }
}
