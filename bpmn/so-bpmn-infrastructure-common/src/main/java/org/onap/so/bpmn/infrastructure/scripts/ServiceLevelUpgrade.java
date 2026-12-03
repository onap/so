/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Huawei Technologies Co., Ltd. All rights reserved.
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

import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.camunda.bpm.engine.delegate.DelegateExecution;

public class ServiceLevelUpgrade extends GenericPnfTaskProcessor {
    public ServiceLevelUpgrade() {
        super("ServiceLevelUpgrade_", "Service Level Upgrade successful.", "SERVICE_LEVEL_UPGRADE",
                "Service Level upgrade");
    }

    public static final class PrepareCompletion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ServiceLevelUpgrade().prepareCompletion(execution);
        }
    }
}
