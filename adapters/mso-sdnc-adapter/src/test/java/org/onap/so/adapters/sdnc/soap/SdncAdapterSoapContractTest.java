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

package org.onap.so.adapters.sdnc.soap;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.stream.Collectors;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.Marshaller;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.onap.so.adapters.sdnc.RequestHeader;
import org.onap.so.adapters.sdnc.SDNCAdapterApplication;
import org.onap.so.adapters.sdnc.SDNCAdapterRequest;
import org.onap.so.adapters.sdnc.impl.Constants;
import org.onap.so.adapters.sdnc.impl.MapRequestTunables;
import org.onap.so.adapters.sdnc.impl.RequestTunables;
import org.onap.so.adapters.sdnc.impl.SDNCRestClient;
import org.onap.so.adapters.sdnc.impl.Utils;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit4.rules.SpringClassRule;
import org.springframework.test.context.junit4.rules.SpringMethodRule;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.xmlunit.builder.DiffBuilder;
import org.xmlunit.diff.ComparisonResult;
import org.xmlunit.diff.DefaultNodeMatcher;
import org.xmlunit.diff.Diff;
import org.xmlunit.diff.DifferenceEvaluators;
import org.xmlunit.diff.ElementSelectors;

/**
 * Replays the SOAP envelopes SO's SDNCAdapter subprocess builds against /adapters/SDNCAdapter. Each response is
 * compared with the one recorded in src/test/resources/soap-contract, and so is the request that reaches
 * {@link SDNCRestClient#executeRequest}, because the SDNC request is generated from the RequestData DOM it carries.
 */
@RunWith(Parameterized.class)
@SpringBootTest(classes = SDNCAdapterApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public class SdncAdapterSoapContractTest {

    static final String CONTRACT_DIR = "soap-contract/";
    private static final String EXPECTED_ELEMENTS = "Expected elements are ";
    private static final String UNREADABLE_XML = "Error reading XMLStreamReader: ";

    @ClassRule
    public static final SpringClassRule SPRING_CLASS_RULE = new SpringClassRule();
    @Rule
    public final SpringMethodRule springMethodRule = new SpringMethodRule();

    @Parameterized.Parameters(name = "{0}")
    public static List<String> cases() throws IOException {
        try (InputStream index = SdncAdapterSoapContractTest.class.getClassLoader().getResourceAsStream(CONTRACT_DIR)) {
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

    @MockitoBean
    private SDNCRestClient sdncClient;

    @Autowired
    private MapRequestTunables tunablesMapper;

    @Autowired
    private Environment env;

    private final BlockingQueue<SDNCAdapterRequest> received = new LinkedBlockingQueue<>();

    @Before
    public void captureSdncRequests() {
        // The mock replaces the @Async proxy, so executeRequest runs before the response is sent and the queue can be
        // read without waiting.
        assertFalse(AopUtils.isAopProxy(sdncClient));
        doAnswer(invocation -> received.add(invocation.getArgument(0))).when(sdncClient).executeRequest(any());
    }

    @Test
    public void matchesRecordedContract() throws Exception {
        ResponseEntity<String> response = post(resource(name + ".request.xml"));

        String status = response.getStatusCode().value() + " " + mediaType(response);
        String recorded = recordedOrWrite(name + ".response.xml", status + "\n" + response.getBody());
        String[] expected = recorded.split("\n", 2);
        assertEquals(expected[0].trim(), status);
        assertSimilar(expected[1], response.getBody());

        String recordedRequest = resourceOrNull(name + ".received.xml");
        SDNCAdapterRequest request = received.poll();
        if (recordedRequest == null) {
            if (request != null) {
                recordedOrWrite(name + ".received.xml", describe(request));
            }
            assertNull("executeRequest was called", request);
        } else {
            if (request == null) {
                fail("executeRequest was not called");
            }
            assertSimilar(recordedRequest, describe(request));
        }
    }

    private ResponseEntity<String> post(String envelope) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth("test", "test");
        if (name.endsWith("-textXml")) {
            headers.set(HttpHeaders.CONTENT_TYPE, "text/xml; charset=UTF-8");
            headers.set("SOAPAction", "\"\"");
        } else {
            headers.set(HttpHeaders.CONTENT_TYPE, "application/soap+xml");
        }
        headers.set("X-ONAP-RequestID", "contract-" + name);
        return new TestRestTemplate().postForEntity("http://localhost:" + port + "/adapters/SDNCAdapter",
                new HttpEntity<>(envelope, headers), String.class);
    }

    // Utils builds the SDNC request from the children of the RequestData owner document's root element, so that root
    // is recorded rather than the RequestData node itself, followed by the SDNC request body executeRequest would send.
    private String describe(SDNCAdapterRequest request) throws Exception {
        StringWriter out = new StringWriter();
        out.write("<received>");
        if (request.getRequestHeader() != null) {
            Marshaller marshaller = JAXBContext.newInstance(RequestHeader.class).createMarshaller();
            marshaller.setProperty(Marshaller.JAXB_FRAGMENT, true);
            marshaller.marshal(request.getRequestHeader(), out);
        }
        Object data = request.getRequestData();
        if (data instanceof Node) {
            Document document = ((Node) data).getOwnerDocument();
            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            transformer.transform(new DOMSource(document.getDocumentElement()), new StreamResult(out));
            String body = sdncRequestBody(request.getRequestHeader(), document);
            if (body != null) {
                out.write("<sdncRequest>" + body.replaceFirst("^<\\?xml[^>]*\\?>", "") + "</sdncRequest>");
            }
        } else {
            out.write("<requestData type=\"" + (data == null ? "null" : data.getClass().getName()) + "\"/>");
        }
        out.write("</received>");
        return out.toString();
    }

    private String sdncRequestBody(RequestHeader header, Document document) {
        RequestTunables tunables = tunablesMapper.setTunables(new RequestTunables(header.getRequestId(),
                header.getMsoAction(), header.getSvcOperation(), header.getSvcAction()));
        tunables.setSdncaNotificationUrl(env.getProperty(Constants.MY_URL_PROP));
        if ("PUT".equals(tunables.getReqMethod())) {
            return Utils.genSdncPutReq(document, tunables);
        }
        if (!"POST".equals(tunables.getReqMethod())) {
            return null;
        }
        if (Constants.MSO_ACTION_LCM.equals(header.getMsoAction())) {
            return Utils.genSdncLcmReq(document, tunables);
        }
        if (Constants.MSO_ACTION_MDONS.equals(header.getMsoAction())) {
            return Utils.genOpticalSdncReq(document, tunables);
        }
        return Utils.genSdncReq(document, tunables);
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

    static String recordedOrWrite(String file, String actual) throws IOException {
        String recorded = resourceOrNull(file);
        if (recorded == null) {
            Path out = Paths.get("target/soap-contract", file);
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
        try (InputStream in =
                SdncAdapterSoapContractTest.class.getClassLoader().getResourceAsStream(CONTRACT_DIR + file)) {
            return in == null ? null : new String(in.readAllBytes(), UTF_8);
        }
    }
}
