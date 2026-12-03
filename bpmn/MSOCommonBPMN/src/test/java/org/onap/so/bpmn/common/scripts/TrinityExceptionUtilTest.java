/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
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

package org.onap.so.bpmn.common.scripts;

import org.junit.Assert;
import org.junit.Ignore;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.mockito.Mockito.*;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.so.bpmn.common.scripts.TrinityExceptionUtil;
import org.junit.Test;
import java.util.ArrayList;

@RunWith(MockitoJUnitRunner.class)

public class TrinityExceptionUtilTest {

    String aotsFault =
            "<n1:Fault xmlns:xml=\"http://www.w3.org/XML/1998/namespace\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xmlns:n1=\"http://csi.cingular.com/CSI/Namespaces/OneTicketingSystem/InfrastructureCommon/Types/Public/SoapFault.xsd\" xmlns:cer=\"http://csi.cingular.com/CSI/Namespaces/OneTicketingSystem/InfrastructureCommon/Types/Public/ErrorResponse.xsd\" xsi:schemaLocation=\"http://csi.cingular.com/CSI/Namespaces/OneTicketingSystem/InfrastructureCommon/Types/Public/SoapFault.xsd SoapFault-CDM.xsd\">\n"
                    + "\t<n1:faultcode>xml:space</n1:faultcode>\n" + "\t<n1:faultstring>String</n1:faultstring>\n"
                    + "\t<n1:faultactor>http://test.com</n1:faultactor>\n" + "\t<n1:detail>\n"
                    + "\t\t<n1:CSIApplicationException>\n" + "\t\t\t<cer:Response>\n"
                    + "\t\t\t\t<cer:code>400</cer:code>\n" + "\t\t\t\t<cer:description>bad stuff</cer:description>\n"
                    + "\t\t\t</cer:Response>\n" + "\t\t\t<cer:ServiceProviderEntity>\n"
                    + "\t\t\t\t<cer:reportingServiceEntity>String</cer:reportingServiceEntity>\n"
                    + "\t\t\t\t<cer:faultDate>*** ERROR ***</cer:faultDate>\n"
                    + "\t\t\t\t<cer:faultSequenceNumber>String</cer:faultSequenceNumber>\n"
                    + "\t\t\t\t<cer:faultLevel>String</cer:faultLevel>\n"
                    + "\t\t\t\t<cer:faultCode>String</cer:faultCode>\n"
                    + "\t\t\t\t<cer:faultDescription>String</cer:faultDescription>\n"
                    + "\t\t\t\t<cer:ServiceProviderRawError>\n" + "\t\t\t\t\t<cer:code>String</cer:code>\n"
                    + "\t\t\t\t\t<cer:description>String</cer:description>\n" + "\t\t\t\t\t<cer:BISError>\n"
                    + "\t\t\t\t\t\t<cer:code>String</cer:code>\n"
                    + "\t\t\t\t\t\t<cer:description>String</cer:description>\n"
                    + "\t\t\t\t\t\t<cer:origination>String</cer:origination>\n"
                    + "\t\t\t\t\t\t<cer:severity>String</cer:severity>\n" + "\t\t\t\t\t</cer:BISError>\n"
                    + "\t\t\t\t</cer:ServiceProviderRawError>\n" + "\t\t\t</cer:ServiceProviderEntity>\n"
                    + "\t\t</n1:CSIApplicationException>\n" + "\t\t<n1:CSIInternalException>\n"
                    + "\t\t\t<cer:reportingServiceEntity>String</cer:reportingServiceEntity>\n"
                    + "\t\t\t<cer:faultDate>*** ERROR ***</cer:faultDate>\n"
                    + "\t\t\t<cer:faultSequenceNumber>String</cer:faultSequenceNumber>\n"
                    + "\t\t\t<cer:faultLevel>String</cer:faultLevel>\n"
                    + "\t\t\t<cer:faultCode>String</cer:faultCode>\n"
                    + "\t\t\t<cer:faultDescription>String</cer:faultDescription>\n"
                    + "\t\t\t<cer:cingularErrorCode>String</cer:cingularErrorCode>\n"
                    + "\t\t\t<cer:cingularErrorDescription>String</cer:cingularErrorDescription>\n"
                    + "\t\t\t<cer:cingularErrorCategory>String</cer:cingularErrorCategory>\n"
                    + "\t\t</n1:CSIInternalException>\n" + "\t</n1:detail>\n" + "</n1:Fault>";


