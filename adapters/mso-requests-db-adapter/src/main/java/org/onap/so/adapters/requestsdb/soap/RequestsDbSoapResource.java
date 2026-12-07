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

package org.onap.so.adapters.requestsdb.soap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamConstants;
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
import org.onap.logging.ref.slf4j.ONAPLogConstants;
import org.onap.so.adapters.requestsdb.MsoRequestsDbAdapter;
import org.onap.so.adapters.requestsdb.RequestStatusType;
import org.onap.so.adapters.requestsdb.exceptions.MsoRequestsDbException;
import org.onap.so.adapters.requestsdb.exceptions.MsoRequestsDbExceptionBean;
import org.onap.so.db.request.beans.InfraActiveRequests;
import org.onap.so.db.request.beans.InstanceNfvoMapping;
import org.onap.so.db.request.beans.OperationStatus;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.onap.so.soap.SoapEnvelopes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/**
 * Serves the document/literal wrapped SOAP operations of {@link MsoRequestsDbAdapter} at /services/RequestsDbAdapter,
 * with the request and response XML and the faults callers already depend on.
 */
@Path("/RequestsDbAdapter")
@Component
public class RequestsDbSoapResource {

    private static final Logger logger = LoggerFactory.getLogger(RequestsDbSoapResource.class);
    private static final String NS = "http://org.onap.so/requestsdb";
    private static final String TEXT_XML_UTF8 = MediaType.TEXT_XML + ";charset=UTF-8";
    private static final String WSDL = "/wsdl/RequestsDbAdapter.wsdl";
    private static final String WSDL_ADDRESS_PLACEHOLDER = "REQUESTS_DB_ADAPTER_ADDRESS";
    private static final QName DB_EXCEPTION = new QName(NS, "MsoRequestsDbException");
    private static final String DB_EXCEPTION_WITHOUT_INFO = "<ns2:MsoRequestsDbException"
            + " xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xmlns:ns2=\"" + NS + "\" xsi:nil=\"true\"/>";

    private final Map<String, Operation> operations = new HashMap<>();

