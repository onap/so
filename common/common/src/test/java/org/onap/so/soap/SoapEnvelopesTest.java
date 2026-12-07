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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.io.ByteArrayInputStream;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import jakarta.xml.bind.UnmarshalException;
import jakarta.xml.bind.annotation.XmlRootElement;
import org.junit.Test;

public class SoapEnvelopesTest {

    private static XMLStreamReader open(String xml) throws XMLStreamException {
        return SoapEnvelopes.openBody(new ByteArrayInputStream(xml.getBytes(UTF_8)));
    }

    @Test(expected = XMLStreamException.class)
    public void envelopeWithoutBodyIsRejected() throws Exception {
        open("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"/>");
    }

    @Test
    public void doctypeIsRejected() {
        String envelope = "<!DOCTYPE soapenv:Envelope [<!ENTITY e \"x\">]>"
                + "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                + "<soapenv:Body><payload/></soapenv:Body></soapenv:Envelope>";

        assertThatThrownBy(() -> open(envelope)).isInstanceOf(XMLStreamException.class)
                .hasMessageContaining("DOCTYPE is not allowed");
    }

    @Test
    public void faultEscapesItsMessage() {
        String fault = SoapEnvelopes.fault("Server", "<boom> & \"quotes\"");
        assertThat(fault).contains("<faultstring>&lt;boom&gt; &amp; &quot;quotes&quot;</faultstring>");
        assertThat(fault).contains("<faultcode>soap:Server</faultcode>");
    }

    @XmlRootElement(name = "Thing", namespace = "urn:t")
    public static class Thing {
        public String name;
    }

    @Test
    public void bareRoundTrip() throws Exception {
        Thing t = new Thing();
        t.name = "n";
        String env = SoapEnvelopes.envelope(SoapEnvelopes.marshal(t, Thing.class, new QName("urn:t", "Thing")));
        Thing back = SoapEnvelopes.unmarshal(open(env), Thing.class);
        assertEquals("n", back.name);
    }

    @Test
    public void emptyBodyIsReportedAsNoPayload() throws Exception {
        String envelope = "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                + "<soapenv:Body>\n</soapenv:Body></soapenv:Envelope>";

        assertNull(SoapEnvelopes.openBodyOrNull(new ByteArrayInputStream(envelope.getBytes(UTF_8))));
        assertThatThrownBy(() -> open(envelope)).isInstanceOf(XMLStreamException.class)
                .hasMessageContaining("no Body payload");
    }

    @Test
    public void soap12EnvelopeIsAVersionMismatch() {
        String envelope = "<env:Envelope xmlns:env=\"http://www.w3.org/2003/05/soap-envelope\">"
                + "<env:Body><payload/></env:Body></env:Envelope>";

        assertThatThrownBy(() -> open(envelope)).isInstanceOf(SoapVersionMismatchException.class)
                .hasMessage("A SOAP 1.2 message is not valid when sent to a SOAP 1.1 only endpoint.");
    }

    @Test
    public void strictUnmarshalRejectsUnknownElements() throws Exception {
        String envelope = SoapEnvelopes.envelope("<t:Thing xmlns:t=\"urn:t\"><name>n</name><extra/></t:Thing>");

        assertThatThrownBy(() -> SoapEnvelopes.unmarshalStrictly(open(envelope), Thing.class))
                .isInstanceOf(UnmarshalException.class)
                .hasMessageStartingWith("unexpected element (uri:\"\", local:\"extra\"). Expected elements are ");
        assertEquals("n", SoapEnvelopes.unmarshal(open(envelope), Thing.class).name);
    }
}
