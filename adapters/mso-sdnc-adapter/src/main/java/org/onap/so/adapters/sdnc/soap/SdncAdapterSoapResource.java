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

package org.onap.so.adapters.sdnc.soap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.UnmarshalException;
import org.onap.logging.ref.slf4j.ONAPLogConstants;
import org.onap.so.adapters.sdnc.SDNCAdapterPortType;
import org.onap.so.adapters.sdnc.SDNCAdapterRequest;
import org.onap.so.adapters.sdnc.SDNCAdapterResponse;
import org.onap.so.soap.SoapEnvelopes;
import org.onap.so.soap.SoapVersionMismatchException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/**
 * Serves the SDNCAdapter SOAP 1.1 endpoint BPMN's SDNCAdapterV1 subprocess posts to.
 */
@Path("/SDNCAdapter")
@Component
public class SdncAdapterSoapResource {

    private static final Logger logger = LoggerFactory.getLogger(SdncAdapterSoapResource.class);
    private static final String SCHEMA_NS = "http://org.onap/workflow/sdnc/adapter/schema/v1";
    private static final String WSDL_NS = "http://org.onap/workflow/sdnc/adapter/wsdl/v1";
    private static final QName REQUEST = new QName(SCHEMA_NS, "SDNCAdapterRequest");
    private static final QName RESPONSE = new QName(SCHEMA_NS, "SDNCAdapterResponse");
    private static final QName HEALTH_CHECK = new QName(WSDL_NS, "healthCheck");
    private static final String TEXT_XML_UTF8 = MediaType.TEXT_XML + ";charset=UTF-8";
    private static final String WSDL = "/wsdl/SDNCAdapter.wsdl";
    private static final String WSDL_ADDRESS_PLACEHOLDER = "SDNC_ADAPTER_ADDRESS";
    private static final String EMPTY_RESPONSE = SoapEnvelopes.envelope("");

    private final SDNCAdapterPortType port;

    public SdncAdapterSoapResource(SDNCAdapterPortType port) {
        this.port = port;
    }

    @GET
    @Produces(TEXT_XML_UTF8)
    public Response wsdl(@QueryParam("wsdl") String wsdl, @Context UriInfo uriInfo) throws IOException {
        if (wsdl == null) {
            return Response.ok(EMPTY_RESPONSE).build();
        }
        try (InputStream in = getClass().getResourceAsStream(WSDL)) {
            String address = uriInfo.getAbsolutePath().toString();
            return Response.ok(
                    new String(in.readAllBytes(), StandardCharsets.UTF_8).replace(WSDL_ADDRESS_PLACEHOLDER, address))
                    .build();
        }
    }

    @POST
    @Consumes(MediaType.WILDCARD)
    @Produces(TEXT_XML_UTF8)
    public Response invoke(InputStream body, @Context HttpServletRequest request) {
        // The audit filter records only the path below /adapters; keep the full request URI as the service name.
        MDC.put(ONAPLogConstants.MDCs.SERVICE_NAME, request.getRequestURI());
        SDNCAdapterRequest sdncRequest;
        try {
            XMLStreamReader payload = SoapEnvelopes.openBodyOrNull(body);
            if (payload == null || HEALTH_CHECK.equals(payload.getName())) {
                port.healthCheck();
                return Response.ok(EMPTY_RESPONSE).build();
            }
            if (!REQUEST.equals(payload.getName())) {
                return fault("Client",
                        "Message part " + payload.getName() + " was not recognized.  (Does it exist in service WSDL?)");
            }
            sdncRequest = SoapEnvelopes.unmarshalStrictly(payload, SDNCAdapterRequest.class);
        } catch (SoapVersionMismatchException e) {
            return fault("VersionMismatch", e.getMessage());
        } catch (XMLStreamException e) {
            return fault("Client", "Error reading XMLStreamReader: " + e.getMessage());
        } catch (UnmarshalException e) {
            return fault("Client", "Unmarshalling Error: " + e.getMessage());
        } catch (JAXBException e) {
            logger.error("Could not read the SDNCAdapter request", e);
            return fault("Client", e.getMessage());
        }
        try {
            SDNCAdapterResponse response = port.sdncAdapter(sdncRequest);
            return Response
                    .ok(SoapEnvelopes.envelope(SoapEnvelopes.marshal(response, SDNCAdapterResponse.class, RESPONSE)))
                    .build();
        } catch (JAXBException | RuntimeException e) {
            logger.error("SDNCAdapter request failed", e);
            return fault("Server", e.getMessage());
        }
    }

    private static Response fault(String code, String message) {
        return Response.serverError().type(TEXT_XML_UTF8).entity(SoapEnvelopes.fault(code, message)).build();
    }
}
