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

package org.onap.so.bpmn.common.workflow.service;

import java.io.IOException;
import java.io.InputStream;
import javax.xml.namespace.QName;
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
import org.onap.so.bpmn.common.adapter.sdnc.SDNCAdapterCallbackRequest;
import org.onap.so.bpmn.common.adapter.sdnc.SDNCAdapterResponse;
import org.onap.so.bpmn.common.adapter.sdnc.SDNCCallbackAdapterPortType;
import org.onap.so.soap.SoapEndpoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import io.swagger.v3.oas.annotations.Hidden;

/**
 * Serves the SDNCAdapterCallbackService SOAP 1.1 endpoint the sdnc-adapter posts its asynchronous callbacks to.
 */
@Hidden
@Path("/SDNCAdapterCallbackService")
@Component
public class SdncCallbackSoapResource {

    private static final Logger logger = LoggerFactory.getLogger(SdncCallbackSoapResource.class);
    private static final String SCHEMA_NS = "http://org.onap/workflow/sdnc/adapter/schema/v1";
    private static final QName REQUEST = new QName(SCHEMA_NS, "SDNCAdapterCallbackRequest");
    private static final QName RESPONSE = new QName(SCHEMA_NS, "SDNCAdapterResponse");
    private static final String SERVICE_WSDL = "/wsdl/SDNCAdapterCallbackService.wsdl";
    private static final String PORT_TYPE_WSDL_NAME = "SDNCCallbackAdapterPortType.wsdl";
    private static final String PORT_TYPE_WSDL = "/wsdl/" + PORT_TYPE_WSDL_NAME;
    private static final String WSDL_ADDRESS_PLACEHOLDER = "CALLBACK_SERVICE_ADDRESS";
    private static final String NO_OPERATION =
            "No binding operation info while invoking unknown method with params unknown.";

    private final SDNCCallbackAdapterPortType callback;

    public SdncCallbackSoapResource(SDNCCallbackAdapterPortType callback) {
        this.callback = callback;
    }

    @GET
    @Produces(SoapEndpoint.TEXT_XML_UTF8)
    public Response wsdl(@QueryParam("wsdl") String wsdl, @Context UriInfo uriInfo) throws IOException {
        if (wsdl == null) {
            return SoapEndpoint.fault("Server", NO_OPERATION);
        }
        return SoapEndpoint.wsdl(PORT_TYPE_WSDL_NAME.equals(wsdl) ? PORT_TYPE_WSDL : SERVICE_WSDL,
                WSDL_ADDRESS_PLACEHOLDER, uriInfo);
    }

    @POST
    @Consumes(MediaType.WILDCARD)
    @Produces(SoapEndpoint.TEXT_XML_UTF8)
    public Response invoke(InputStream body, @Context HttpServletRequest request) {
        // The audit filter records the path below /mso and the authenticated user; the callback's log context keeps
        // the full request URI and the partner the sender names in its header.
        MDC.put(ONAPLogConstants.MDCs.SERVICE_NAME, request.getRequestURI());
        String partner = request.getHeader(ONAPLogConstants.Headers.PARTNER_NAME);
        MDC.put(ONAPLogConstants.MDCs.PARTNER_NAME, partner == null || partner.isEmpty() ? "UNKNOWN" : partner);
        SoapEndpoint.Request<SDNCAdapterCallbackRequest> callbackRequest =
                SoapEndpoint.read(body, REQUEST, SDNCAdapterCallbackRequest.class);
        if (callbackRequest.isEmpty()) {
            return SoapEndpoint.fault("Server", NO_OPERATION);
        }
        if (callbackRequest.getFault() != null) {
            return callbackRequest.getFault();
        }
        try {
            return SoapEndpoint.reply(callback.sdncAdapterCallback(callbackRequest.getValue()),
                    SDNCAdapterResponse.class, RESPONSE);
        } catch (JAXBException | RuntimeException e) {
            logger.error("SDNC callback failed", e);
            return SoapEndpoint.fault("Server", e.getMessage());
        }
    }
}
