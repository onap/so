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

package org.onap.so.bpmn.infrastructure;

import java.util.List;
import java.util.Set;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import org.glassfish.jersey.CommonProperties;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.server.ServerProperties;
import org.glassfish.jersey.servlet.ServletContainer;
import org.onap.so.bpmn.common.workflow.service.SdncCallbackSoapResource;
import org.onap.so.bpmn.common.workflow.service.WorkflowAsyncResource;
import org.onap.so.bpmn.common.workflow.service.WorkflowMessageResource;
import org.onap.so.bpmn.common.workflow.service.WorkflowResource;
import org.onap.so.logging.jaxrs.filter.SOAuditLogContainerFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.jakarta.rs.json.JacksonJsonProvider;
import io.swagger.v3.jaxrs2.integration.JaxrsOpenApiContextBuilder;
import io.swagger.v3.jaxrs2.integration.resources.OpenApiResource;
import io.swagger.v3.oas.integration.OpenApiConfigurationException;
import io.swagger.v3.oas.integration.SwaggerConfiguration;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;

/**
 * Serves the workflow REST API and the SDNC callback SOAP endpoint under /mso. The Camunda REST API owns Spring Boot's
 * Jersey application, so this one runs in a servlet of its own and its ResourceConfig is not a bean.
 */
@Configuration
public class MsoJerseyConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(MsoJerseyConfiguration.class);

    @Bean
    public ServletRegistrationBean<ServletContainer> msoServlet(WorkflowMessageResource workflowMessageResource,
            WorkflowResource workflowResource, WorkflowAsyncResource workflowAsyncResource,
            SdncCallbackSoapResource sdncCallbackSoapResource, SOAuditLogContainerFilter soAuditLogContainerFilter,
            ObjectMapper mapper) {
        ResourceConfig config = new ResourceConfig();
        config.property(CommonProperties.FEATURE_AUTO_DISCOVERY_DISABLE, true);
        config.property(ServerProperties.WADL_FEATURE_DISABLE, true);
        config.property(ServerProperties.RESPONSE_SET_STATUS_OVER_SEND_ERROR, true);
        config.register(workflowMessageResource);
        config.register(workflowResource);
        config.register(workflowAsyncResource);
        config.register(sdncCallbackSoapResource);
        config.register(new JacksonJsonProvider(mapper));
        config.register(UnreadableJsonMapper.class);
        config.register(soAuditLogContainerFilter);
        config.register(OpenApiResource.class);
        buildOpenApiContext(config);

        ServletRegistrationBean<ServletContainer> registration =
                new ServletRegistrationBean<>(new ServletContainer(config), "/mso/*");
        registration.setName("mso");
        registration.setLoadOnStartup(1);
        return registration;
    }

    /**
     * Clients of /mso get an empty 500, not a 400, for a body that is not valid JSON. Unmapped, the exception would
     * reach the servlet container and Spring Boot's error page would answer instead.
     */
    static class UnreadableJsonMapper implements ExceptionMapper<JsonProcessingException> {

        @Override
        public Response toResponse(JsonProcessingException exception) {
            logger.warn("Could not read the request body: {}", exception.getOriginalMessage());
            return Response.serverError().build();
        }
    }

    private static void buildOpenApiContext(ResourceConfig config) {
        OpenAPI openApi = new OpenAPI()
                .info(new Info().title("SO Orchestration Application")
                        .description("This project is the SO Orchestration Engine")
                        .contact(new Contact().name("The ONAP SO team"))
                        .license(new License().name("Apache 2.0 License")
                                .url("http://www.apache.org/licenses/LICENSE-2.0.html"))
                        .version("1.0.0"))
                .servers(List.of(new Server().url("/mso")));
        SwaggerConfiguration openApiConfig = new SwaggerConfiguration().openAPI(openApi).prettyPrint(true)
                .resourcePackages(Set.of("org.onap.so.bpmn.common.workflow.service"));
        try {
            new JaxrsOpenApiContextBuilder<>().application(config).openApiConfiguration(openApiConfig)
                    .buildContext(true);
        } catch (OpenApiConfigurationException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }
}
