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
import org.onap.so.bpmn.common.scripts.NetworkUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.xml.XmlTool;

public class DeleteNetworkInstance extends NetworkInstanceLifecycle {
    private static final String FAILED_DB_REQUEST =
            "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
                    + "\t\t\t\t\t\t<soapenv:Header/>\n" + "\t\t\t\t\t\t<soapenv:Body>\n"
                    + "\t\t\t\t\t\t\t<ns:updateInfraRequest xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "\t\t\t\t\t\t\t\t<requestId>%s</requestId>\n"
                    + "\t\t\t\t\t\t\t\t<lastModifiedBy>BPMN</lastModifiedBy>\n"
                    + "\t\t\t\t\t\t\t\t<statusMessage>%s</statusMessage>\n"
                    + "\t\t\t\t\t\t\t\t<responseBody></responseBody>\n"
                    + "\t\t\t\t\t\t\t\t<requestStatus>FAILED</requestStatus>\n"
                    + "\t\t\t\t\t\t\t\t<progress></progress>\n"
                    + "\t\t\t\t\t\t\t\t<vnfOutputs>&lt;network-outputs xmlns=\"http://org.onap/so/infra/vnf-request/v1\" xmlns:aetgt=\"http://org.onap/so/infra/vnf-request/v1\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"/&gt;</vnfOutputs>\n"
                    + "\t\t\t\t\t\t\t</ns:updateInfraRequest>\n" + "\t\t\t\t\t   \t</soapenv:Body>\n"
                    + "\t\t\t\t\t   </soapenv:Envelope>";

    private String groovyClassName = "DeleteNetworkInstance";
    private VidUtils vidUtils = new VidUtils(this);
    private NetworkUtils networkUtils = new NetworkUtils(null);

    public DeleteNetworkInstance() {
        super("DeleteNetworkInstance", "DELNI_", Action.DELETE);
    }

    public String getGroovyClassName() {
        return groovyClassName;
    }

    public void setGroovyClassName(String groovyClassName) {
        this.groovyClassName = groovyClassName;
    }

    public VidUtils getVidUtils() {
        return vidUtils;
    }

    public void setVidUtils(VidUtils vidUtils) {
        this.vidUtils = vidUtils;
    }

    public NetworkUtils getNetworkUtils() {
        return networkUtils;
    }

    public void setNetworkUtils(NetworkUtils networkUtils) {
        this.networkUtils = networkUtils;
    }

    @Override
    protected String preprocessingErrorProcessName() {
        return groovyClassName;
    }

    public void prepareDBRequestError(DelegateExecution execution) {
        execution.setVariable("prefix", getPrefix());
        try {
            setBasicDBAuthHeader(execution, execution.getVariable("isDebugLogEnabled"));
            WorkflowException error = (WorkflowException) execution.getVariable("WorkflowException");
            String requestId = stringVariable(execution, getPrefix() + "requestId");
            String request =
                    FAILED_DB_REQUEST.formatted(XmlTool.encode(requestId), XmlTool.encode(error.getErrorMessage()));
            execution.setVariable(getPrefix() + "deleteDBRequest", request);
        } catch (Exception ex) {
            exceptionUtil.buildWorkflowException(execution, 7000,
                    "Bpmn error encountered in  DeleteNetworkInstance, prepareDBRequestError() - " + ex.getMessage());
        }
    }

    public static final class ProcessJavaException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteNetworkInstance().processJavaException(execution);
        }
    }

    public static final class PostProcessResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteNetworkInstance().postProcessResponse(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteNetworkInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareCompletion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteNetworkInstance().prepareCompletion(execution);
        }
    }

    public static final class PrepareDBRequestError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteNetworkInstance().prepareDBRequestError(execution);
        }
    }

    public static final class BuildErrorResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteNetworkInstance().buildErrorResponse(execution);
        }
    }

    public static final class GetNetworkModelInfo implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteNetworkInstance().getNetworkModelInfo(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteNetworkInstance().sendSyncResponse(execution);
        }
    }
}