    public RequestsDbSoapResource(MsoRequestsDbAdapter adapter) {
        add("updateInfraRequest", p -> {
            adapter.updateInfraRequest(p[0], p[1], p[2], p[3], requestStatus(p[4]), p[5], p[6], p[7], p[8], p[9], p[10],
                    p[11], p[12], p[13], p[14], p[15]);
            return null;
        }, null, "requestId", "lastModifiedBy", "statusMessage", "responseBody", "requestStatus", "progress",
                "vnfOutputs", "serviceInstanceId", "networkId", "vnfId", "vfModuleId", "volumeGroupId",
                "serviceInstanceName", "configurationId", "configurationName", "vfModuleName");
        add("setInstanceNfvoMappingRepository", p -> {
            adapter.setInstanceNfvoMappingRepository(p[0], p[1], p[2], p[3], p[4], p[5]);
            return null;
        }, null, "instanceId", "nfvoName", "endpoint", "username", "password", "apiRoot");
        add("getInstanceNfvoMapping", p -> adapter.getInstanceNfvoMapping(p[0]), InstanceNfvoMapping.class,
                "instanceId");
        add("getInfraRequest", p -> adapter.getInfraRequest(p[0]), InfraActiveRequests.class, "requestId");
        add("getSiteStatus", p -> adapter.getSiteStatus(p[0]), Boolean.class, "siteName");
        add("getServiceOperationStatus", p -> adapter.getServiceOperationStatus(p[0], p[1]), OperationStatus.class,
                "serviceId", "operationId");
        add("updateServiceOperationStatus", p -> {
            adapter.updateServiceOperationStatus(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7]);
            return null;
        }, null, "serviceId", "operationId", "operationType", "userId", "result", "operationContent", "progress",
                "reason");
        add("initServiceOperationStatus", p -> {
            adapter.initServiceOperationStatus(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7]);
            return null;
        }, null, "serviceId", "operationId", "operationType", "userId", "result", "operationContent", "progress",
                "reason");
        add("initResourceOperationStatus", p -> {
            adapter.initResourceOperationStatus(p[0], p[1], p[2], p[3]);
            return null;
        }, null, "serviceId", "operationId", "operationType", "resourceTemplateUUIDs");
        add("getResourceOperationStatus", p -> adapter.getResourceOperationStatus(p[0], p[1], p[2]),
                ResourceOperationStatus.class, "serviceId", "operationId", "resourceTemplateUUID");
        add("updateResourceOperationStatus", p -> {
            adapter.updateResourceOperationStatus(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8], p[9]);
            return null;
        }, null, "serviceId", "operationId", "resourceTemplateUUID", "operType", "resourceInstanceID", "jobId",
                "status", "progress", "errorCode", "statusDescription");
    }

    private void add(String name, Invocation invocation, Class<?> returnType, String... parameters) {
        operations.put(name, new Operation(name, Arrays.asList(parameters), invocation, returnType));
    }

    @GET
    @Produces(TEXT_XML_UTF8)
    public Response wsdl(@QueryParam("wsdl") String wsdl, @Context UriInfo uriInfo) throws IOException {
        if (wsdl == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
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
        // The audit filter records only the path below /services; keep the full request URI as the service name.
        MDC.put(ONAPLogConstants.MDCs.SERVICE_NAME, request.getRequestURI());
        Operation operation;
        String[] arguments;
        try {
            XMLStreamReader wrapper = SoapEnvelopes.openBody(body);
            operation = operations.get(wrapper.getLocalName());
            if (operation == null || !NS.equals(wrapper.getNamespaceURI())) {
                return fault("Client", "Message part {" + wrapper.getNamespaceURI() + "}" + wrapper.getLocalName()
                        + " was not recognized.  (Does it exist in service WSDL?)", "");
            }
            arguments = operation.readArguments(wrapper);
        } catch (UnexpectedElementException e) {
            return fault("Client", e.getMessage(), "");
        } catch (XMLStreamException e) {
            return fault("Client", "Error reading XMLStreamReader: " + e.getMessage(), "");
        }
        try {
            return Response.ok(SoapEnvelopes.envelope(operation.respond(operation.invocation.invoke(arguments))))
                    .build();
        } catch (MsoRequestsDbException e) {
            logger.warn("RequestsDbAdapter {} failed", operation.name, e);
            return fault("Server", e.getMessage(), "<detail>" + faultInfo(e) + "</detail>");
        } catch (JAXBException | RuntimeException e) {
            logger.error("RequestsDbAdapter {} failed", operation.name, e);
            return fault("Server", e.getMessage(), "");
        }
    }

    private static Response fault(String code, String message, String detail) {
        String fault = SoapEnvelopes.fault(code, message);
        if (!detail.isEmpty()) {
            fault = fault.replace("</faultstring>", "</faultstring>" + detail);
        }
        return Response.serverError().type(TEXT_XML_UTF8).entity(fault).build();
    }

    private static String faultInfo(MsoRequestsDbException e) {
        if (e.getFaultInfo() == null) {
            return DB_EXCEPTION_WITHOUT_INFO;
        }
        try {
            return SoapEnvelopes.marshal(e.getFaultInfo(), MsoRequestsDbExceptionBean.class, DB_EXCEPTION);
        } catch (JAXBException marshalling) {
            logger.warn("Could not marshal the fault info of {}", e.getMessage(), marshalling);
            return DB_EXCEPTION_WITHOUT_INFO;
        }
    }

    private static RequestStatusType requestStatus(String value) {
        try {
            return value == null ? null : RequestStatusType.fromValue(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @FunctionalInterface
    private interface Invocation {
        Object invoke(String[] arguments) throws MsoRequestsDbException;
    }

    private static final class Operation {
        private final String name;
        private final List<String> parameters;
        private final Invocation invocation;
        private final Class<?> returnType;

        private Operation(String name, List<String> parameters, Invocation invocation, Class<?> returnType) {
            this.name = name;
            this.parameters = parameters;
            this.invocation = invocation;
            this.returnType = returnType;
        }

        private String[] readArguments(XMLStreamReader wrapper) throws XMLStreamException {
            String[] arguments = new String[parameters.size()];
            while (wrapper.hasNext()) {
                int event = wrapper.next();
                if (event == XMLStreamConstants.END_ELEMENT) {
                    return arguments;
                }
                if (event == XMLStreamConstants.START_ELEMENT) {
                    int index = parameters.indexOf(wrapper.getLocalName());
                    String namespace = wrapper.getNamespaceURI() == null ? "" : wrapper.getNamespaceURI();
                    if (index < 0 || !namespace.isEmpty()) {
                        throw new UnexpectedElementException("Unmarshalling Error: unexpected element (uri:\""
                                + namespace + "\", local:\"" + wrapper.getLocalName() + "\"). Expected elements are "
                                + parameters.stream().map(p -> "<{}" + p + ">").collect(Collectors.joining(",")) + " ");
                    }
                    arguments[index] = wrapper.getElementText();
                }
            }
            throw new XMLStreamException("Unterminated " + name + " element");
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private String respond(Object result) throws JAXBException {
            String content =
                    result == null ? "" : SoapEnvelopes.marshal(result, (Class) returnType, new QName("", "return"));
            return "<ns2:" + name + "Response xmlns:ns2=\"" + NS + "\">" + content + "</ns2:" + name + "Response>";
        }
    }

    private static final class UnexpectedElementException extends XMLStreamException {
        private static final long serialVersionUID = 1L;

        private UnexpectedElementException(String message) {
            super(message);
        }
    }
}
