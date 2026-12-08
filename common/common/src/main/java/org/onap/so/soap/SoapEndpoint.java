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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.UnmarshalException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Request reading, faults and WSDL serving for the JAX-RS resources that serve SO's SOAP 1.1 endpoints. The fault codes
 * and texts are part of those endpoints' wire contract, pinned by their contract tests' recorded responses, and must
 * not change.
 */
public final class SoapEndpoint {

    public static final String TEXT_XML_UTF8 = "text/xml;charset=UTF-8";

    private static final Logger logger = LoggerFactory.getLogger(SoapEndpoint.class);

    private SoapEndpoint() {}

    /**
     * The outcome of {@link #read}: an empty {@code Body}, the unmarshalled payload, or the fault to answer with.
     */
    public static final class Request<T> {

        private final QName payloadName;
        private final T value;
        private final Response fault;

        private Request(QName payloadName, T value, Response fault) {
            this.payloadName = payloadName;
            this.value = value;
            this.fault = fault;
        }

        /** True when the {@code Body} had no payload element; then there is neither a value nor a fault. */
        public boolean isEmpty() {
            return payloadName == null && fault == null;
        }

        /** The payload element's name, or null when the body is empty or could not be read. */
        public QName getPayloadName() {
            return payloadName;
        }

        public T getValue() {
            return value;
        }

        public Response getFault() {
            return fault;
        }
    }

    /**
     * Reads a SOAP 1.1 envelope whose {@code Body} must hold {@code operation}, unmarshalled strictly as {@code type}.
     * Any other payload element, unreadable XML, a SOAP 1.2 envelope or an element {@code type} does not declare gives
     * a request carrying the fault.
     */
    public static <T> Request<T> read(InputStream body, QName operation, Class<T> type) {
        QName name = null;
        try {
            XMLStreamReader payload = SoapEnvelopes.openBodyOrNull(body);
            if (payload == null) {
                return new Request<>(null, null, null);
            }
            name = payload.getName();
            if (!operation.equals(name)) {
                return new Request<>(name, null, fault("Client",
                        "Message part " + name + " was not recognized.  (Does it exist in service WSDL?)"));
            }
            return new Request<>(name, SoapEnvelopes.unmarshalStrictly(payload, type), null);
        } catch (SoapVersionMismatchException e) {
            return new Request<>(name, null, fault("VersionMismatch", e.getMessage()));
        } catch (XMLStreamException e) {
            return new Request<>(name, null, fault("Client", "Error reading XMLStreamReader: " + e.getMessage()));
        } catch (UnmarshalException e) {
            return new Request<>(name, null, fault("Client", "Unmarshalling Error: " + e.getMessage()));
        } catch (JAXBException e) {
            logger.error("Could not read the SOAP payload {}", operation, e);
            return new Request<>(name, null, fault("Client", e.getMessage()));
        }
    }

    public static <T> Response reply(T value, Class<T> type, QName name) throws JAXBException {
        return Response.ok(SoapEnvelopes.envelope(SoapEnvelopes.marshal(value, type, name)), TEXT_XML_UTF8).build();
    }

    public static Response fault(String code, String message) {
        return Response.serverError().type(TEXT_XML_UTF8).entity(SoapEnvelopes.fault(code, message)).build();
    }

    /**
     * Serves the WSDL class path resource {@code wsdl} with every {@code addressPlaceholder} replaced by the absolute
     * request URL without its query.
     */
    public static Response wsdl(String wsdl, String addressPlaceholder, UriInfo uriInfo) throws IOException {
        try (InputStream in = SoapEndpoint.class.getResourceAsStream(wsdl)) {
            if (in == null) {
                throw new IOException("Missing WSDL resource " + wsdl);
            }
            String address = uriInfo.getAbsolutePath().toString();
            return Response
                    .ok(new String(in.readAllBytes(), StandardCharsets.UTF_8).replace(addressPlaceholder, address),
                            TEXT_XML_UTF8)
                    .build();
        }
    }
}
