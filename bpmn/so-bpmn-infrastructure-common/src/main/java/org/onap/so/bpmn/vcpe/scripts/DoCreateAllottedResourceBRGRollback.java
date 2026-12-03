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

public class DoCreateAllottedResourceBRGRollback extends CreateAllottedResourceRollback {
    public DoCreateAllottedResourceBRGRollback() {
        super("DCARBRGRB_", "DCARBRG_");
    }


    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRGRollback().preProcessRequest(execution);
        }
    }

    public static final class ValidateDeactivate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRGRollback().validateSDNCResp(execution,
                    (String) execution.getVariable("sdncDeactivateResponse"), "deactivate");
        }
    }

    public static final class ValidateDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRGRollback().validateSDNCResp(execution,
                    (String) execution.getVariable("sdncDeleteResponse"), "delete");
        }
    }

    public static final class ValidateUnassign implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRGRollback().validateSDNCResp(execution,
                    (String) execution.getVariable("sdncUnassignResponse"), "unassign");
        }
    }

    public static final class ProcessError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRGRollback().processRollbackException(execution);
        }
    }

    public static final class DeleteInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRGRollback().deleteAaiAR(execution);
        }
    }

    public static final class MarkInventoryPendingDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRGRollback().updateAaiAROrchStatus(execution, "PendingDelete");
        }
    }

    public static final class ProcessJavaError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRGRollback().processRollbackJavaException(execution);
        }
    }

    public static final class PostProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRGRollback().postProcessRequest(execution);
        }
    }
}
