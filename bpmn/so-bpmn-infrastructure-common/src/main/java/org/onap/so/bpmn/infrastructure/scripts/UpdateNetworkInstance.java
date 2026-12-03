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
import org.camunda.bpm.engine.delegate.JavaDelegate;

public class UpdateNetworkInstance extends NetworkInstanceLifecycle {
    public UpdateNetworkInstance() {
        super("UpdateNetworkInstance", "UPDNI_", Action.UPDATE);
    }

    public void processRollbackData(DelegateExecution execution) {
        execution.setVariable("prefix", getPrefix());
    }

    public static final class ProcessJavaException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateNetworkInstance().processJavaException(execution);
        }
    }

    public static final class PostProcessResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateNetworkInstance().postProcessResponse(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateNetworkInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareCompletion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateNetworkInstance().prepareCompletion(execution);
        }
    }

    public static final class BuildErrorResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateNetworkInstance().buildErrorResponse(execution);
        }
    }

    public static final class GetNetworkModelInfo implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateNetworkInstance().getNetworkModelInfo(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateNetworkInstance().sendSyncResponse(execution);
        }
    }
}