    @Test
    @Ignore
    public void testMapAAIExceptionTCommonException() {



        String restFault = "\n" + "\t\t\t\t<Fault>\n" + "<requestError>\n" + "<serviceException>\n"
                + "<messageId>SVC3002</messageId>\n"
                + "<text>Error writing output performing %1 on %2 (msg=%3) (ec=%4)</text>\n" + "<variables>\n"
                + "<variable>PUTcustomer</variable>\n" + "<variable>SubName01</variable>\n"
                + "<variable>Unexpected error reading/updating database:Adding this property for key [service-instance-id] and value [USSTU2CFCNC0101UJZZ01] violates a uniqueness constraint [service-instance-id]</variable>\n"
                + "<variable>ERR.5.4.5105</variable>\n" + "</variables>\n" + "</serviceException>\n"
                + "</requestError>\n" + "</Fault>\n" + "\t\t\t";
        String errorString = "<requestError>\n" + "<serviceException>\n" + "<messageId>SVC3002</messageId>\n"
                + "<text>Error writing output performing %1 on %2 (msg=%3) (ec=%4)</text>\n" + "<variables>\n"
                + "<variable>PUTcustomer</variable>\n" + "<variable>SubName01</variable>\n"
                + "<variable>Unexpected error reading/updating database:Adding this property for key [service-instance-id] and value [USSTU2CFCNC0101UJZZ01] violates a uniqueness constraint [service-instance-id]</variable>\n"
                + "<variable>ERR.5.4.5105</variable>\n" + "</variables>\n" + "</serviceException>\n"
                + "</requestError>";



        ExecutionEntity mockExecution = mock(ExecutionEntity.class);

        TrinityExceptionUtil util = new TrinityExceptionUtil();
        Assert.assertEquals(errorString, util.mapAAIExceptionTCommonException(restFault, mockExecution));
    }



    @Test
    public void testBuildException() {
        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("prefix")).thenReturn("test_");
        when(mockExecution.getVariable("test_ResponseCode")).thenReturn("400");
        ArrayList<String> msgVars = new ArrayList<>();
        msgVars.add("var1");
        msgVars.add("var2");
        when(mockExecution.getVariable("test_errVariables")).thenReturn(msgVars);


        TrinityExceptionUtil util = new TrinityExceptionUtil();
        String msg = "Bad request";
        String errorString =
                "<tns:requestError xmlns:tns=\"http://org.onap/so/request/types/v1\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:schemaLocation=\"http://org.onap/so/request/types/v1 MsoServiceInstanceTypesV1.xsd\">\n"
                        + "\t<tns:serviceException>\n" + "\t\t<tns:messageId>SVC2000</tns:messageId>\n"
                        + "\t\t<tns:text>The following service error occurred: %1. Error code is %2.</tns:text>\n"
                        + "\t\t\t<tns:variables>var1</tns:variables>\n" + "\t\t\t<tns:variables>var2</tns:variables>\n"
                        + "\t</tns:serviceException>\n" + "</tns:requestError>";
        Assert.assertEquals(errorString, util.buildException(msg, mockExecution));
    }

    @Test
    public void testMapAOTSExecptionToCommonException() {
        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("prefix")).thenReturn("test_");
        when(mockExecution.getVariable("test_ResponseCode")).thenReturn("400");

        TrinityExceptionUtil util = new TrinityExceptionUtil();
        String errorString =
                "<tns:requestError xmlns:tns=\"http://org.onap/so/request/types/v1\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:schemaLocation=\"http://org.onap/so/request/types/v1 MsoServiceInstanceTypesV1.xsd\">\n"
                        + "\t<tns:serviceException>\n" + "\t\t<tns:messageId>SVC2000</tns:messageId>\n"
                        + "\t\t<tns:text>The following service error occurred: %1. Error code is %2.</tns:text>\n"
                        + "\t\t\t<tns:variables>Received error from AOTS: bad stuff</tns:variables>\n"
                        + "\t\t\t<tns:variables>400</tns:variables>\n" + "\t</tns:serviceException>\n"
                        + "</tns:requestError>";
        Assert.assertEquals(errorString, util.mapAOTSExecptionToCommonException(aotsFault, mockExecution));
    }


    @Test
    public void testParseError() {
        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        String errorString = "The following service error occurred: %1. Error code is %2.";
        ArrayList<String> msgVars = new ArrayList<>();
        msgVars.add("var1");
        msgVars.add("var2");
        when(mockExecution.getVariable("prefix")).thenReturn("test_");
        when(mockExecution.getVariable("test_errTxt")).thenReturn(errorString);
        when(mockExecution.getVariable("test_errVariables")).thenReturn(msgVars);

        TrinityExceptionUtil util = new TrinityExceptionUtil();

        Assert.assertEquals("The following service error occurred: var1. Error code is var2.",
                util.parseError(mockExecution));
    }



}
