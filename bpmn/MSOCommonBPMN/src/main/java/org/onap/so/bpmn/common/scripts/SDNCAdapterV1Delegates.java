/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.bpmn.common.scripts;

import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;

/** Camunda delegates for the SOAP and REST SDNC Adapter V1 workflows. */
public final class SDNCAdapterV1Delegates {
    private SDNCAdapterV1Delegates() {}


    public static final class RestPreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapterRestV1().preProcessRequest(execution);
        }
    }

    public static final class RestLogResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            SDNCAdapterRestV1 adapter = new SDNCAdapterRestV1();
            Object statusCode = execution.getVariable("SDNCREST_sdncAdapterStatusCode");
            String response = String.valueOf(execution.getVariable("SDNCREST_sdncAdapterResponse"));
            adapter.getLogger().debug("{} received response from SDNCAdapter: statusCode= {} response={}",
                    adapter.getProcessKey(execution), statusCode, response.isEmpty() ? "" : "\n" + response);
        }
    }

    public static final class RestNoConnection implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().buildWorkflowException(execution, 5300, "Failed to communicate with SDNCAdapter");
        }
    }

    public static final class RestBadResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            String response = Objects.toString(execution.getVariable("SDNCREST_sdncAdapterResponse"), null);
            new SDNCAdapterRestV1().sdncAdapterBuildWorkflowException(execution, response);
        }
    }

    public static final class RestCallbackTimeout implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().buildWorkflowException(execution, 5320, "SDNCAdapter Callback Timeout Error");
        }
    }

    public static final class RestProcessCallback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapterRestV1().processCallback(execution);
        }
    }

    public static final class RestSendRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapterRestV1().sendRequestToSDNCAdapter(execution);
        }
    }

    public static final class RestComplete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            SDNCAdapterRestV1 adapter = new SDNCAdapterRestV1();
            adapter.setSuccessIndicator(execution, true);
            execution.setVariable("WorkflowResponse", adapter.getLastCallback(execution));
        }
    }

    public static final class SoapBadResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().buildWorkflowException(execution, 7000, "Could not communicate with the SDNC Adapter");
        }
    }

    public static final class SoapPreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapter().preProcessRequest(execution);
        }
    }

    public static final class SoapPostProcessResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapter().postProcessResponse(execution);
        }
    }

    public static final class SoapCallbackTimeout implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws InterruptedException {
            new SDNCAdapter().setTimeout(execution);
        }
    }

    public static final class SoapResetCallbackRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapter().resetCallbackRequest(execution);
        }
    }

    public static final class SoapToggleSuccessIndicator implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapter().toggleSuccessIndicator(execution);
        }
    }

    public static final class SoapAssignError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapter().assignError(execution);
        }
    }

    public static final class SoapSetInterimNotificationFlag implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("SDNCA_InterimNotify", true);
        }
    }

    public static final class SoapResetInterimNotificationFlag implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("SDNCA_InterimNotify", false);
        }
    }
}
