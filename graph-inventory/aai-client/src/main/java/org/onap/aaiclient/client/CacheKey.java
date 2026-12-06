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

package org.onap.aaiclient.client;

import java.io.Serializable;
import java.net.URI;
import java.util.Objects;

final class CacheKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private final URI uri;
    private final String accept;

    CacheKey(URI uri, String accept) {
        this.uri = uri;
        this.accept = accept;
    }

    URI getUri() {
        return uri;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CacheKey)) {
            return false;
        }
        CacheKey other = (CacheKey) o;
        return uri.equals(other.uri) && Objects.equals(accept, other.accept);
    }

    @Override
    public int hashCode() {
        return Objects.hash(uri, accept);
    }
}
