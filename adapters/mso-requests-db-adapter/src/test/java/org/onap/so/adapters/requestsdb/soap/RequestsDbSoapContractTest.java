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

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.onap.so.adapters.requestsdb.RequestsAdapterBase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.junit4.rules.SpringClassRule;
import org.springframework.test.context.junit4.rules.SpringMethodRule;
import org.w3c.dom.Node;
import org.xmlunit.builder.DiffBuilder;
import org.xmlunit.diff.ComparisonResult;
import org.xmlunit.diff.DefaultNodeMatcher;
import org.xmlunit.diff.Diff;
import org.xmlunit.diff.DifferenceEvaluators;
import org.xmlunit.diff.ElementSelectors;

/**
 * Replays the SOAP envelopes SO's callers build against /services/RequestsDbAdapter and compares each response with the
 * one recorded in src/test/resources/soap-contract. The cases run in file order, because the read cases look at what
 * the earlier write cases stored.
 */
@RunWith(Parameterized.class)
public class RequestsDbSoapContractTest extends RequestsAdapterBase {

    private static final String CONTRACT_DIR = "soap-contract/";
    private static final Set<String> SOAP12_CONTENT_TYPE_CASES = Set.of("03-initServiceOperationStatus",
            "11-getResourceOperationStatus", "20-getResourceOperationStatus-unknown");
    private static final String EXPECTED_ELEMENTS = "Expected elements are ";
    private static final String UNREADABLE_XML = "Error reading XMLStreamReader: ";
    private static final Set<String> TIMESTAMPS = Set.of("startTime", "endTime");

    @ClassRule
    public static final SpringClassRule SPRING_CLASS_RULE = new SpringClassRule();
    @Rule
    public final SpringMethodRule springMethodRule = new SpringMethodRule();

    @Parameterized.Parameters(name = "{0}")
    public static List<String> cases() throws IOException {
        try (InputStream index = RequestsDbSoapContractTest.class.getClassLoader().getResourceAsStream(CONTRACT_DIR)) {
            return Arrays.stream(new String(index.readAllBytes(), UTF_8).split("\n"))
                    .filter(f -> f.endsWith(".request.xml"))
                    .map(f -> f.substring(0, f.length() - ".request.xml".length())).sorted()
                    .collect(Collectors.toList());
        }
    }

    @Parameterized.Parameter
    public String name;

    @LocalServerPort
    private int port;

    @Value("${so.auth.username}")
    private String username;

    @Value("${so.auth.password}")
    private String password;

    @Test
    public void matchesRecordedContract() throws IOException {
        ResponseEntity<String> response = post(resource(name + ".request.xml"));

        String actual = response.getStatusCode().value() + " " + mediaType(response) + "\n" + response.getBody();
        String recorded = resourceOrNull(name + ".response.xml");
        if (recorded == null) {
            Path out = Paths.get("target/soap-contract", name + ".response.xml");
            Files.createDirectories(out.getParent());
            Files.writeString(out, actual);
            fail("No recorded contract for " + name + "; wrote " + out
                    + ". Review it and copy it to src/test/resources/" + CONTRACT_DIR);
        }
        String[] expected = recorded.split("\n", 2);
        assertEquals(expected[0].trim(), response.getStatusCode().value() + " " + mediaType(response));
        Diff diff = DiffBuilder.compare(expected[1]).withTest(response.getBody()).ignoreWhitespace().ignoreComments()
                .withNodeMatcher(new DefaultNodeMatcher(ElementSelectors.byName))
                .withDifferenceEvaluator(DifferenceEvaluators.chain(DifferenceEvaluators.Default, (comparison,
                        outcome) -> outcome != ComparisonResult.EQUAL
                                && (sameExpectedElements(comparison.getControlDetails().getValue(),
                                        comparison.getTestDetails().getValue())
                                        || sameWallClockTime(comparison.getControlDetails().getTarget(),
                                                comparison.getTestDetails().getValue())) ? ComparisonResult.SIMILAR
                                                        : outcome))
                .checkForSimilar().build();
        assertFalse(diff.toString(), diff.hasDifferences());
    }

    private ResponseEntity<String> post(String envelope) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(username, password);
        if (SOAP12_CONTENT_TYPE_CASES.contains(name)) {
            headers.set(HttpHeaders.CONTENT_TYPE, "application/soap+xml");
        } else if (name.endsWith("-noCharset")) {
            headers.set(HttpHeaders.CONTENT_TYPE, "text/xml");
        } else {
            headers.set(HttpHeaders.CONTENT_TYPE, "text/xml; charset=UTF-8");
        }
        if (!name.endsWith("-noSoapAction")) {
            headers.set("SOAPAction", "\"\"");
        }
        headers.set("X-ONAP-RequestID", "contract-" + name);
        return new TestRestTemplate().postForEntity("http://localhost:" + port + "/services/RequestsDbAdapter",
                new HttpEntity<>(envelope, headers), String.class);
    }

    private static String mediaType(ResponseEntity<?> response) {
        MediaType type = response.getHeaders().getContentType();
        return type == null ? "-" : type.getType() + "/" + type.getSubtype();
    }

    // JAXB lists the elements it expected in hash order, so an unmarshalling fault is compared with the list as a
    // set. The text after "Error reading XMLStreamReader: " comes from whichever StAX parser is on the classpath.
    private static boolean sameExpectedElements(Object control, Object test) {
        if (!(control instanceof String) || !(test instanceof String)) {
            return false;
        }
        return normalizeExpectedElements((String) control).equals(normalizeExpectedElements((String) test));
    }

    private static String normalizeExpectedElements(String text) {
        if (text.startsWith(UNREADABLE_XML)) {
            return UNREADABLE_XML;
        }
        int at = text.indexOf(EXPECTED_ELEMENTS);
        if (at < 0) {
            return text;
        }
        String elements = text.substring(at + EXPECTED_ELEMENTS.length()).trim();
        return text.substring(0, at)
                + Arrays.stream(elements.split(",")).map(String::trim).sorted().collect(Collectors.joining(","));
    }

    // The request DB stores timestamps as wall-clock DATETIME and the adapter reads them in the JVM's time zone, so
    // the recorded epoch millis are those of a UTC JVM and are shifted to this JVM's zone before comparing.
    private static boolean sameWallClockTime(Node control, Object test) {
        Node element = control != null && control.getNodeType() == Node.TEXT_NODE ? control.getParentNode() : null;
        if (element == null || !TIMESTAMPS.contains(element.getLocalName()) || !(test instanceof String)) {
            return false;
        }
        LocalDateTime wallClock =
                LocalDateTime.ofEpochSecond(Long.parseLong(control.getNodeValue()) / 1000, 0, ZoneOffset.UTC);
        return wallClock.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() == Long.parseLong((String) test);
    }

    private static String resource(String file) throws IOException {
        String content = resourceOrNull(file);
        if (content == null) {
            throw new IOException("Missing test resource " + CONTRACT_DIR + file);
        }
        return content;
    }

    private static String resourceOrNull(String file) throws IOException {
        try (InputStream in =
                RequestsDbSoapContractTest.class.getClassLoader().getResourceAsStream(CONTRACT_DIR + file)) {
            return in == null ? null : new String(in.readAllBytes(), UTF_8);
        }
    }
}
