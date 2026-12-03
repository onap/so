/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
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

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.io.StringReader;
import java.util.function.Consumer;
import javax.xml.parsers.DocumentBuilderFactory;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.mockito.ArgumentCaptor;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

@RunWith(Parameterized.class)
public class DeleteServiceDbRequestTest {
    private final Consumer<DelegateExecution> prepareDbRequest;
    private final Consumer<DelegateExecution> prepareDbRequestError;

    public DeleteServiceDbRequestTest(String processor, Consumer<DelegateExecution> prepareDbRequest,
            Consumer<DelegateExecution> prepareDbRequestError) {
        this.prepareDbRequest = prepareDbRequest;
        this.prepareDbRequestError = prepareDbRequestError;
    }

    @Parameterized.Parameters(name = "{0}")
    public static Object[][] processors() {
        DeleteGenericALaCarteServiceInstance generic = new DeleteGenericALaCarteServiceInstance();
        DeleteCustomE2EServiceInstance custom = new DeleteCustomE2EServiceInstance();
        return new Object[][] {
                {"generic delete", (Consumer<DelegateExecution>) generic::prepareDBRequest,
                        (Consumer<DelegateExecution>) generic::prepareDBRequestError},
                {"custom delete", (Consumer<DelegateExecution>) custom::prepareDBRequest,
                        (Consumer<DelegateExecution>) custom::prepareDBRequestError}};
    }

    @Test
    public void buildsCompletedDbRequest() throws Exception {
        Element update = prepareRequest(prepareDbRequest, "DELSI_createDBRequest");
        assertEquals("COMPLETED", update.getElementsByTagName("requestStatus").item(0).getTextContent());
        assertEquals("100", update.getElementsByTagName("progress").item(0).getTextContent());
    }

    @Test
    public void buildsFailedDbRequest() throws Exception {
        Element update = prepareRequest(prepareDbRequestError, "DELSI_createDBInfraErrorRequest");
        assertEquals("FAILED", update.getElementsByTagName("requestStatus").item(0).getTextContent());
    }

    private Element prepareRequest(Consumer<DelegateExecution> prepare, String output) throws Exception {
        DelegateExecution execution = mock(DelegateExecution.class, RETURNS_DEEP_STUBS);
        when(execution.getVariable("DELSI_requestId")).thenReturn("delete&123");
        prepare.accept(execution);

        ArgumentCaptor<String> request = ArgumentCaptor.forClass(String.class);
        verify(execution).setVariable(eq(output), request.capture());

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Element envelope = factory.newDocumentBuilder().parse(new InputSource(new StringReader(request.getValue())))
                .getDocumentElement();
        assertEquals("Envelope", envelope.getLocalName());
        assertEquals("http://schemas.xmlsoap.org/soap/envelope/", envelope.getNamespaceURI());
        Element update = (Element) envelope
                .getElementsByTagNameNS("http://org.onap.so/requestsdb", "updateInfraRequest").item(0);
        assertEquals("delete&123", update.getElementsByTagName("requestId").item(0).getTextContent());
        return update;
    }
}
