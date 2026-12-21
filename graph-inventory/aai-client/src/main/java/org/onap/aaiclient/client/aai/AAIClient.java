/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.aaiclient.client.aai;

import java.net.URI;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.UriBuilder;
import org.javatuples.Pair;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.graphinventory.GraphInventoryClient;
import org.onap.aaiclient.client.graphinventory.entities.uri.HttpAwareUri;
import org.onap.aaiclient.client.graphinventory.exceptions.GraphInventoryUriComputationException;
import org.onap.so.client.ClientBuilderCustomizer;
import org.onap.so.client.RestClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AAIClient extends GraphInventoryClient {

    private static final String AAI_ROOT = "/aai";
    protected static Logger logger = LoggerFactory.getLogger(AAIClient.class);
    protected AAIVersion version;

    protected AAIClient() {
        super(AAIProperties.class, new MultivaluedHashMap<>());
    }

    protected AAIClient(AAIVersion version) {
        super(AAIProperties.class, new MultivaluedHashMap<>());
        this.version = version;
    }

    protected AAIClient(MultivaluedMap<String, Pair<String, String>> additionalHeaders) {
        super(AAIProperties.class, additionalHeaders);
    }

    protected AAIClient(AAIVersion version, MultivaluedMap<String, Pair<String, String>> additionalHeaders) {
        super(AAIProperties.class, additionalHeaders);
        this.version = version;
    }

    protected AAIClient(ClientBuilderCustomizer clientBuilderCustomizer) {
        super(AAIProperties.class, new MultivaluedHashMap<>(), clientBuilderCustomizer);
    }

    protected AAIClient(AAIVersion version, ClientBuilderCustomizer clientBuilderCustomizer) {
        super(AAIProperties.class, new MultivaluedHashMap<>(), clientBuilderCustomizer);
        this.version = version;
    }

    @Override
    protected URI constructPath(URI uri) {

        return UriBuilder.fromUri(AAI_ROOT + "/" + this.getVersion().toString() + uri.toString()).build();
    }

    @Override
    protected RestClient createClient(URI uri) {
        try {
            if (clientBuilderCustomizer != null) {
                return new AAIRestClient(getRestProperties(), constructPath(uri), additionalHeaders,
                        clientBuilderCustomizer);
            }
            return new AAIRestClient(getRestProperties(), constructPath(uri), additionalHeaders);
        } catch (GraphInventoryUriComputationException | NotFoundException e) {
            logger.debug("failed to construct A&AI uri", e);
            throw e;
        }
    }

    RestClient createUncachedClient(AAIResourceUri uri) {
        URI path = uri instanceof HttpAwareUri ? ((HttpAwareUri) uri).locateAndBuild() : uri.build();
        return new AAIRestClient(getRestProperties(), constructPath(path), additionalHeaders, clientBuilderCustomizer) {
            @Override
            protected ClientBuilder enableCaching(ClientBuilder builder) {
                return builder;
            }
        };
    }

    @Override
    public AAIVersion getVersion() {
        if (version == null) {
            return this.<AAIProperties>getRestProperties().getDefaultVersion();
        } else {
            return this.version;
        }
    }

    @Override
    public String getGraphDBName() {
        return "A&AI";
    }
}
