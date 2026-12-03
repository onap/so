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

package org.onap.so.bpmn.common.scripts;

import java.util.List;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.VfModule;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DeleteAAIVfModule extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DeleteAAIVfModule.class);
    private Object prefix = "DAAIVfMod_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        execution.setVariable("DAAIVfMod_vnfId", null);
        execution.setVariable("DAAIVfMod_vnfName", null);
        execution.setVariable("DAAIVfMod_genVnfRsrcVer", null);
        execution.setVariable("DAAIVfMod_vfModuleId", null);
        execution.setVariable("DAAIVfMod_vfModRsrcVer", null);
        execution.setVariable("DAAIVfMod_moduleExists", false);
        execution.setVariable("DAAIVfMod_isBaseModule", false);
        execution.setVariable("DAAIVfMod_isLastModule", false);
        execution.setVariable("DAAIVfMod_queryGenericVnfResponseCode", null);
        execution.setVariable("DAAIVfMod_queryGenericVnfResponse", "");
        execution.setVariable("DAAIVfMod_parseModuleResponse", "");
        execution.setVariable("DAAIVfMod_deleteGenericVnfResponseCode", null);
        execution.setVariable("DAAIVfMod_deleteGenericVnfResponse", "");
        execution.setVariable("DAAIVfMod_deleteVfModuleResponseCode", null);
        execution.setVariable("DAAIVfMod_deleteVfModuleResponse", "");
    }

    public void preProcessRequest(DelegateExecution execution) {
        Object request = execution.getVariable("DeleteAAIVfModuleRequest");
        initProcessVariables(execution);
        execution.setVariable("DAAIVfMod_vnfId", utils.getNodeText(request, "vnf-id"));
        execution.setVariable("DAAIVfMod_vfModuleId", utils.getNodeText(request, "vf-module-id"));
    }

    public void queryAAIForGenericVnf(DelegateExecution execution) {
        String vnfId = (String) execution.getVariable("DAAIVfMod_vnfId");
        try {
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId));
            Optional<GenericVnf> vnf = getAAIClient().get(GenericVnf.class, uri.depth(Depth.ONE));
            if (vnf.isPresent()) {
                execution.setVariable("DAAIVfMod_queryGenericVnfResponseCode", 200);
                execution.setVariable("DAAIVfMod_queryGenericVnfResponse", vnf.get());
            } else {
                execution.setVariable("DAAIVfMod_queryGenericVnfResponseCode", 404);
                execution.setVariable("DAAIVfMod_queryGenericVnfResponse", "Vnf Not Found!");
            }
        } catch (Exception error) {
            execution.setVariable("DAAIVfMod_queryGenericVnfResponse", "AAI GET Failed:" + error.getMessage());
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000,
                    "Internal Error - Occured during queryAAIForGenericVnf");
        }
    }

    public void deleteGenericVnf(DelegateExecution execution) {
        try {
            String id = (String) execution.getVariable("DAAIVfMod_vnfId");
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(id));
            getAAIClient().delete(uri);
            execution.setVariable("DAAIVfMod_deleteGenericVnfResponseCode", 200);
            execution.setVariable("DAAIVfMod_deleteGenericVnfResponse", "Vnf Deleted");
        } catch (Exception error) {
            logger.debug("Exception occurred while executing AAI DELETE", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000,
                    "Internal Error - Occured during deleteGenericVnf");
        }
    }

    public void deleteVfModule(DelegateExecution execution) {
        try {
            String vnfId = (String) execution.getVariable("DAAIVfMod_vnfId");
            String moduleId = (String) execution.getVariable("DAAIVfMod_vfModuleId");
            AAIResourceUri uri = AAIUriFactory
                    .createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId).vfModule(moduleId));
            getAAIClient().delete(uri);
            execution.setVariable("DAAIVfMod_deleteVfModuleResponseCode", 200);
            execution.setVariable("DAAIVfMod_deleteVfModuleResponse", "Vf Module Deleted");
        } catch (Exception error) {
            logger.debug("Exception occurred while executing AAI DELETE", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000,
                    "Internal Error - Occured during deleteVfModule");
        }
    }

    public void parseForVfModule(DelegateExecution execution) {
        GenericVnf vnf = (GenericVnf) execution.getVariable("DAAIVfMod_queryGenericVnfResponse");
        Object moduleId = execution.getVariable("DAAIVfMod_vfModuleId");
        execution.setVariable("DAAIVfMod_genVnfRsrcVer", vnf.getResourceVersion());
        execution.setVariable("DAAIVfMod_moduleExists", false);
        execution.setVariable("DAAIVfMod_isBaseModule", false);
        execution.setVariable("DAAIVfMod_isLastModule", false);
        if (vnf.getVfModules() != null) {
            List<VfModule> modules = vnf.getVfModules().getVfModule();
            Optional<VfModule> match = modules.stream()
                    .filter(module -> module.getVfModuleId() != null && module.getVfModuleId().equals(moduleId))
                    .findFirst();
            if (match.isPresent()) {
                VfModule module = match.get();
                execution.setVariable("DAAIVfMod_moduleExists", true);
                execution.setVariable("DAAIVfMod_vfModRsrcVer", module.getResourceVersion());
                boolean base = Boolean.TRUE.equals(module.isIsBaseVfModule());
                boolean last = modules.size() == 1;
                String description = base
                        ? (last ? "is Base Module and Last Module" : "is Base Module, not Last Module")
                        : (last ? "is Not Base Module, is Last Module" : "is Not Base Module and Not Last Module");
                execution.setVariable("DAAIVfMod_parseModuleResponse", "Found Vf Module Id " + moduleId
                        + " for Generic Vnf Id " + execution.getVariable("DAAIVfMod_vnfId") + ": " + description);
                if (base) {
                    execution.setVariable("DAAIVfMod_isBaseModule", true);
                }
                if (last) {
                    execution.setVariable("DAAIVfMod_isLastModule", true);
                }
            }
        }
        if (Boolean.FALSE.equals(execution.getVariable("DAAIVfMod_moduleExists"))) {
            execution.setVariable("DAAIVfMod_parseModuleResponse", "Vf Module Id " + moduleId
                    + " does not exist for Generic Vnf Id " + execution.getVariable("DAAIVfMod_vnfName"));
        }
    }

    public void parseForResourceVersion(DelegateExecution execution) {
        GenericVnf vnf = (GenericVnf) execution.getVariable("DAAIVfMod_queryGenericVnfResponse");
        execution.setVariable("DAAIVfMod_genVnfRsrcVer", vnf.getResourceVersion());
    }

    public void handleAAIQueryFailure(DelegateExecution execution) {
        Object status = execution.getVariable("DAAIVfMod_queryGenericVnfResponseCode");
        String message = (String) execution.getVariable("DAAIVfMod_queryGenericVnfResponse");
        logger.error(LoggingAnchor.FOUR, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                "Error occurred attempting to query AAI, Response Code " + status + ", Error Response " + message,
                "BPMN", ErrorCode.UnknownError.getValue());
        exceptionUtil.buildAndThrowWorkflowException(execution, Integer.valueOf(404).equals(status) ? 1002 : 5000,
                message);
    }

    public void handleDeleteVfModuleFailure(DelegateExecution execution) {
        Object status = execution.getVariable("DAAIVfMod_deleteVfModuleResponseCode");
        String message;
        int code;
        if (status != null && !Integer.valueOf(200).equals(status)) {
            message = (String) execution.getVariable("DAAIVfMod_deleteVfModuleResponse");
            code = 5000;
        } else if ((Boolean.TRUE.equals(execution.getVariable("DAAIVfMod_isBaseModule"))
                && Boolean.FALSE.equals(execution.getVariable("DAAIVfMod_isLastModule")))
                || Boolean.FALSE.equals(execution.getVariable("DAAIVfMod_moduleExists"))) {
            message = (String) execution.getVariable("DAAIVfMod_parseModuleResponse");
            code = 1002;
        } else {
            message = "Unknown error occurred during DeleteAAIVfModule flow";
            code = 2000;
        }
        logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                "Error occurred during DeleteAAIVfModule flow", "BPMN", ErrorCode.UnknownError.getValue(), message);
        exceptionUtil.buildAndThrowWorkflowException(execution, code, message);
    }

    public void handleDeleteGenericVnfFailure(DelegateExecution execution) {
        String message = (String) execution.getVariable("DAAIVfMod_deleteGenericVnfResponse");
        logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                "AAI error occurred deleting the Generic Vnf", "BPMN", ErrorCode.UnknownError.getValue(), message);
        exceptionUtil.buildAndThrowWorkflowException(execution, 5000, message);
    }


    public Object getPrefix() {
        return prefix;
    }

    public void setPrefix(Object prefix) {
        this.prefix = prefix;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public static final class HandleQueryFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteAAIVfModule().handleAAIQueryFailure(execution);
        }
    }

    public static final class ParseModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteAAIVfModule().parseForVfModule(execution);
        }
    }

    public static final class DeleteVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteAAIVfModule().deleteVfModule(execution);
        }
    }

    public static final class HandleModuleDeleteFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteAAIVfModule().handleDeleteVfModuleFailure(execution);
        }
    }

    public static final class QueryVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteAAIVfModule().queryAAIForGenericVnf(execution);
        }
    }

    public static final class HandleVnfDeleteFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteAAIVfModule().handleDeleteGenericVnfFailure(execution);
        }
    }

    public static final class DeleteGenericVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteAAIVfModule().deleteGenericVnf(execution);
        }
    }

    public static final class ParseResourceVersion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteAAIVfModule().parseForResourceVersion(execution);
        }
    }

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteAAIVfModule().preProcessRequest(execution);
        }
    }
}
