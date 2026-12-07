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

import javax.xml.stream.XMLStreamException;

/**
 * Thrown when a SOAP 1.2 envelope arrives at an endpoint that only speaks SOAP 1.1.
 */
public class SoapVersionMismatchException extends XMLStreamException {

    private static final long serialVersionUID = 1L;

    public SoapVersionMismatchException() {
        super("A SOAP 1.2 message is not valid when sent to a SOAP 1.1 only endpoint.");
    }
}
