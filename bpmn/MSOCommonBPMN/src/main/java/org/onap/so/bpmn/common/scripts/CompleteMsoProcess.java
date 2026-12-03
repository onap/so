/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

import static org.apache.commons.lang3.StringUtils.isBlank;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.db.request.beans.InfraActiveRequests;
import org.onap.so.db.request.client.RequestsDbClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CompleteMsoProcess extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(CompleteMsoProcess.class);
    private static final String REQUEST = "CompleteMsoProcessRequest";
    private static final String REQUEST_ID = "CMSO_request_id";
    private static final String DATABASE_ENDPOINT = "mso.adapters.requestDb.endpoint";

    // Deployed Groovy scripts can access this property by its original spelling.
    private String Prefix = "CMSO_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        try {
            Object xml = execution.getVariable(REQUEST);
            logger.debug("CompleteMsoProcess Request: {}", xml);
            execution.setVariable("CMSO_mso-bpel-name", utils.getNodeText(xml, "mso-bpel-name"));

            if (Boolean.TRUE.equals(utils.nodeExists(xml, "request-information"))) {
                throw new BpmnError("500", "CompleteMsoProcess subflow does not support this request type.");
            }
            if (Boolean.TRUE.equals(utils.nodeExists(xml, "request-id"))) {
                execution.setVariable(REQUEST_ID, utils.getNodeText(xml, "request-id"));
            }
        } catch (BpmnError error) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, error.getMessage());
        } catch (Exception ex) {
            logger.debug("Exception during CompleteMsoProcess preprocessing", ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2000, "Internal Error - Occured in preprocess");
        }
    }

    public void updateInfraRequestDB(DelegateExecution execution) {
        try {
            Object xml = execution.getVariable(REQUEST);
            String statusMessage = Boolean.TRUE.equals(utils.nodeExists(xml, "status-message"))
                    ? (String) utils.getNodeText(xml, "status-message")
                    : "Resource Completed Successfully";
            RequestsDbClient dbClient = getDbClient();
            CharSequence requestIdentifier = (CharSequence) execution.getVariable(REQUEST_ID);
            String requestId = requestIdentifier == null ? null : requestIdentifier.toString();

            InfraActiveRequests infraRequest =
                    dbClient.getInfraActiveRequests(requestId, UrnPropertiesReader.getSoBasicAuthHeader(execution),
                            UrnPropertiesReader.getVariable(DATABASE_ENDPOINT));
            if (infraRequest == null) {
                infraRequest = new InfraActiveRequests();
                infraRequest.setRequestId(requestId);
            }
            infraRequest.setLastModifiedBy("BPMN");
            infraRequest.setStatusMessage(statusMessage);
            infraRequest.setRequestStatus("COMPLETE");
            infraRequest.setProgress(100L);
            setResourceIdentifier(xml, infraRequest);

            dbClient.updateInfraActiveRequests(infraRequest, UrnPropertiesReader.getSoBasicAuthHeader(execution),
                    UrnPropertiesReader.getVariable(DATABASE_ENDPOINT));
        } catch (Exception ex) {
            logger.error("Internal error while updating request db", ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2000,
                    "Internal Error - Occured in update infra request db");
        }
    }

    private void setResourceIdentifier(Object xml, InfraActiveRequests infraRequest) {
        if (Boolean.TRUE.equals(utils.nodeExists(xml, "vnfId"))) {
            infraRequest.setVnfId((String) utils.getNodeText(xml, "vnfId"));
        } else if (Boolean.TRUE.equals(utils.nodeExists(xml, "networkId"))) {
            infraRequest.setNetworkId((String) utils.getNodeText(xml, "networkId"));
        } else if (Boolean.TRUE.equals(utils.nodeExists(xml, "configurationId"))) {
            infraRequest.setConfigurationId((String) utils.getNodeText(xml, "configurationId"));
        } else if (Boolean.TRUE.equals(utils.nodeExists(xml, "serviceInstanceId"))) {
            infraRequest.setServiceInstanceId((String) utils.getNodeText(xml, "serviceInstanceId"));
        } else if (Boolean.TRUE.equals(utils.nodeExists(xml, "vfModuleId"))) {
            infraRequest.setVfModuleId((String) utils.getNodeText(xml, "vfModuleId"));
        } else if (Boolean.TRUE.equals(utils.nodeExists(xml, "volumeGroupId"))) {
            infraRequest.setVolumeGroupId((String) utils.getNodeText(xml, "volumeGroupId"));
        } else if (Boolean.TRUE.equals(utils.nodeExists(xml, "pnfName"))) {
            infraRequest.setPnfName((String) utils.getNodeText(xml, "pnfName"));
        }
    }

    protected RequestsDbClient getDbClient() {
        return new RequestsDbClient();
    }

    public String getPrefix() {
        return Prefix;
    }

    public void setPrefix(String prefix) {
        this.Prefix = prefix;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CompleteMsoProcess().preProcessRequest(execution);
        }
    }

    public static final class UpdateInfraRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CompleteMsoProcess().updateInfraRequestDB(execution);
        }
    }
}
