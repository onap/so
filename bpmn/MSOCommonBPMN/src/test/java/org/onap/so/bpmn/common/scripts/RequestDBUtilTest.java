/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2019, CMCC Technologies Co., Ltd.
 #
 # Licensed under the Apache License, Version 2.0 (the "License")
 # you may not use this file except in compliance with the License.
 # You may obtain a copy of the License at
 #
 #       http://www.apache.org/licenses/LICENSE-2.0
 #
 # Unless required by applicable law or agreed to in writing, software
 # distributed under the License is distributed on an "AS IS" BASIS,
 # WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 # See the License for the specific language governing permissions and
 # limitations under the License.
 * ============LICENSE_END=========================================================
 */
package org.onap.so.bpmn.common.scripts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.db.request.beans.OperationStatus;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

public class RequestDBUtilTest {
    private static final String ENDPOINT_KEY = "mso.adapters.openecomp.db.endpoint";
    private static final String ENDPOINT = "http://request-db.example:8080";
    private static final String REQUESTS_DB_NAMESPACE = "http://org.onap.so/requestsdb";
    private final DelegateExecution execution = mock(DelegateExecution.class);
    private final RequestDBUtil utility = new RequestDBUtil();

    @Before
    public void stubEndpoint() {
        when(execution.getVariable(ENDPOINT_KEY)).thenReturn(ENDPOINT);
    }

    @Test
    public void updateOperationStatusKeepsOperationIdAndEscapesUserSuppliedText() throws Exception {
        OperationStatus status = new OperationStatus("service/あ &", "operation/7 &");
        status.setOperation("create");
        status.setUserId("operator<&>");
        status.setResult("finished");
        status.setProgress("100");
        status.setOperationContent("A & B");

        utility.prepareUpdateOperationStatus(execution, status);

        Element operation = operation("updateOperationStatus", "updateServiceOperationStatus");
        assertField(operation, "serviceId", "service%2F%E3%81%82%20%26");
        assertField(operation, "operationId", "operation/7 &");
        assertField(operation, "operationType", "create");
        assertField(operation, "userId", "operator<&>");
        assertField(operation, "result", "finished");
        assertField(operation, "progress", "100");
        assertField(operation, "operationContent", "A & B");
        assertField(operation, "reason", "");
    }

    @Test
    public void lookupEncodesBothIdentifiersAndKeepsExistingAuth() throws Exception {
        utility.getOperationStatus(execution, "service/あ &", "operation/7 &");

        Element operation = operation("getOperationStatus", "getServiceOperationStatus");
        assertField(operation, "serviceId", "service%2F%E3%81%82%20%26");
        assertField(operation, "operationId", "operation%2F7%20%26");
        verify(execution, never()).setVariable(eq("BasicAuthHeaderValueDB"), any());
    }

    @Test
    public void initializeResourceStatusKeepsPluralTemplateElement() throws Exception {
        ResourceOperationStatus status = new ResourceOperationStatus("service/あ &", "operation/7 &", "template<&>");
        status.setOperType("create");

        utility.prepareInitResourceOperationStatus(execution, status);

        Element operation = operation("initResourceOperationStatus", "initResourceOperationStatus");
        assertField(operation, "serviceId", "service%2F%E3%81%82%20%26");
        assertField(operation, "operationId", "operation/7 &");
        assertField(operation, "resourceTemplateUUIDs", "template<&>");
        assertField(operation, "operationType", "create");
        assertChildren(operation, "serviceId", "operationId", "operationType", "resourceTemplateUUIDs");
    }

    @Test
    public void updateResourceStatusKeepsEmptyFallbacksAndEscapesFields() throws Exception {
        ResourceOperationStatus status = new ResourceOperationStatus("service/あ &", "operation/7 &", "template<&>");
        status.setOperType("create");
        status.setResourceInstanceID("resource<&>");
        status.setJobId("job<&>");
        status.setStatus("finished");
        status.setProgress("100");

        utility.prepareUpdateResourceOperationStatus(execution, status);

        Element operation = operation("updateResourceOperationStatus", "updateResourceOperationStatus");
        assertField(operation, "serviceId", "service%2F%E3%81%82%20%26");
        assertField(operation, "operationId", "operation/7 &");
        assertField(operation, "resourceTemplateUUID", "template<&>");
        assertField(operation, "operType", "create");
        assertField(operation, "resourceInstanceID", "resource<&>");
        assertField(operation, "jobId", "job<&>");
        assertField(operation, "status", "finished");
        assertField(operation, "progress", "100");
        assertField(operation, "errorCode", "");
        assertField(operation, "statusDescription", "");
    }

    @Test
    public void lookupPreservesNullIdentifierRepresentation() throws Exception {
        utility.getOperationStatus(execution, null, "operation");

        Element operation = operation("getOperationStatus", "getServiceOperationStatus");
        assertField(operation, "serviceId", "null");
        assertField(operation, "operationId", "operation");
    }

    @Test
    public void endpointLookupFailureStoresWorkflowErrorAndLeavesPayloadUnset() {
        when(execution.getVariable("testProcessKey")).thenReturn("RequestLookup");
        when(execution.getVariable(ENDPOINT_KEY)).thenThrow(new IllegalStateException("unavailable"));

        BpmnError error =
                assertThrows(BpmnError.class, () -> utility.getOperationStatus(execution, "service", "operation"));

        assertEquals("7000", error.getErrorCode());
        ArgumentCaptor<WorkflowException> stored = ArgumentCaptor.forClass(WorkflowException.class);
        verify(execution).setVariable(eq("WorkflowException"), stored.capture());
        assertEquals(7000, stored.getValue().getErrorCode());
        assertEquals("RequestLookup", stored.getValue().getProcessKey());
        assertEquals("Get ServiceOperationStatus failed. cause - unavailable", stored.getValue().getErrorMessage());
        verify(execution, never()).setVariable(eq("getOperationStatus"), any());
    }

    private Element operation(String variable, String method) throws Exception {
        verify(execution).setVariable("dbAdapterEndpoint", ENDPOINT);
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(execution).setVariable(eq(variable), payload.capture());
        DocumentBuilderFactory xml = DocumentBuilderFactory.newInstance();
        xml.setNamespaceAware(true);
        xml.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        xml.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Document document = xml.newDocumentBuilder()
                .parse(new ByteArrayInputStream(payload.getValue().getBytes(StandardCharsets.UTF_8)));
        assertEquals("http://schemas.xmlsoap.org/soap/envelope/", document.getDocumentElement().getNamespaceURI());
        assertEquals(1, document.getElementsByTagNameNS(REQUESTS_DB_NAMESPACE, method).getLength());
        return (Element) document.getElementsByTagNameNS(REQUESTS_DB_NAMESPACE, method).item(0);
    }

    private static void assertChildren(Element operation, String... expected) {
        List<String> children = new ArrayList<>();
        for (Node child = operation.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                children.add(child.getLocalName());
            }
        }
        assertEquals(List.of(expected), children);
    }

    private static void assertField(Element operation, String field, String expected) {
        assertEquals(1, operation.getElementsByTagName(field).getLength());
        assertEquals(expected, operation.getElementsByTagName(field).item(0).getTextContent());
    }
}
