/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 - 2018 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.db.catalog.data.repository;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import org.junit.Assert;
import org.junit.Test;
import org.onap.so.db.catalog.BaseTest;
import org.onap.so.db.catalog.beans.CvnfcCustomization;
import org.onap.so.db.catalog.beans.VfModule;
import org.onap.so.db.catalog.beans.VfModuleCustomization;
import org.onap.so.db.catalog.beans.VnfResourceCustomization;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

public class CvnfcCustomizationRepositoryTest extends BaseTest {
    @Autowired
    private CvnfcCustomizationRepository cvnfcCustomizationRepository;

    @Autowired
    private VnfCustomizationRepository vnfCustomizationRepository;

    @Test
    public void findAllTest() {
        List<CvnfcCustomization> cvnfcCustomizationList = cvnfcCustomizationRepository.findAll();
        Assert.assertFalse(CollectionUtils.isEmpty(cvnfcCustomizationList));
    }

    @Test
    @Transactional
    public void createAndGetAllTest() {

        CvnfcCustomization cvnfcCustomization = saveCvnfcCustomization();

        List<CvnfcCustomization> cvnfcCustomizationList = cvnfcCustomizationRepository.findAll();
        boolean matchFound = false;
        for (CvnfcCustomization foundCvnfcCustomization : cvnfcCustomizationList) {
            if (foundCvnfcCustomization.getDescription().equalsIgnoreCase(cvnfcCustomization.getDescription())) {

                assertThat(cvnfcCustomization)
                        .usingRecursiveComparison().ignoringFields("id", "created",
                                "vnfVfmoduleCvnfcConfigurationCustomization", "vnfResourceCusteModelCustomizationUUID")
                        .isEqualTo(foundCvnfcCustomization);

                matchFound = true;
                break;
            }
        }
        Assert.assertTrue(matchFound);
    }

    @Test
    @Transactional
    public void createAndGetCvnfcCustomizationListTest() {

        CvnfcCustomization cvnfcCustomization = saveCvnfcCustomization();

        List<CvnfcCustomization> cvnfcCustomizationList =
                cvnfcCustomizationRepository.findByModelCustomizationUUID("cf9f6efc-9f14-11e8-98d0-529269fb1459");
        boolean matchFound = false;
        for (CvnfcCustomization foundCvnfcCustomization : cvnfcCustomizationList) {
            if (foundCvnfcCustomization.getDescription().equalsIgnoreCase(cvnfcCustomization.getDescription())) {

                assertThat(cvnfcCustomization)
                        .usingRecursiveComparison().ignoringFields("id", "created",
                                "vnfVfmoduleCvnfcConfigurationCustomization", "vnfResourceCusteModelCustomizationUUID")
                        .isEqualTo(foundCvnfcCustomization);

                matchFound = true;
                break;
            }
        }
        Assert.assertTrue(matchFound);
    }

    @Test
    @Transactional
    public void createAndGetCvnfcCustomizationTest() {

        CvnfcCustomization cvnfcCustomization = saveCvnfcCustomization();

        CvnfcCustomization cvnfcCustomizationList =
                cvnfcCustomizationRepository.findOneByModelCustomizationUUID("cf9f6efc-9f14-11e8-98d0-529269fb1459");

        assertThat(cvnfcCustomization)
                .usingRecursiveComparison().ignoringFields("id", "created",
                        "vnfVfmoduleCvnfcConfigurationCustomization", "vnfResourceCusteModelCustomizationUUID")
                .isEqualTo(cvnfcCustomizationList);

    }

    private CvnfcCustomization saveCvnfcCustomization() {
        VnfResourceCustomization vnfCustomization =
                vnfCustomizationRepository.findOneByModelCustomizationUUID("68dc9a92-214c-11e7-93ae-92361f002671");
        VfModule module = setUpVfModule();
        module.setVnfResources(vnfCustomization.getVnfResources());
        VfModuleCustomization moduleCustomization = new VfModuleCustomization();
        moduleCustomization.setModelCustomizationUUID("cf9f6efc-9f14-11e8-98d0-529269fb1459");
        moduleCustomization.setVnfCustomization(vnfCustomization);
        moduleCustomization.setVfModule(module);
        CvnfcCustomization cvnfc = setUpCvnfcCustomization();
        cvnfc.setModelCustomizationUUID("cf9f6efc-9f14-11e8-98d0-529269fb1459");
        cvnfc.setVfModuleCustomization(moduleCustomization);
        return cvnfcCustomizationRepository.save(cvnfc);
    }
}
