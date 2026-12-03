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

import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.xml.XmlTool;

public class CreateNetworkInstance extends NetworkInstanceLifecycle {
    private static final String FAILED_DB_REQUEST =
            "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
                    + "\t\t\t\t\t\t<soapenv:Header/>\n" + "\t\t\t\t\t\t<soapenv:Body>\n"
                    + "\t\t\t\t\t\t\t<ns:updateInfraRequest xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "\t\t\t\t\t\t\t\t<requestId>%s</requestId>\n"
                    + "\t\t\t\t\t\t\t\t<lastModifiedBy>BPMN</lastModifiedBy>\n"
                    + "\t\t\t\t\t\t\t\t<statusMessage>%s</statusMessage>\n"
                    + "\t\t\t\t\t\t\t\t<responseBody></responseBody>\n"
                    + "\t\t\t\t\t\t\t\t<requestStatus>FAILED</requestStatus>\n"
                    + "\t\t\t\t\t\t\t\t<vnfOutputs>&lt;network-id&gt;%s&lt;/network-id&gt;&lt;network-name&gt;%s&lt;/network-names&gt;</vnfOutputs>\n"
                    + "\t\t\t\t\t\t\t</ns:updateInfraRequest>\n" + "\t\t\t\t\t   \t</soapenv:Body>\n"
                    + "\t\t\t\t\t   </soapenv:Envelope>";

    public CreateNetworkInstance() {
        super("CreateNetworkInstance", "CRENI_", Action.CREATE);
    }

    public void prepareDBRequestError(DelegateExecution execution) {
        execution.setVariable("prefix", getPrefix());
        try {
            setBasicDBAuthHeader(execution, execution.getVariable("isDebugLogEnabled"));
            Object error = execution.getVariable("WorkflowException");
            String message = error instanceof WorkflowException ? ((WorkflowException) error).getErrorMessage() : "";
            String requestId = stringVariable(execution, getPrefix() + "requestId");
            String networkId = Objects.toString(execution.getVariable("networkId"), "");
            String networkName = Objects.toString(execution.getVariable("networkName"), "");
            String request = FAILED_DB_REQUEST.formatted(XmlTool.encode(requestId), XmlTool.encode(message),
                    XmlTool.encode(networkId), XmlTool.encode(networkName));
            execution.setVariable(getPrefix() + "createDBRequest", request);
        } catch (Exception ex) {
            exceptionUtil.buildWorkflowException(execution, 7000,
                    " Bpmn error encountered in CreateNetworkInstance flow. prepareDBRequestError() - "
                            + ex.getMessage());
        }
    }

    public void processRollbackData(DelegateExecution execution) {
        execution.getVariable("isDebugLogEnabled");
        execution.setVariable("prefix", getPrefix());
    }

    public static final class ProcessJavaException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateNetworkInstance().processJavaException(execution);
        }
    }

    public static final class PostProcessResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateNetworkInstance().postProcessResponse(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateNetworkInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareCompletion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateNetworkInstance().prepareCompletion(execution);
        }
    }

    public static final class PrepareDBRequestError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateNetworkInstance().prepareDBRequestError(execution);
        }
    }

    public static final class BuildErrorResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateNetworkInstance().buildErrorResponse(execution);
        }
    }

    public static final class GetNetworkModelInfo implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateNetworkInstance().getNetworkModelInfo(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateNetworkInstance().sendSyncResponse(execution);
        }
    }
}
