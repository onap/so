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

package org.onap.so.adapters.cloudregion;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.onap.so.adapters.vnf.BaseRestTestUtils;
import org.onap.so.db.catalog.beans.CloudSite;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

public class CloudRegionRestV1HttpContractTest extends BaseRestTestUtils {

    private static final String CLOUD_REGION = "/services/api/v1/cloud-region";
    private static final String CLOUD_SITE_JSON =
            "{\"id\":\"MTN13\",\"region_id\":\"mtn13\",\"clli\":\"MDT13\",\"aic_version\":\"3.0\"}";

    @Autowired
    private CloudRegionRestV1 cloudRegionRestV1;

    private CloudRestImpl realCloudRestImpl;
    private CloudRestImpl cloudRestImpl;

    // Not @MockitoBean: that gives this class its own application context, whose MariaDB4j collides on the fixed
    // test port with the shared context of the test classes running in parallel.
    @Before
    public void mockCloudRestImpl() {
        realCloudRestImpl = (CloudRestImpl) ReflectionTestUtils.getField(cloudRegionRestV1, "cloudRestImpl");
        cloudRestImpl = mock(CloudRestImpl.class);
        ReflectionTestUtils.setField(cloudRegionRestV1, "cloudRestImpl", cloudRestImpl);
    }

    @After
    public void restoreCloudRestImpl() {
        ReflectionTestUtils.setField(cloudRegionRestV1, "cloudRestImpl", realCloudRestImpl);
    }

    private ResponseEntity<String> exchange(String path, HttpMethod method, String body) {
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    @Test
    public void createReturnsCreatedAndBindsTheCloudSite() {
        ResponseEntity<String> response = exchange(CLOUD_REGION, HttpMethod.POST, CLOUD_SITE_JSON);

        assertEquals(201, response.getStatusCode().value());
        ArgumentCaptor<CloudSite> site = ArgumentCaptor.forClass(CloudSite.class);
        verify(cloudRestImpl).createCloudRegion(site.capture());
        assertEquals("MTN13", site.getValue().getId());
        assertEquals("mtn13", site.getValue().getRegionId());
        assertEquals("MDT13", site.getValue().getClli());
    }

    @Test
    public void createIgnoresUnknownProperties() {
        ResponseEntity<String> response =
                exchange(CLOUD_REGION, HttpMethod.POST, "{\"id\":\"MTN13\",\"not_a_cloud_site_field\":true}");

        assertEquals(201, response.getStatusCode().value());
    }

    @Test
    public void updateReturnsOk() {
        ResponseEntity<String> response = exchange(CLOUD_REGION + "/mtn13/CloudOwner", HttpMethod.PUT, CLOUD_SITE_JSON);

        assertEquals(200, response.getStatusCode().value());
        verify(cloudRestImpl).updateCloudRegion(any(CloudSite.class));
    }

    @Test
    public void deleteReturnsNoContent() {
        ResponseEntity<String> response = exchange(CLOUD_REGION + "/mtn13/CloudOwner", HttpMethod.DELETE, null);

        assertEquals(204, response.getStatusCode().value());
        verify(cloudRestImpl).deleteCloudRegion("mtn13");
    }

    @Test
    public void failingUpdateReturnsInternalServerError() {
        doThrow(new CloudException("Error updating cloud region in Catalog: boom", null)).when(cloudRestImpl)
                .updateCloudRegion(any(CloudSite.class));

        ResponseEntity<String> response = exchange(CLOUD_REGION + "/mtn13/CloudOwner", HttpMethod.PUT, CLOUD_SITE_JSON);

        assertEquals(500, response.getStatusCode().value());
    }

    @Test
    public void nonJsonBodyIsUnsupportedMediaType() {
        headers.setContentType(MediaType.APPLICATION_XML);
        ResponseEntity<String> response = restTemplate.exchange(createURLWithPort(CLOUD_REGION), HttpMethod.POST,
                new HttpEntity<>("<cloudSite/>", headers), String.class);

        assertEquals(415, response.getStatusCode().value());
    }

    @Test
    public void unknownPathUnderTheApiIsNotFound() {
        ResponseEntity<String> response = exchange(CLOUD_REGION + "/mtn13", HttpMethod.GET, null);

        assertEquals(404, response.getStatusCode().value());
    }

    @Test
    public void actuatorHealthIsNotShadowed() {
        ResponseEntity<String> response = restTemplate.getForEntity(createURLWithPort("/manage/health"), String.class);

        assertEquals(200, response.getStatusCode().value());
    }

    @Test
    public void noOpenApiDocumentIsServed() {
        ResponseEntity<String> response =
                restTemplate.getForEntity(createURLWithPort("/services/api/openapi.json"), String.class);

        assertEquals(404, response.getStatusCode().value());
    }

    @Test
    public void noWadlDocumentIsServed() {
        ResponseEntity<String> response =
                restTemplate.getForEntity(createURLWithPort("/services/api/application.wadl"), String.class);

        assertEquals(404, response.getStatusCode().value());
    }

    @Test
    public void malformedJsonIsInternalServerError() {
        ResponseEntity<String> response = exchange(CLOUD_REGION, HttpMethod.POST, "{\"id\":");

        assertEquals(500, response.getStatusCode().value());
    }

    @Test
    public void deleteWithoutContentTypeReturnsNoContent() {
        ResponseEntity<String> response = restTemplate.exchange(createURLWithPort(CLOUD_REGION + "/mtn13/CloudOwner"),
                HttpMethod.DELETE, new HttpEntity<>(headers), String.class);

        assertEquals(204, response.getStatusCode().value());
    }
}
