/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG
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

package org.onap.so.soap;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import java.io.ByteArrayInputStream;
import java.net.URI;
import javax.xml.namespace.QName;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import org.junit.Test;

public class SoapEndpointTest {

    private static final QName THING = new QName("urn:t", "Thing");

    private static SoapEndpoint.Request<SoapEnvelopesTest.Thing> read(String xml) {
        return SoapEndpoint.read(new ByteArrayInputStream(xml.getBytes(UTF_8)), THING, SoapEnvelopesTest.Thing.class);
    }

    private static void assertFault(Response fault, String code, String messageStart) {
        assertEquals(500, fault.getStatus());
        assertEquals(SoapEndpoint.TEXT_XML_UTF8, fault.getHeaderString("Content-Type"));
        String body = (String) fault.getEntity();
        assertThat(body).contains("<faultcode>soap:" + code + "</faultcode>");
        assertThat(body).contains("<faultstring>" + messageStart);
    }

    @Test
    public void readsTheExpectedPayload() {
        SoapEndpoint.Request<SoapEnvelopesTest.Thing> request =
                read(SoapEnvelopes.envelope("<t:Thing xmlns:t=\"urn:t\"><name>n</name></t:Thing>"));

        assertFalse(request.isEmpty());
        assertNull(request.getFault());
        assertEquals(THING, request.getPayloadName());
        assertEquals("n", request.getValue().name);
    }

    @Test
    public void emptyBodyHasNeitherValueNorFault() {
        SoapEndpoint.Request<SoapEnvelopesTest.Thing> request = read(SoapEnvelopes.envelope(""));

        assertTrue(request.isEmpty());
        assertNull(request.getValue());
        assertNull(request.getFault());
        assertNull(request.getPayloadName());
    }

    @Test
    public void otherPayloadIsAClientFaultThatKeepsItsName() {
        SoapEndpoint.Request<SoapEnvelopesTest.Thing> request =
                read(SoapEnvelopes.envelope("<t:Other xmlns:t=\"urn:t\"/>"));

        assertFalse(request.isEmpty());
        assertEquals(new QName("urn:t", "Other"), request.getPayloadName());
        assertFault(request.getFault(), "Client",
                "Message part {urn:t}Other was not recognized.  (Does it exist in service WSDL?)</faultstring>");
    }

    @Test
    public void undeclaredElementIsAnUnmarshallingClientFault() {
        SoapEndpoint.Request<SoapEnvelopesTest.Thing> request =
                read(SoapEnvelopes.envelope("<t:Thing xmlns:t=\"urn:t\"><extra/></t:Thing>"));

        assertNull(request.getValue());
        assertFault(request.getFault(), "Client",
                "Unmarshalling Error: unexpected element (uri:&quot;&quot;, local:&quot;extra&quot;)");
    }

    @Test
    public void unreadableXmlIsAClientFault() {
        assertFault(read("not xml").getFault(), "Client", "Error reading XMLStreamReader: ");
    }

    @Test
    public void soap12EnvelopeIsAVersionMismatchFault() {
        SoapEndpoint.Request<SoapEnvelopesTest.Thing> request =
                read("<env:Envelope xmlns:env=\"http://www.w3.org/2003/05/soap-envelope\">"
                        + "<env:Body><t:Thing xmlns:t=\"urn:t\"/></env:Body></env:Envelope>");

        assertFalse(request.isEmpty());
        assertFault(request.getFault(), "VersionMismatch",
                "A SOAP 1.2 message is not valid when sent to a SOAP 1.1 only endpoint.</faultstring>");
    }

    @Test
    public void replyWrapsTheMarshalledValue() throws Exception {
        SoapEnvelopesTest.Thing thing = new SoapEnvelopesTest.Thing();
        thing.name = "n";

        Response reply = SoapEndpoint.reply(thing, SoapEnvelopesTest.Thing.class, THING);

        assertEquals(200, reply.getStatus());
        assertEquals(SoapEndpoint.TEXT_XML_UTF8, reply.getHeaderString("Content-Type"));
        assertThat((String) reply.getEntity()).startsWith("<soap:Envelope").contains("<name>n</name>");
    }

    @Test
    public void wsdlCarriesTheRequestAddress() throws Exception {
        UriInfo uriInfo = mock(UriInfo.class);
        when(uriInfo.getAbsolutePath()).thenReturn(URI.create("http://host:1/services/Endpoint"));

        Response wsdl = SoapEndpoint.wsdl("/soap/SoapEndpointTest.wsdl", "ADDRESS", uriInfo);

        assertEquals(200, wsdl.getStatus());
        assertEquals(SoapEndpoint.TEXT_XML_UTF8, wsdl.getHeaderString("Content-Type"));
        assertEquals(
                "<definitions><address location=\"http://host:1/services/Endpoint\"/>"
                        + "<import location=\"http://host:1/services/Endpoint?wsdl=part.wsdl\"/></definitions>\n",
                wsdl.getEntity());
    }
}
