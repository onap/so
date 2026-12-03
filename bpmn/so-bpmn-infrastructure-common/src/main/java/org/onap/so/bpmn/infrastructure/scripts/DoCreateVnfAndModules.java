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

import static org.apache.commons.lang3.StringUtils.isBlank;
import com.google.common.util.concurrent.Uninterruptibles;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.CatalogDbUtils;
import org.onap.so.bpmn.common.scripts.CatalogDbUtilsFactory;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ModuleResource;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.DecomposeJsonUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.infrastructure.aai.groovyflows.AAICreateResources;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Coordinates creation of a macro VNF and its base and add-on modules. */
public class DoCreateVnfAndModules extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateVnfAndModules.class);
    private static final String VNF_AND_MODULES = "VNFANDMODULES";
    private static final String ADD_ON_COUNT = "numOfCreatedAddOnModules";

    private String prefix = "DCVAM_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);
    private CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        setBasicDBAuthHeader(execution, execution.getVariable("isDebugLogEnabled"));
        try {
            String requestId = text(execution, "msoRequestId");
            execution.setVariable("requestId", requestId);
            execution.setVariable("mso-request-id", requestId);
            execution.setVariable("CREVI_vnfName", text(execution, "vnfName"));
            execution.setVariable("source", "VID");

            String id = text(execution, "testVnfId");
            if (isBlank(id)) {
                id = text(execution, "vnfId");
            }
            execution.setVariable("vnfId", isBlank(id) ? UUID.randomUUID().toString() : id);
            execution.setVariable("aLaCarte", false);

            RollbackData rollback = rollbackData(execution, "rollbackData");
            if (rollback == null) {
                rollback = new RollbackData();
            }
            Object test = execution.getVariable("isTest");
            if (test == null || Boolean.FALSE.equals(test)) {
                execution.setVariable("isBaseVfModule", "true");
            }
            execution.setVariable(ADD_ON_COUNT, 0);
            rollback.put(VNF_AND_MODULES, ADD_ON_COUNT, "0");
            execution.setVariable("rollbackData", rollback);

            String delay = text(execution, "delayMS");
            long milliseconds = delay == null || delay.isEmpty() ? 20000 : Long.parseLong(delay);
            if (milliseconds > 0) {
                Uninterruptibles.sleepUninterruptibly(milliseconds, TimeUnit.MILLISECONDS);
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            logger.debug("Error in DoCreateVnfAndModules preProcessRequest", ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DoCreateVnf PreProcessRequest");
        }
    }

    public void queryCatalogDB(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            VnfResource vnf = findVnfResource(execution);
            if (vnf == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "Internal Error - Occured in DoCreateVnf queryCatalogDB, vnf is null");
            }
            execution.setVariable("vnfResourceDecomposition", vnf);

            List<ModuleResource> modules = vnf.getAllVfModuleObjects();
            if (modules == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "Internal Error - Occured in DoCreateVnf queryCatalogDB, vf modules are empty");
            }

            ModuleResource base = null;
            for (ModuleResource module : modules) {
                if (module.getIsBase()) {
                    setModuleVariables(execution, "base", module);
                    base = module;
                    break;
                }
            }

            List<ModuleResource> addOns = new ArrayList<>(modules);
            ModuleResource selectedBase = base;
            addOns.removeIf(module -> Objects.equals(module, selectedBase));
            execution.setVariable("addOnModules", addOns);
            execution.setVariable("addOnModulesToDeploy", addOns.size());
            execution.setVariable("addOnModulesDeployed", 0);
        } catch (Exception ex) {
            logger.debug("Error in DoCreateVnfAndModules queryCatalogDB", ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DoCreateVnfAndModules QueryCatalogDB Process");
        }

        execution.setVariable("baseVfModuleId", UUID.randomUUID().toString());
        if ("testRequestId123".equals(execution.getVariable("requestId"))) {
            execution.setVariable("vnfId", "skask");
        }
    }

    private VnfResource findVnfResource(DelegateExecution execution) throws Exception {
        ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        if (decomposition == null) {
            String model = text(execution, "vnfModelInfo");
            String customization = Objects.toString(JsonUtils.getJsonValueForKey(model, "modelCustomizationUuid"), "");
            JSONArray vnfs = catalogDbUtils.getAllVnfsByVnfModelCustomizationUuid(execution, customization, "v1");
            return DecomposeJsonUtil.jsonToVnfResource(vnfs.getJSONObject(0).toString());
        }

        List<VnfResource> vnfs = decomposition.getVnfResources();
        if (vnfs == null) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DoCreateVnf queryCatalogDB, vnfs are empty");
        }
        VnfResource vnf = vnfs.get(0);
        vnf.constructVnfType(decomposition.getModelInfo().getModelName());
        execution.setVariable("vnfType", vnf.getVnfType());
        return vnf;
    }

    private void setModuleVariables(DelegateExecution execution, String group, ModuleResource module) {
        ModelInfo model = module.getModelInfo();
        String id = model.getModelInvariantUuid();
        execution.setVariable(group + "VfModuleModelInfo", JsonUtils.getJsonValue(model.toString(), "modelInfo"));
        execution.setVariable(group + "VfModuleLabel", module.getVfModuleLabel());
        execution.setVariable(group + "PersonaModelId", id);
        execution.setVariable(group + "VfModuleName", getPredefinedVfModuleName(execution, id));
    }

    public void preProcessAddOnModule(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            List<?> modules = (List<?>) execution.getVariable("addOnModules");
            ModuleResource module = (ModuleResource) modules.get(count(execution, "addOnModulesDeployed"));

            execution.setVariable("addOnVfModuleId", UUID.randomUUID().toString());
            execution.setVariable("isBaseVfModule", "false");
            execution.setVariable("instancesOfThisModuleDeployed", 0);
            setModuleVariables(execution, "addOn", module);
            execution.setVariable("initialCount", module.getInitialCount());
        } catch (Exception ex) {
            fail(execution, "preProcessAddOnModule", ex);
        }
    }

    public void postProcessAddOnModule(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            execution.setVariable("addOnModulesDeployed", count(execution, "addOnModulesDeployed") + 1);
        } catch (Exception ex) {
            fail(execution, "postProcessAddOnModule", ex);
        }
    }

    public void validateBaseModule(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            RollbackData child = rollbackData(execution, "DCVAM_baseRollbackData");
            RollbackData rollback = rollbackData(execution, "rollbackData");
            copyModuleRollback(child, rollback, "VFMODULE_BASE");
            execution.setVariable("rollbackData", rollback);
        } catch (Exception ex) {
            fail(execution, "validateBaseModule", ex);
        }
    }

    public void validateAddOnModule(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            int deployed = count(execution, "instancesOfThisModuleDeployed");
            int created = count(execution, ADD_ON_COUNT) + 1;
            RollbackData child = rollbackData(execution, "DCVAM_addOnRollbackData");
            RollbackData rollback = rollbackData(execution, "rollbackData");
            copyModuleRollback(child, rollback, "VFMODULE_ADDON_" + created);

            execution.setVariable("DCVAM_addOnRollbackData", null);
            execution.setVariable("instancesOfThisModuleDeployed", deployed + 1);
            execution.setVariable(ADD_ON_COUNT, created);
            rollback.put(VNF_AND_MODULES, ADD_ON_COUNT, String.valueOf(created));
            execution.setVariable("rollbackData", rollback);
        } catch (Exception ex) {
            fail(execution, "preProcessAddOnModule", ex);
        }
    }

    private void copyModuleRollback(RollbackData child, RollbackData parent, String target) {
        Map<String, Serializable> module = child.get("VFMODULE");
        if (module != null) {
            module.forEach((name, value) -> parent.put(target, String.valueOf(name), String.valueOf(value)));
        }
    }

    public void preProcessRollback(DelegateExecution execution) {
        try {
            Object error = execution.getVariable("WorkflowException");
            if (error instanceof WorkflowException) {
                execution.setVariable("prevWorkflowException", error);
            }
        } catch (Exception ex) {
            logger.debug("Exception in preProcessRollback", ex);
        }
    }

    public void postProcessRollback(DelegateExecution execution) {
        try {
            Object error = execution.getVariable("prevWorkflowException");
            if (error instanceof WorkflowException) {
                execution.setVariable("WorkflowException", error);
            }
            execution.setVariable("rollbackData", null);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            logger.debug("Exception in postProcessRollback", ex);
        }
    }

    public void createPlatform(DelegateExecution execution) {
        String platform = text(execution, "platformName");
        String vnfId = text(execution, "vnfId");
        if (!isBlank(platform)) {
            try {
                new AAICreateResources().createAAIPlatform(platform, vnfId);
            } catch (Exception ex) {
                logger.debug("Exception in createPlatform", ex);
            }
        }
    }

    public void createLineOfBusiness(DelegateExecution execution) {
        String line = text(execution, "lineOfBusiness");
        String vnfId = text(execution, "vnfId");
        if (!isBlank(line)) {
            try {
                new AAICreateResources().createAAILineOfBusiness(line, vnfId);
            } catch (Exception ex) {
                logger.debug("Exception in createLineOfBusiness", ex);
            }
        }
    }

    public String getPredefinedVfModuleName(DelegateExecution execution, String modelInvariantId) {
        Map<?, ?> names = (Map<?, ?>) execution.getVariable("vfModuleNames");
        return names == null ? null : Objects.toString(names.get(modelInvariantId), null);
    }

    private void fail(DelegateExecution execution, String stage, Exception cause) {
        logger.debug("Exception in {}", stage, cause);
        exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                "Error Occurred during " + stage + " Method:\n" + cause.getMessage());
    }

    private static String text(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static RollbackData rollbackData(DelegateExecution execution, String name) {
        return (RollbackData) execution.getVariable(name);
    }

    private static int count(DelegateExecution execution, String name) {
        return ((Number) execution.getVariable(name)).intValue();
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    public VidUtils getVidUtils() {
        return vidUtils;
    }

    public void setVidUtils(VidUtils vidUtils) {
        this.vidUtils = vidUtils;
    }

    public CatalogDbUtils getCatalogDbUtils() {
        return catalogDbUtils;
    }

    public void setCatalogDbUtils(CatalogDbUtils catalogDbUtils) {
        this.catalogDbUtils = catalogDbUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModules().preProcessRequest(execution);
        }
    }

    public static final class ValidateAddOnModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModules().validateAddOnModule(execution);
        }
    }

    public static final class PreProcessAddOnModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModules().preProcessAddOnModule(execution);
        }
    }

    public static final class QueryCatalogDB implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModules().queryCatalogDB(execution);
        }
    }

    public static final class ValidateBaseModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModules().validateBaseModule(execution);
        }
    }

    public static final class PreProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModules().preProcessRollback(execution);
        }
    }

    public static final class PostProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModules().postProcessRollback(execution);
        }
    }

    public static final class PostProcessAddOnModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModules().postProcessAddOnModule(execution);
        }
    }

    public static final class CreatePlatform implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModules().createPlatform(execution);
        }
    }

    public static final class CreateLineOfBusiness implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModules().createLineOfBusiness(execution);
        }
    }
}
