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
import java.util.List;
import java.util.Map;

final class CachedResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    private final Map<String, List<String>> headers;
    private final byte[] body;
    private final long createdAtMillis;
    private final long maxAgeSeconds;

    CachedResponse(Map<String, List<String>> headers, byte[] body, long createdAtMillis, long maxAgeSeconds) {
        this.headers = headers;
        this.body = body;
        this.createdAtMillis = createdAtMillis;
        this.maxAgeSeconds = maxAgeSeconds;
    }

    Map<String, List<String>> getHeaders() {
        return headers;
    }

    byte[] getBody() {
        return body;
    }

    boolean isOutDated(long nowMillis) {
        return nowMillis - createdAtMillis > maxAgeSeconds * 1000L;
    }
}
