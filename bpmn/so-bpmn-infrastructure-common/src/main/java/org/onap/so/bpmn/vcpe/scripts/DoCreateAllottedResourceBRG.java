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
import org.onap.so.bpmn.common.scripts.MsoUtils;


public class DoCreateAllottedResourceBRG extends CreateAllottedResource {
    public DoCreateAllottedResourceBRG() {
        super("DCARBRG_", "brg", "BRG");
    }


    public void getServiceInstance(DelegateExecution execution) {
        lookupServiceInstance(execution, false);
    }

    public void getParentServiceInstance(DelegateExecution execution) {
        lookupServiceInstance(execution, true);
    }

    @Override
    protected void validateResourceInputs(DelegateExecution execution) {
        requireInput(execution, "vni");
        requireInput(execution, "vgmuxBearerIP");
    }

    @Override
    protected String resourceRequestInputs(DelegateExecution execution) {
        return """
                <vni>%s</vni>
                <vgmux-bearer-ip>%s</vgmux-bearer-ip>
                """.formatted(MsoUtils.xmlEscape(execution.getVariable("vni")),
                MsoUtils.xmlEscape(execution.getVariable("vgmuxBearerIP")));
    }


    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().preProcessRequest(execution);
        }
    }

    public static final class LoadInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().getAaiAR(execution);
        }
    }

    public static final class CreateInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().createAaiAR(execution);
        }
    }

    public static final class PrepareAssign implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().preProcessSDNCAssign(execution);
        }
    }

    public static final class ValidateAssign implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().validateSDNCResp(execution,
                    (String) execution.getVariable("sdncAssignResponse"), "assign");
        }
    }

    public static final class PrepareCreate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().preProcessSDNCCreate(execution);
        }
    }

    public static final class ValidateCreate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().validateSDNCResp(execution,
                    (String) execution.getVariable("sdncCreateResponse"), "create");
        }
    }

    public static final class PrepareActivate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().preProcessSDNCActivate(execution);
        }
    }

    public static final class ValidateActivate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().validateSDNCResp(execution,
                    (String) execution.getVariable("sdncActivateResponse"), "activate");
        }
    }

    public static final class PreProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().preProcessRollback(execution);
        }
    }

    public static final class PostProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().postProcessRollback(execution);
        }
    }

    public static final class MarkInventoryActive implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().updateAaiAROrchStatus(execution, "Active");
        }
    }

    public static final class MarkInventoryCreated implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().updateAaiAROrchStatus(execution, "Created");
        }
    }

    public static final class PrepareQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().preProcessSDNCGet(execution);
        }
    }

    public static final class ValidateQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().validateSDNCResp(execution,
                    (String) execution.getVariable("sdncGetResponse"), "get");
        }
    }

    public static final class GenerateOutputs implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().generateOutputs(execution);
        }
    }

    public static final class LoadServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().getServiceInstance(execution);
        }
    }

    public static final class LoadParentServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateAllottedResourceBRG().getParentServiceInstance(execution);
        }
    }
}
