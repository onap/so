/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ Copyright (C) 2017 AT&T Intellectual
 * Property. All rights reserved. ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================ Licensed under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.vcpe.scripts;

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;

public class DoDeleteAllottedResourceTXC extends DeleteAllottedResource {
    public DoDeleteAllottedResourceTXC() {
        super("DDARTXC_", "tunnelxconn", "DeleteTunnelXConnInstance");
    }


    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteAllottedResourceTXC().preProcessRequest(execution);
        }
    }

    public static final class LoadInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteAllottedResourceTXC().getAaiAR(execution);
        }
    }

    public static final class PrepareDeactivate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteAllottedResourceTXC().preProcessSDNCDeactivate(execution);
        }
    }

    public static final class ValidateDeactivate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteAllottedResourceTXC().validateSDNCResp(execution,
                    (String) execution.getVariable("sdncDeactivateResponse"), "deactivate");
        }
    }

    public static final class PrepareDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteAllottedResourceTXC().preProcessSDNCDelete(execution);
        }
    }

    public static final class ValidateDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteAllottedResourceTXC().validateSDNCResp(execution,
                    (String) execution.getVariable("sdncDeleteResponse"), "delete");
        }
    }

    public static final class PrepareUnassign implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteAllottedResourceTXC().preProcessSDNCUnassign(execution);
        }
    }

    public static final class ValidateUnassign implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteAllottedResourceTXC().validateSDNCResp(execution,
                    (String) execution.getVariable("sdncUnassignResponse"), "unassign");
        }
    }

    public static final class DeleteInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteAllottedResourceTXC().deleteAaiAR(execution);
        }
    }

    public static final class MarkInventoryPendingDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteAllottedResourceTXC().updateAaiAROrchStatus(execution, "PendingDelete");
        }
    }
}
