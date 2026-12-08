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

package org.onap.so.adapters.sdnc;

import java.util.List;
import java.util.Set;
import jakarta.annotation.PostConstruct;
import jakarta.ws.rs.ApplicationPath;
import org.glassfish.jersey.CommonProperties;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.server.ServerProperties;
import org.glassfish.jersey.servlet.ServletContainer;
import org.onap.so.adapters.sdnc.sdncrest.SNIROResponse;
import org.onap.so.adapters.sdnc.soap.SdncAdapterSoapResource;
import org.onap.so.logging.jaxrs.filter.SOAuditLogContainerFilter;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
 * Serves the SDNCAdapter SOAP endpoint under /adapters and the SNIRO notification REST API under /adapters/rest. The
 * servlet container maps /adapters/rest/* to the REST servlet because it is the longer prefix.
 */
@Configuration
@ApplicationPath("/adapters")
public class JerseyConfiguration extends ResourceConfig {

    private final SdncAdapterSoapResource soapResource;

    public JerseyConfiguration(SdncAdapterSoapResource soapResource) {
        this.soapResource = soapResource;
    }

    @PostConstruct
    public void setUp() {
        property(CommonProperties.FEATURE_AUTO_DISCOVERY_DISABLE, true);
        property(ServerProperties.WADL_FEATURE_DISABLE, true);
        register(soapResource);
        register(SOAuditLogContainerFilter.class);
    }

    @Bean
    public ServletRegistrationBean<ServletContainer> sdncAdapterRestServlet(SNIROResponse sniroResponse) {
        ResourceConfig rest = new ResourceConfig();
        rest.property(CommonProperties.FEATURE_AUTO_DISCOVERY_DISABLE, true);
        rest.property(ServerProperties.WADL_FEATURE_DISABLE, true);
        rest.register(sniroResponse);
        rest.register(SOAuditLogContainerFilter.class);
        rest.register(OpenApiResource.class);
        buildOpenApiContext(rest);

        ServletRegistrationBean<ServletContainer> registration =
                new ServletRegistrationBean<>(new ServletContainer(rest), "/adapters/rest/*");
        registration.setName("sdncAdapterRest");
        registration.setLoadOnStartup(1);
        return registration;
    }

    private static void buildOpenApiContext(ResourceConfig rest) {
        OpenAPI openApi = new OpenAPI()
                .info(new Info().title("SO Orchestration Application")
                        .description("This project is the SO Orchestration Engine")
                        .contact(new Contact().name("The ONAP SO team"))
                        .license(new License().name("Apache 2.0 License")
                                .url("http://www.apache.org/licenses/LICENSE-2.0.html"))
                        .version("1.0.0"))
                .servers(List.of(new Server().url("/adapters/rest")));
        SwaggerConfiguration config = new SwaggerConfiguration().openAPI(openApi).prettyPrint(true)
                .resourcePackages(Set.of("org.onap.so.adapters.sdnc.sdncrest"));
        try {
            new JaxrsOpenApiContextBuilder<>().application(rest).openApiConfiguration(config).buildContext(true);
        } catch (OpenApiConfigurationException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }
}
