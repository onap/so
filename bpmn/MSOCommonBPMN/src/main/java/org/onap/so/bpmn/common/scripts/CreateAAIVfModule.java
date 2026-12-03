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

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.GenericVnfs;
import org.onap.aai.domain.yang.VfModule;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.db.catalog.beans.OrchestrationStatus;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CreateAAIVfModule extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(CreateAAIVfModule.class);
    private Object prefix = "CAAIVfMod_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        for (String variable : List.of("vnfId", "vnfName", "vnfType", "serviceId", "personaId", "personaVer",
                "modelCustomizationId", "vnfPersonaId", "vnfPersonaVer", "moduleName", "moduleModelName",
                "genericVnfGetEndpoint", "genericVnfPutEndpoint", "aaiNamespace", "vnfNameFromAAI",
                "queryGenericVnfResponseCode", "createGenericVnfResponseCode", "createVfModuleResponseCode",
                "deleteGenericVnfResponseCode", "deleteVfModuleResponseCode")) {
            execution.setVariable("CAAIVfMod_" + variable, null);
        }
        for (String flag : List.of("isBaseVfModule", "newGenericVnf", "moduleExists", "baseModuleConflict")) {
            execution.setVariable("CAAIVfMod_" + flag, false);
        }
        for (String variable : List.of("queryGenericVnfResponse", "createGenericVnfResponse", "createVfModuleResponse",
                "parseModuleResponse", "deleteGenericVnfResponse", "deleteVfModuleResponse")) {
            execution.setVariable("CAAIVfMod_" + variable, "");
        }
        execution.setVariable("CreateAAIVfModuleResponse", "");
        execution.setVariable("RollbackData", null);
    }

    public void preProcessRequest(DelegateExecution execution) {
        initProcessVariables(execution);
        String id = variable(execution, "vnfId");
        if (id == null || id.isEmpty()) {
            execution.setVariable("CAAIVfMod_newGenericVnf", true);
            execution.setVariable("CAAIVfMod_vnfId", "");
        } else {
            execution.setVariable("CAAIVfMod_vnfId", id);
        }
        execution.setVariable("CAAIVfMod_vnfName", execution.getVariable("vnfName"));
        copyOptional(execution, "vnfType", "vnfType");
        execution.setVariable("CAAIVfMod_serviceId", execution.getVariable("serviceId"));
        copyOptional(execution, "personaModelId", "personaId");
        copyOptional(execution, "personaModelVersion", "personaVer");
        copyOptional(execution, "modelCustomizationId", "modelCustomizationId");
        copyOptional(execution, "vnfPersonaModelId", "vnfPersonaId");
        copyOptional(execution, "vnfPersonaModelVersion", "vnfPersonaVer");
        execution.setVariable("CAAIVfMod_isBaseVfModule", "true".equals(variable(execution, "isBaseVfModule")));
        execution.getVariable("isVidRequest");
        execution.setVariable("CAAIVfMod_moduleName", execution.getVariable("vfModuleName"));
        execution.setVariable("CAAIVfMod_moduleModelName", execution.getVariable("vfModuleModelName"));
        execution.setVariable("CAAIVfMod_aaiNamespace", new AaiUtil(this).getNamespace());
    }

    private static void copyOptional(DelegateExecution execution, String input, String output) {
        execution.setVariable("CAAIVfMod_" + output, StringUtils.defaultString(variable(execution, input)));
    }

    public void queryAAIForGenericVnf(DelegateExecution execution) {
        String id = variable(execution, "CAAIVfMod_vnfId");
        String name = variable(execution, "CAAIVfMod_vnfName");
        Optional<GenericVnf> result;
        if (id == null || id.isEmpty()) {
            AAIPluralResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnfs())
                    .queryParam("vnf-name", name).depth(Depth.ONE);
            result = getAAIClient().getFirst(GenericVnfs.class, GenericVnf.class, uri);
        } else {
            result = getAAIClient().get(GenericVnf.class,
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(id)));
        }
        try {
            if (result.isPresent()) {
                execution.setVariable("CAAIVfMod_queryGenericVnfResponseCode", 200);
                execution.setVariable("CAAIVfMod_queryGenericVnfResponse", result.get());
            } else {
                execution.setVariable("CAAIVfMod_queryGenericVnfResponseCode", 404);
                execution.setVariable("CAAIVfMod_queryGenericVnfResponse", "Generic Vnf not Found!");
            }
        } catch (Exception error) {
            logger.debug("Exception occurred while executing AAI GET", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000,
                    "Internal Error - Occured in queryAAIForGenericVnf.");
        }
    }

    public void processAAIGenericVnfQuery(DelegateExecution execution) {
        Object status = execution.getVariable("CAAIVfMod_queryGenericVnfResponseCode");
        if (Integer.valueOf(404).equals(status) && variable(execution, "CAAIVfMod_vnfId").isEmpty()) {
            logger.debug("New Generic VNF requested and it does not already exist");
        } else if (Integer.valueOf(200).equals(status)) {
            if (variable(execution, "CAAIVfMod_vnfId").isEmpty()) {
                execution.setVariable("CAAIVfMod_queryGenericVnfResponse",
                        "Invalid request for new Generic VNF which already exists, Vnf Name="
                                + execution.getVariable("CAAIVfMod_vnfName"));
            }
        } else {
            execution.setVariable("CAAIVfMod_createVfModuleResponse",
                    "Invalid request for Add-on Module requested for non-existant Generic VNF, VNF Id="
                            + execution.getVariable("CAAIVfMod_vnfId"));
        }
    }

    public void createGenericVnf(DelegateExecution execution) {
        String id = UUID.randomUUID().toString();
        execution.setVariable("CAAIVfMod_vnfId", id);
        GenericVnf vnf = new GenericVnf();
        vnf.setVnfId(id);
        vnf.setVnfName(variable(execution, "CAAIVfMod_vnfName"));
        vnf.setVnfType(variable(execution, "CAAIVfMod_vnfType"));
        vnf.setServiceId(variable(execution, "CAAIVfMod_serviceId"));
        vnf.setOrchestrationStatus(OrchestrationStatus.ACTIVE.toString());
        vnf.setModelInvariantId(variable(execution, "CAAIVfMod_vnfPersonaId"));
        vnf.setModelVersionId(variable(execution, "CAAIVfMod_vnfPersonaVer"));
        try {
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(id));
            getAAIClient().create(uri, vnf);
            execution.setVariable("CAAIVfMod_createGenericVnfResponseCode", 201);
            execution.setVariable("CAAIVfMod_createGenericVnfResponse", "Vnf Created");
        } catch (Exception error) {
            logger.debug("Exception occurred while executing AAI PUT", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000,
                    "Internal Error - Occured in createGenericVnf.");
        }
    }

    public void createVfModule(DelegateExecution execution, Boolean isBaseModule) {
        String moduleId = variable(execution, "newVfModuleId");
        if (moduleId == null || moduleId.isEmpty()) {
            moduleId = UUID.randomUUID().toString();
        }
        String vnfId = variable(execution, "CAAIVfMod_vnfId");
        boolean baseModule = Boolean.TRUE.equals(isBaseModule);
        int index = baseModule ? 0
                : getLowestUnusedVfModuleIndexFromAAIVnfResponse(
                        (GenericVnf) execution.getVariable("CAAIVfMod_queryGenericVnfResponse"), execution);

        RollbackData rollbackData = (RollbackData) execution.getVariable("RollbackData");
        if (rollbackData == null) {
            rollbackData = new RollbackData();
        }
        rollbackData.put("VFMODULE", "vnfId", vnfId);
        rollbackData.put("VFMODULE", "vnfName", variable(execution, "CAAIVfMod_vnfName"));
        rollbackData.put("VFMODULE", "isBaseModule", String.valueOf(isBaseModule));
        execution.setVariable("RollbackData", rollbackData);

        VfModule module = new VfModule();
        module.setVfModuleId(moduleId);
        module.setVfModuleName(variable(execution, "CAAIVfMod_moduleName"));
        module.setModelInvariantId(variable(execution, "CAAIVfMod_personaId"));
        module.setModelVersionId(variable(execution, "CAAIVfMod_personaVer"));
        module.setModelCustomizationId(variable(execution, "CAAIVfMod_modelCustomizationId"));
        module.setIsBaseVfModule(isBaseModule);
        module.setOrchestrationStatus(OrchestrationStatus.PENDING_CREATE.toString());
        module.setModuleIndex(index);

        try {
            AAIResourceUri uri = AAIUriFactory
                    .createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId).vfModule(moduleId));
            getAAIClient().create(uri, module);
            execution.setVariable("CAAIVfMod_createVfModuleResponseCode", 201);
            execution.setVariable("CAAIVfMod_createVfModuleResponse", "Vf Module Created");
            rollbackData.put("VFMODULE", "vfModuleId", moduleId);
            rollbackData.put("VFMODULE", "vfModuleName", variable(execution, "CAAIVfMod_moduleName"));
            execution.setVariable("RollbackData", rollbackData);
            execution.setVariable("CreateAAIVfModuleResponse", moduleResponse(execution, baseModule, moduleId, index));
        } catch (Exception error) {
            execution.setVariable("CAAIVfMod_createVfModuleResponseCode", 500);
            execution.setVariable("CAAIVfMod_createVfModuleResponse", error.getMessage());
            logger.debug("Exception occurred while executing AAI PUT", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000,
                    "Internal Error - Occured in createVfModule.");
        }
    }

    private static String moduleResponse(DelegateExecution execution, boolean baseModule, String newModuleId, int index) {
        String vidRequest = variable(execution, "isVidRequest");
        String moduleIndexString = String.valueOf(index);
        if (baseModule && (vidRequest == null || "false".equals(vidRequest))) {
            return """
                    <CreateAAIVfModuleResponse>
                    \t\t\t\t\t\t\t\t\t\t\t<vnf-id>%s</vnf-id>
                    \t\t\t\t\t\t\t\t\t\t\t<vf-module-id>%s</vf-module-id>
                    \t\t\t\t\t\t\t\t\t\t\t<vf-module-index>%s</vf-module-index>
                    \t\t\t\t\t\t\t\t\t\t</CreateAAIVfModuleResponse>
                    """.formatted(MsoUtils.xmlEscape(execution.getVariable("CAAIVfMod_vnfId")), MsoUtils.xmlEscape(newModuleId), MsoUtils.xmlEscape(moduleIndexString)).stripTrailing();
        }
        return """
                    <CreateAAIVfModuleResponse>
                    \t\t\t\t\t\t\t\t\t\t\t<vnf-name>%s</vnf-name>
                    \t\t\t\t\t\t\t\t\t\t\t<vnf-id>%s</vnf-id>
                    \t\t\t\t\t\t\t\t\t\t\t<vf-module-id>%s</vf-module-id>
                    \t\t\t\t\t\t\t\t\t\t\t<vf-module-index>%s</vf-module-index>
                    \t\t\t\t\t\t\t\t\t\t</CreateAAIVfModuleResponse>
                    """.formatted(MsoUtils.xmlEscape(execution.getVariable("CAAIVfMod_vnfNameFromAAI")), MsoUtils.xmlEscape(execution.getVariable("CAAIVfMod_vnfId")), MsoUtils.xmlEscape(newModuleId), MsoUtils.xmlEscape(moduleIndexString)).stripTrailing();
    }

    private int getLowestUnusedVfModuleIndexFromAAIVnfResponse(GenericVnf vnf, DelegateExecution execution) {
        String model = variable(execution, "CAAIVfMod_personaId");
        Set<Integer> indices = new TreeSet<>();
        for (VfModule module : modules(vnf)) {
            String currentModel =
                    vnf.getModelInvariantId() == null ? module.getPersonaModelVersion() : module.getModelInvariantId();
            if (currentModel != null && currentModel.equals(model) && module.getModuleIndex() != null) {
                indices.add(module.getModuleIndex());
            }
        }
        int index = 0;
        for (Integer existing : indices) {
            if (existing != index) {
                break;
            }
            index++;
        }
        return index;
    }

    public void parseForAddOnModule(DelegateExecution execution) {
        GenericVnf vnf = (GenericVnf) execution.getVariable("CAAIVfMod_queryGenericVnfResponse");
        String vnfName = vnf.getVnfName();
        execution.setVariable("CAAIVfMod_vnfNameFromAAI", vnfName);
        String moduleName = variable(execution, "CAAIVfMod_moduleName");
        execution.setVariable("CAAIVfMod_moduleExists", false);
        for (VfModule module : modules(vnf)) {
            if (moduleName != null && moduleName.equals(module.getVfModuleName())) {
                recordExistingName(execution, "CAAIVfMod_moduleExists", moduleName, vnfName);
                break;
            }
        }
        if (Boolean.FALSE.equals(execution.getVariable("CAAIVfMod_moduleExists"))) {
            recordAbsentName(execution, moduleName, vnfName);
        }
    }

    public void parseForBaseModule(DelegateExecution execution) {
        GenericVnf vnf = (GenericVnf) execution.getVariable("CAAIVfMod_queryGenericVnfResponse");
        String vnfName = vnf.getVnfName();
        execution.setVariable("CAAIVfMod_vnfNameFromAAI", vnfName);
        String moduleName = variable(execution, "CAAIVfMod_moduleName");
        execution.setVariable("CAAIVfMod_moduleExists", false);
        List<VfModule> modules = modules(vnf);
        for (VfModule module : modules) {
            if (moduleName != null && moduleName.equals(module.getVfModuleName())) {
                recordExistingName(execution, "CAAIVfMod_baseModuleConflict", moduleName, vnfName);
                break;
            }
        }
        if (!modules.isEmpty() && !Boolean.TRUE.equals(execution.getVariable("CAAIVfMod_baseModuleConflict"))) {
            for (VfModule module : modules) {
                if (Boolean.TRUE.equals(module.isIsBaseVfModule())) {
                    execution.setVariable("CAAIVfMod_baseModuleConflict", true);
                    execution.setVariable("CAAIVfMod_parseModuleResponse",
                            "Base VF Module already exists for Generic VNF " + vnfName);
                    break;
                }
            }
        }
        if (Boolean.FALSE.equals(execution.getVariable("CAAIVfMod_baseModuleConflict"))) {
            recordAbsentName(execution, moduleName, vnfName);
        }
    }

    private static void recordExistingName(DelegateExecution execution, String flag, String module, String vnf) {
        execution.setVariable(flag, true);
        execution.setVariable("CAAIVfMod_parseModuleResponse",
                "VF Module " + module + " already exists for Generic VNF " + vnf);
    }

    private static void recordAbsentName(DelegateExecution execution, String module, String vnf) {
        execution.setVariable("CAAIVfMod_parseModuleResponse",
                "VF Module " + module + " does not exist for Generic VNF " + vnf);
    }

    private static List<VfModule> modules(GenericVnf vnf) {
        return vnf == null || vnf.getVfModules() == null ? Collections.emptyList() : vnf.getVfModules().getVfModule();
    }

    public void handleAAIQueryFailure(DelegateExecution execution) {
        Object status = execution.getVariable("CAAIVfMod_queryGenericVnfResponseCode");
        logger.error(LoggingAnchor.FOUR, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                "Error occurred attempting to query AAI, Response Code " + status + ", Error Response "
                        + execution.getVariable("CAAIVfMod_queryGenericVnfResponse"),
                "BPMN", ErrorCode.UnknownError.getValue());
        exceptionUtil.buildAndThrowWorkflowException(execution, ((Number) status).intValue(),
                "Error occurred attempting to query AAI");
    }

    public void handleCreateVfModuleFailure(DelegateExecution execution) {
        Object createVnfStatus = execution.getVariable("CAAIVfMod_createGenericVnfResponseCode");
        Object vnfQueryResponse = execution.getVariable("CAAIVfMod_queryGenericVnfResponse");
        String message;
        int code;
        if (createVnfStatus != null && !isOneOf(createVnfStatus, 200, 201)) {
            message = variable(execution, "CAAIVfMod_createGenericVnfResponse");
            code = 5000;
        } else if ((vnfQueryResponse != null && Boolean.TRUE.equals(execution.getVariable("CAAIVfMod_newGenericVnf")))
                || (Integer.valueOf(404).equals(execution.getVariable("CAAIVfMod_queryGenericVnfResponseCode"))
                        && Boolean.FALSE.equals(execution.getVariable("CAAIVfMod_newGenericVnf")))) {
            message = (String) vnfQueryResponse;
            code = 1002;
        } else if (execution.getVariable("CAAIVfMod_createVfModuleResponseCode") != null) {
            message = variable(execution, "CAAIVfMod_createVfModuleResponse");
            code = 5000;
        } else if (Boolean.TRUE.equals(execution.getVariable("CAAIVfMod_moduleExists"))
                || Boolean.TRUE.equals(execution.getVariable("CAAIVfMod_baseModuleConflict"))) {
            message = variable(execution, "CAAIVfMod_parseModuleResponse");
            code = 1002;
        } else {
            message = "Unknown error occurred during CreateAAIVfModule flow";
            code = 2000;
        }
        logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                "Error occurred during CreateAAIVfModule flow", "BPMN", ErrorCode.UnknownError.getValue(), message);
        exceptionUtil.buildAndThrowWorkflowException(execution, code, message);
    }

    private static String variable(DelegateExecution execution, String name) {
        return (String) execution.getVariable(name);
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
            new CreateAAIVfModule().handleAAIQueryFailure(execution);
        }
    }

    public static final class ProcessQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModule().processAAIGenericVnfQuery(execution);
        }
    }

    public static final class HandleModuleCreateFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModule().handleCreateVfModuleFailure(execution);
        }
    }

    public static final class ParseAddon implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModule().parseForAddOnModule(execution);
        }
    }

    public static final class CreateAddon implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModule().createVfModule(execution, false);
        }
    }

    public static final class QueryVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModule().queryAAIForGenericVnf(execution);
        }
    }

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModule().preProcessRequest(execution);
        }
    }

    public static final class CreateGenericVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModule().createGenericVnf(execution);
        }
    }

    public static final class CreateBase implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModule().createVfModule(execution, true);
        }
    }

    public static final class ParseBase implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModule().parseForBaseModule(execution);
        }
    }
}
