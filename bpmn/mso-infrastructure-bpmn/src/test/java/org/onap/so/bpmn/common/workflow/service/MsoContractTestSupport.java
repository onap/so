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

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.onap.so.BaseIntegrationTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.xmlunit.builder.DiffBuilder;
import org.xmlunit.diff.ComparisonResult;
import org.xmlunit.diff.DefaultNodeMatcher;
import org.xmlunit.diff.Diff;
import org.xmlunit.diff.DifferenceEvaluators;
import org.xmlunit.diff.ElementSelectors;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Shared by the /mso contract tests, which compare what bpmn-infra serves under /mso with the responses recorded in
 * src/test/resources/mso-contract. All of them use this class's bean overrides, so they share one application context.
 */
public abstract class MsoContractTestSupport extends BaseIntegrationTest {

    static final String CONTRACT_DIR = "mso-contract/";
    static final ObjectMapper JSON = new ObjectMapper();

    private static final String EXPECTED_ELEMENTS = "Expected elements are ";
    private static final String UNREADABLE_XML = "Error reading XMLStreamReader: ";
    private static final Pattern ERROR_TIMESTAMP = Pattern.compile("\"timestamp\":\"[^\"]*\"");
    private static final HttpClient CLIENT =
            HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(30)).build();

    @TestBean
    private CallbackHandlerService callbackHandlerService;

    @TestBean
    private WorkflowProcessor workflowProcessor;

    @LocalServerPort
    protected int port;

    static CallbackHandlerService callbackHandlerService() {
        return new RecordingCallbackHandlerService();
    }

    static WorkflowProcessor workflowProcessor() {
        return new RecordingWorkflowProcessor();
    }

    /**
     * Sends a request with exactly the given headers; a null body sends none. {@code authenticated} adds the test
     * profile's basic credentials.
     */
    protected HttpResponse<String> send(String method, String path, Map<String, String> headers, String body,
            boolean authenticated) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(120)).method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body, UTF_8));
        headers.forEach(request::header);
        if (authenticated) {
            request.header("Authorization", "Basic " + Base64.getEncoder().encodeToString("test:test".getBytes(UTF_8)));
        }
        return CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString(UTF_8));
    }

    static String withoutErrorTimestamp(String body) {
        return ERROR_TIMESTAMP.matcher(body).replaceAll("\"timestamp\":\"TIMESTAMP\"");
    }

    static String contentType(HttpResponse<?> response) {
        return response.headers().firstValue("Content-Type").map(type -> type.replaceAll("\\s", "").toLowerCase())
                .orElse("-");
    }

    static void assertSimilar(String control, String test) {
        Diff diff = DiffBuilder.compare(control).withTest(test).ignoreWhitespace().ignoreComments()
                .withNodeMatcher(new DefaultNodeMatcher(ElementSelectors.byName))
                .withDifferenceEvaluator(DifferenceEvaluators.chain(DifferenceEvaluators.Default, (comparison,
                        outcome) -> outcome != ComparisonResult.EQUAL
                                && sameExpectedElements(comparison.getControlDetails().getValue(),
                                        comparison.getTestDetails().getValue()) ? ComparisonResult.SIMILAR : outcome))
                .checkForSimilar().build();
        assertFalse(diff.toString(), diff.hasDifferences());
    }

    static void assertJsonEquals(String control, String test) throws IOException {
        assertEquals(JSON.readTree(control), JSON.readTree(test));
    }

    static void assertJsonEquals(String control, JsonNode test) throws IOException {
        JsonNode expected = JSON.readTree(control);
        if (!expected.equals(test)) {
            assertEquals(JSON.writerWithDefaultPrettyPrinter().writeValueAsString(expected),
                    JSON.writerWithDefaultPrettyPrinter().writeValueAsString(test));
        }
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

    static List<String> cases(String prefix, String suffix) throws IOException {
        try (InputStream index = MsoContractTestSupport.class.getClassLoader().getResourceAsStream(CONTRACT_DIR)) {
            return Arrays.stream(new String(index.readAllBytes(), UTF_8).split("\n"))
                    .filter(f -> f.startsWith(prefix) && f.endsWith(suffix))
                    .map(f -> f.substring(0, f.length() - suffix.length())).sorted().collect(Collectors.toList());
        }
    }

    static String recordedOrWrite(String file, String actual) throws IOException {
        String recorded = resourceOrNull(file);
        if (recorded == null) {
            Path out = Paths.get("target/mso-contract", file);
            Files.createDirectories(out.getParent());
            Files.writeString(out, actual);
            fail("No recorded contract " + file + "; wrote " + out + ". Review it and copy it to src/test/resources/"
                    + CONTRACT_DIR);
        }
        return recorded;
    }

    static String resource(String file) throws IOException {
        String content = resourceOrNull(file);
        if (content == null) {
            throw new IOException("Missing test resource " + CONTRACT_DIR + file);
        }
        return content;
    }

    static String resourceOrNull(String file) throws IOException {
        try (InputStream in = MsoContractTestSupport.class.getClassLoader().getResourceAsStream(CONTRACT_DIR + file)) {
            return in == null ? null : new String(in.readAllBytes(), UTF_8);
        }
    }
}
