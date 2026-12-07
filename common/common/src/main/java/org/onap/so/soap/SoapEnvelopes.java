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

import java.io.InputStream;
import java.io.StringWriter;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;
import jakarta.xml.bind.UnmarshalException;
import jakarta.xml.bind.Unmarshaller;

/**
 * Reads and writes SOAP 1.1 envelopes for the hand-built SOAP messages SO exchanges over plain HTTP.
 */
public final class SoapEnvelopes {

    public static final String SOAP11_NS = "http://schemas.xmlsoap.org/soap/envelope/";
    public static final String SOAP12_NS = "http://www.w3.org/2003/05/soap-envelope";

    private static final XMLInputFactory INPUT = newSecureInputFactory();
    private static final ConcurrentMap<Class<?>, JAXBContext> CONTEXTS = new ConcurrentHashMap<>();

    private SoapEnvelopes() {}

    private static XMLInputFactory newSecureInputFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return factory;
    }

    private static JAXBContext context(Class<?> type) {
        return CONTEXTS.computeIfAbsent(type, t -> {
            try {
                return JAXBContext.newInstance(t);
            } catch (JAXBException e) {
                throw new IllegalArgumentException("No JAXB context for " + t, e);
            }
        });
    }

    /**
     * Returns a reader positioned on the first element inside the envelope's {@code Body}.
     */
    public static XMLStreamReader openBody(InputStream in) throws XMLStreamException {
        XMLStreamReader reader = openBodyOrNull(in);
        if (reader == null) {
            throw new XMLStreamException("SOAP envelope has no Body payload");
        }
        return reader;
    }

    /**
     * Like {@link #openBody}, but returns {@code null} when the {@code Body} is empty.
     */
    public static XMLStreamReader openBodyOrNull(InputStream in) throws XMLStreamException {
        XMLStreamReader reader = INPUT.createXMLStreamReader(in);
        boolean root = true;
        boolean inBody = false;
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.DTD) {
                throw new XMLStreamException("DOCTYPE is not allowed in a SOAP message");
            }
            if (event == XMLStreamConstants.START_ELEMENT) {
                if (root && SOAP12_NS.equals(reader.getNamespaceURI())) {
                    throw new SoapVersionMismatchException();
                }
                root = false;
                if (inBody) {
                    return reader;
                }
                inBody = SOAP11_NS.equals(reader.getNamespaceURI()) && "Body".equals(reader.getLocalName());
            } else if (event == XMLStreamConstants.END_ELEMENT && inBody) {
                return null;
            }
        }
        throw new XMLStreamException("SOAP envelope has no Body payload");
    }

    public static <T> T unmarshal(XMLStreamReader at, Class<T> type) throws JAXBException {
        return context(type).createUnmarshaller().unmarshal(at, type).getValue();
    }

    /**
     * Like {@link #unmarshal}, but fails on elements {@code type} does not declare, as JAX-WS endpoints do. The
     * exception message is JAXB's description of the first such element.
     */
    public static <T> T unmarshalStrictly(XMLStreamReader at, Class<T> type) throws JAXBException {
        Unmarshaller unmarshaller = context(type).createUnmarshaller();
        StringBuilder problem = new StringBuilder();
        unmarshaller.setEventHandler(event -> {
            problem.append(event.getMessage());
            return false;
        });
        try {
            return unmarshaller.unmarshal(at, type).getValue();
        } catch (UnmarshalException e) {
            if (problem.length() == 0) {
                throw e;
            }
            throw new UnmarshalException(problem.toString(), e);
        }
    }

    public static String envelope(String bodyXml) {
        return "<soap:Envelope xmlns:soap=\"" + SOAP11_NS + "\"><soap:Body>" + bodyXml + "</soap:Body></soap:Envelope>";
    }

    /**
     * Marshals {@code value} as an element called {@code name}, without an XML declaration.
     */
    public static <T> String marshal(T value, Class<T> type, QName name) throws JAXBException {
        Marshaller marshaller = context(type).createMarshaller();
        marshaller.setProperty(Marshaller.JAXB_FRAGMENT, true);
        StringWriter out = new StringWriter();
        marshaller.marshal(new JAXBElement<>(name, type, value), out);
        return out.toString();
    }

    public static String fault(String faultCode, String faultString) {
        return envelope("<soap:Fault><faultcode>soap:" + faultCode + "</faultcode><faultstring>" + escape(faultString)
                + "</faultstring></soap:Fault>");
    }

    static String escape(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            switch (c) {
                case '<':
                    sb.append("&lt;");
                    break;
                case '>':
                    sb.append("&gt;");
                    break;
                case '&':
                    sb.append("&amp;");
                    break;
                case '"':
                    sb.append("&quot;");
                    break;
                case '\'':
                    sb.append("&apos;");
                    break;
                default:
                    sb.append(c);
            }
        }
        return sb.toString();
    }
}
