-- Catalog records referenced by the integration tests, with their original primary keys.

INSERT INTO activity_spec (id, name, description, version, creation_timestamp) VALUES
    (1, 'testActivity1', 'Test Activity 1', 1, DEFAULT),
    (2, 'VNFSetInMaintFlagActivity', 'Activity to Set InMaint Flag in A&AI', 1, DEFAULT),
    (3, 'VNFCheckPserversLockedFlagActivity', 'Activity Check Pservers Locked Flag VNF', 1, DEFAULT),
    (4, 'VNFCheckInMaintFlagActivity', 'Activity CheckIn Maint Flag on VNF', 1, DEFAULT),
    (5, 'VNFCheckClosedLoopDisabledFlagActivity', 'Activity Check Closed Loop Disabled Flag on VNF', 1, DEFAULT),
    (6, 'VNFSetClosedLoopDisabledFlagActivity', 'Activity Set Closed Loop Disabled Flag on VNF', 1, DEFAULT),
    (7, 'VNFUnsetClosedLoopDisabledFlagActivity', 'Activity Unset Closed Loop Disabled Flag on VNF', 1, DEFAULT),
    (8, 'VNFLockActivity', 'Activity Lock on VNF', 1, DEFAULT),
    (9, 'VNFUnlockActivity', 'Activity UnLock on VNF', 1, DEFAULT),
    (10, 'VNFStopActivity', 'Activity Stop on VNF', 1, DEFAULT),
    (11, 'VNFStartActivity', 'Activity Start on VNF', 1, DEFAULT),
    (12, 'VNFSnapShotActivity', 'Activity Snap Shot on VNF', 1, DEFAULT),
    (13, 'FlowCompleteActivity', 'Activity Complete on VNF', 1, DEFAULT),
    (14, 'PauseForManualTaskActivity', 'Activity Pause For Manual Task on VNF', 1, DEFAULT),
    (15, 'DistributeTrafficActivity', 'Activity Distribute Traffic on VNF', 1, DEFAULT),
    (16, 'DistributeTrafficCheckActivity', 'Activity Distribute Traffic Check on VNF', 1, DEFAULT),
    (17, 'VNFHealthCheckActivity', 'Activity Health Check on VNF', 1, DEFAULT),
    (18, 'VNFQuiesceTrafficActivity', 'Activity Quiesce Traffic on VNF', 1, DEFAULT),
    (19, 'VNFResumeTrafficActivity', 'Activity Resume Traffic on VNF', 1, DEFAULT),
    (20, 'VNFUnsetInMaintFlagActivity', 'Activity Unset InMaint Flag on VNF', 1, DEFAULT),
    (21, 'VNFUpgradeBackupActivity', 'Activity Upgrade Backup on VNF', 1, DEFAULT),
    (22, 'VNFUpgradePostCheckActivity', 'Activity Upgrade Post Check on VNF', 1, DEFAULT),
    (23, 'VNFUpgradePreCheckActivity', 'Activity Upgrade PreCheck on VNF', 1, DEFAULT),
    (24, 'VNFUpgradeSoftwareActivity', 'Activity UpgradeS oftware on VNF', 1, DEFAULT),
    (25, 'VnfInPlaceSoftwareUpdate', 'Activity InPlace Software Update on VNF', 1, DEFAULT);

ALTER TABLE activity_spec ALTER COLUMN id RESTART WITH 26;

INSERT INTO activity_spec_categories (id, name) VALUES
    (1, 'VNF');

INSERT INTO activity_spec_parameters (id, name, type, direction, description, creation_timestamp) VALUES
    (1, 'WorkflowException', 'WorkflowException', 'output', 'Description', DEFAULT);

INSERT INTO user_parameters (id, name, payload_location, label, type, description, is_required, max_length, allowable_chars, creation_timestamp) VALUES
    (1, 'cloudOwner', 'cloudConfiguration', 'Cloud Owner', 'text', '', true, 7, '', DEFAULT),
    (2, 'operations_timeout', 'userParams', 'Operations Timeout', 'text', '', true, 50, '', DEFAULT),
    (3, 'existing_software_version', 'userParams', 'Existing Software Version', 'text', '', true, 50, '', DEFAULT),
    (4, 'tenantId', 'cloudConfiguration', 'Tenant/Project ID', 'text', '', true, 36, '', DEFAULT),
    (5, 'new_software_version', 'userParams', 'New Software Version', 'text', '', true, 50, '', DEFAULT),
    (6, 'lcpCloudRegionId', 'cloudConfiguration', 'Cloud Region ID', 'text', '', true, 7, '', DEFAULT);

INSERT INTO allotted_resource (model_uuid, model_invariant_uuid, model_version, model_name, tosca_node_type, subcategory, description, creation_timestamp) VALUES
    ('f6b7d4c6-e8a4-46e2-81bc-31cad5072842', 'b7a1b78e-6b6b-4b36-9698-8c9530da14af', '1.0', 'Tunnel_Xconn', '', '', '', '2017-05-26 15:08:24');

INSERT INTO bbname_selection_reference (id, controller_actor, scope, action, bb_name) VALUES
    (1, 'APPC', 'vfModule', 'healthCheck', 'GenericVnfHealthCheckBB'),
    (2, 'APPC', 'vfModule', 'configScaleOut', 'ConfigurationScaleOutBB'),
    (3, 'APPC', 'vnf', 'healthCheck', 'GenericVnfHealthCheckBB');

INSERT INTO building_block_detail (id, building_block_name, resource_type, target_action) VALUES
    (104, 'AssignServiceInstanceBB', 'SERVICE', 'ASSIGN'),
    (105, 'AssignVnfBB', 'VNF', 'ASSIGN'),
    (106, 'AssignVolumeGroupBB', 'VOLUME_GROUP', 'ASSIGN'),
    (107, 'AssignVfModuleBB', 'VF_MODULE', 'ASSIGN'),
    (108, 'AssignNetworkBB', 'NETWORK', 'ASSIGN'),
    (109, 'AssignNetwork1802BB', 'NETWORK', 'ASSIGN'),
    (110, 'UnassignServiceInstanceBB', 'SERVICE', 'UNASSIGN'),
    (111, 'UnassignVnfBB', 'VNF', 'UNASSIGN'),
    (112, 'UnassignVolumeGroupBB', 'VOLUME_GROUP', 'UNASSIGN'),
    (113, 'UnassignVfModuleBB', 'VF_MODULE', 'UNASSIGN'),
    (114, 'UnassignNetwork1802BB', 'NETWORK', 'UNASSIGN'),
    (115, 'UnassignNetworkBB', 'NETWORK', 'UNASSIGN'),
    (116, 'ActivateServiceInstanceBB', 'SERVICE', 'ACTIVATE'),
    (117, 'ActivateVnfBB', 'VNF', 'ACTIVATE'),
    (118, 'ActivateVolumeGroupBB', 'VOLUME_GROUP', 'ACTIVATE'),
    (119, 'ActivateVfModuleBB', 'VF_MODULE', 'ACTIVATE'),
    (120, 'ActivateNetworkBB', 'NETWORK', 'ACTIVATE'),
    (121, 'ActivateNetworkCollectionBB', 'NETWORK', 'ACTIVATE'),
    (122, 'DeactivateServiceInstanceBB', 'SERVICE', 'DEACTIVATE'),
    (123, 'DeactivateVnfBB', 'VNF', 'DEACTIVATE'),
    (124, 'DeactivateVolumeGroupBB', 'VOLUME_GROUP', 'DEACTIVATE'),
    (125, 'DeactivateVfModuleBB', 'VF_MODULE', 'DEACTIVATE'),
    (126, 'DeactivateNetworkBB', 'NETWORK', 'DEACTIVATE'),
    (127, 'ChangeModelServiceInstanceBB', 'SERVICE', 'CHANGE_MODEL'),
    (128, 'ChangeModelVnfBB', 'VNF', 'CHANGE_MODEL'),
    (129, 'ChangeModelVfModuleBB', 'VF_MODULE', 'CHANGE_MODEL'),
    (130, 'CreateVolumeGroupBB', 'VOLUME_GROUP', 'CREATE'),
    (131, 'CreateVfModuleBB', 'VF_MODULE', 'CREATE'),
    (132, 'CreateNetworkBB', 'NETWORK', 'CREATE'),
    (133, 'CreateNetworkCollectionBB', 'NETWORK', 'CREATE'),
    (134, 'DeleteVolumeGroupBB', 'VOLUME_GROUP', 'DELETE'),
    (135, 'DeleteVfModuleBB', 'VF_MODULE', 'DELETE'),
    (136, 'DeleteNetworkBB', 'NETWORK', 'DELETE'),
    (137, 'DeleteNetworkCollectionBB', 'NETWORK', 'DELETE'),
    (138, 'AssignAndActivateVpnBondingLinksBB', 'NO_VALIDATE', 'CUSTOM'),
    (139, 'AvpnAssignServiceInstanceBB', 'NO_VALIDATE', 'CUSTOM'),
    (140, 'CreateCustomerVpnBindingBB', 'NO_VALIDATE', 'CUSTOM'),
    (141, 'SniroHoming', 'NO_VALIDATE', 'CUSTOM'),
    (142, 'DeactivateAndUnassignVpnBondingLinksBB', 'NO_VALIDATE', 'CUSTOM'),
    (143, 'DeactivateNetworkCollectionBB', 'NO_VALIDATE', 'CUSTOM'),
    (144, 'AAICheckVnfInMaintBB', 'NO_VALIDATE', 'CUSTOM'),
    (145, 'AAISetVnfInMaintBB', 'NO_VALIDATE', 'CUSTOM'),
    (146, 'AAIUnsetVnfInMaintBB', 'NO_VALIDATE', 'CUSTOM'),
    (147, 'SDNOVnfHealthCheckBB', 'NO_VALIDATE', 'CUSTOM'),
    (148, 'VNF-Macro-Replace', 'NO_VALIDATE', 'CUSTOM'),
    (149, 'HomingBB', 'NO_VALIDATE', 'CUSTOM'),
    (150, 'VNFSetInMaintFlagActivity', 'NO_VALIDATE', 'CUSTOM'),
    (151, 'VNFCheckPserversLockedFlagActivity', 'NO_VALIDATE', 'CUSTOM'),
    (152, 'VNFCheckInMaintFlagActivity', 'NO_VALIDATE', 'CUSTOM'),
    (153, 'VNFCheckClosedLoopDisabledFlagActivity', 'NO_VALIDATE', 'CUSTOM'),
    (154, 'VNFSetClosedLoopDisabledFlagActivity', 'NO_VALIDATE', 'CUSTOM'),
    (155, 'VNFUnsetClosedLoopDisabledFlagActivity', 'NO_VALIDATE', 'CUSTOM'),
    (156, 'VNFLockActivity', 'NO_VALIDATE', 'CUSTOM'),
    (157, 'VNFUnlockActivity', 'NO_VALIDATE', 'CUSTOM'),
    (158, 'VNFStopActivity', 'NO_VALIDATE', 'CUSTOM'),
    (159, 'VNFStartActivity', 'NO_VALIDATE', 'CUSTOM'),
    (160, 'VNFSnapShotActivity', 'NO_VALIDATE', 'CUSTOM'),
    (161, 'FlowCompleteActivity', 'NO_VALIDATE', 'CUSTOM'),
    (162, 'PauseForManualTaskActivity', 'NO_VALIDATE', 'CUSTOM'),
    (163, 'DistributeTrafficActivity', 'NO_VALIDATE', 'CUSTOM'),
    (164, 'DistributeTrafficCheckActivity', 'NO_VALIDATE', 'CUSTOM'),
    (165, 'VNFHealthCheckActivity', 'NO_VALIDATE', 'CUSTOM'),
    (166, 'VNFQuiesceTrafficActivity', 'NO_VALIDATE', 'CUSTOM'),
    (167, 'VNFResumeTrafficActivity', 'NO_VALIDATE', 'CUSTOM'),
    (168, 'VNFUnsetInMaintFlagActivity', 'NO_VALIDATE', 'CUSTOM'),
    (169, 'VNFUpgradeBackupActivity', 'NO_VALIDATE', 'CUSTOM'),
    (170, 'VNFUpgradePostCheckActivity', 'NO_VALIDATE', 'CUSTOM'),
    (171, 'VNFUpgradePreCheckActivity', 'NO_VALIDATE', 'CUSTOM'),
    (172, 'VNFUpgradeSoftwareActivity', 'NO_VALIDATE', 'CUSTOM'),
    (173, 'VnfInPlaceSoftwareUpdate', 'NO_VALIDATE', 'CUSTOM');

ALTER TABLE building_block_detail ALTER COLUMN id RESTART WITH 174;

INSERT INTO building_block_rollback (id, building_block_name, action, rollback_building_block_name, rollback_action) VALUES
    (1, 'ActivateNetworkBB', NULL, 'DeactivateNetworkBB', NULL),
    (2, 'ActivatePnfBB', NULL, 'DeactivatePnfBB', NULL),
    (3, 'ActivateServiceInstanceBB', NULL, 'DeactivateServiceInstanceBB', NULL),
    (4, 'ActivateVfModuleBB', NULL, 'DeactivateVfModuleBB', NULL),
    (5, 'ActivateVnfBB', NULL, 'DeactivateVnfBB', NULL),
    (6, 'ActivateVolumeGroupBB', NULL, 'DeactivateVolumeGroupBB', NULL),
    (7, 'AssignNetworkBB', NULL, 'UnassignNetworkBB', NULL),
    (8, 'AssignServiceInstanceBB', NULL, 'UnassignServiceInstanceBB', NULL),
    (9, 'AssignVfModuleBB', NULL, 'UnassignVfModuleBB', NULL),
    (10, 'AssignVnfBB', NULL, 'UnassignVnfBB', NULL),
    (11, 'AssignVolumeGroupBB', NULL, 'UnassignVolumeGroupBB', NULL),
    (12, 'CreateNetworkBB', NULL, 'DeleteNetworkBB', NULL),
    (13, 'CreateNetworkCollectionBB', NULL, 'DeleteNetworkCollectionBB', NULL),
    (14, 'CreateVfModuleBB', NULL, 'DeleteVfModuleBB', NULL),
    (15, 'CreateVolumeGroupBB', NULL, 'DeleteVolumeGroupBB', NULL),
    (16, 'VNFSetInMaintFlagActivity', NULL, 'VNFUnsetInMaintFlagActivity', NULL),
    (17, 'VNFSetClosedLoopDisabledFlagActivity', NULL, 'VNFUnsetClosedLoopDisabledFlagActivity', NULL),
    (18, 'VNFLockActivity', NULL, 'VNFUnlockActivity', NULL),
    (19, 'VNFStopActivity', NULL, 'VNFStartActivity', NULL),
    (20, 'VNFQuiesceTrafficActivity', NULL, 'VNFResumeTrafficActivity', NULL),
    (21, 'EtsiVnfInstantiateBB', NULL, 'EtsiVnfDeleteBB', NULL),
    (22, 'AddFabricConfigurationBB', NULL, 'DeleteFabricConfigurationBB', NULL);

INSERT INTO identity_services (id, identity_url, mso_id, mso_pass, admin_tenant, member_role, tenant_metadata, identity_server_type, identity_authentication_type, last_updated_by, creation_timestamp, update_timestamp, project_domain_name, user_domain_name) VALUES
    ('MTN13', 'http://localhost:28090/v2.0', 'm93945', '93937EA01B94A10A49279D4572B48369', 'admin', 'admin', true, 'KEYSTONE', 'USERNAME_PASSWORD', 'MSO_USER', '2018-07-17 14:02:33', '2018-07-17 14:02:33', NULL, NULL);

INSERT INTO cloudify_managers (id, cloudify_url, username, password, version, last_updated_by, creation_timestamp, update_timestamp) VALUES
    ('mtn13', 'http://localhost:28090/v2.0', 'm93945', '93937EA01B94A10A49279D4572B48369', NULL, 'MSO_USER', '2018-07-17 14:05:08', '2018-07-17 14:05:08');

INSERT INTO instance_group (model_uuid, model_name, model_invariant_uuid, model_version, tosca_node_type, role, object_type, creation_timestamp, cr_model_uuid, instance_group_type) VALUES
    ('21e43a7c-d823-4f5b-a427-5235f63035ff', 'dror_cr_network_resource_1806..NetworkCollection..0', '81c94263-c01e-4046-b0c7-51878d658eab', '1', 'org.openecomp.groups.NetworkCollection', 'SUB_INTERFACE', 'L3_NETWORK', DEFAULT, '5e3fca45-e2d8-4987-bef1-016d9bda1a8c', 'L3_NETWORK');

INSERT INTO collection_resource (model_uuid, model_name, model_invariant_uuid, model_version, tosca_node_type, description, creation_timestamp) VALUES
    ('5e3fca45-e2d8-4987-bef1-016d9bda1a8c', 'Dror_CR_Network_Resource_1806', 'fe243154-ac18-405f-94c2-ef629d26b8bb', '2.0', 'org.openecomp.resource.cr.DrorCrNetworkResource1806', 'Creation date: 07/25/18', DEFAULT);

INSERT INTO configuration (model_uuid, model_invariant_uuid, model_version, model_name, tosca_node_type, description, creation_timestamp) VALUES
    ('c59a41ca-9b3b-11e8-98d0-529269fb1459', '15881e64-9b3c-11e8-98d0-529269fb1459', 'testModelVersion', 'testModelName', 'testToscaModelType', 'testConfigurationDescription', '2018-07-17 14:05:08');

INSERT INTO controller_selection_reference (vnf_type, controller_name, action_category) VALUES
    ('vLoadBalancerMS/vLoadBalancerMS 0', 'APPC', 'ConfigScaleOut'),
    ('vLoadBalancerMS/vLoadBalancerMS 0', 'APPC', 'HealthCheck');

INSERT INTO vnfc_customization (model_customization_uuid, model_instance_name, model_uuid, model_invariant_uuid, model_version, model_name, tosca_node_type, description, creation_timestamp, resource_input, vnfc_instance_group_customization_id) VALUES
    ('9bcce658-9b37-11e8-98d0-529269fb1459', 'testModelInstanceName', 'b25735fe-9b37-11e8-98d0-529269fb1459', 'ba7e6ef0-9b37-11e8-98d0-529269fb1459', 'testModelVersion', 'testModelName', 'toscaNodeType', 'testVnfcCustomizationDescription', '2018-07-17 14:05:08', NULL, NULL);

INSERT INTO heat_environment (artifact_uuid, name, version, description, body, artifact_checksum, creation_timestamp) VALUES
    ('fefb1601-4222-11e7-9252-005056850d2e', 'module_nso.env', '2', 'Auto-generated HEAT Environment deployment artifact', 'parameters:
  availability_zone_0: "alln-zone-1"
  nso_flavor_name: "citeis.1vCPUx2GB"
  nso_image_name: "RHEL-6.8-BASE-20160912"
  nso_name_0: "zrdm3vamp01nso001"
  nso_oam_ip_0: "172.18.25.175"
  nso_oam_net_gw: "172.18.25.1"
  nso_oam_net_mask: "255.255.255.0"
  nso_sec_grp_id: "36f48d82-f099-4437-bfbc-70d9e5d420d1"
  nso_srv_grp_id: "e431c477-5bd1-476a-bfa9-e4ce16b8356b"
  oam_net_id: "nso_oam"
  vf_module_id: "145cd730797234b4a40aa99335abc143"
  vnf_id: "730797234b4a40aa99335157b02871cd"
  vnf_name: "Mobisupport"
', 'MWI2ODY0Yjc1NDJjNWU1NjdkMTAyMjVkNzFmZDU0MzA=', '2017-11-27 08:42:58'),
    ('fefb1751-4333-11e7-9252-005056850d2e', 'module_nso.env', '2', 'Auto-generated HEAT Environment deployment artifact', 'parameters:
  availability_zone_0: "alln-zone-1"
  nso_flavor_name: "citeis.1vCPUx2GB"
  nso_image_name: "RHEL-6.8-BASE-20160912"
  nso_name_0: "zrdm3vamp01nso001"
  nso_oam_ip_0: "172.18.25.175"
  nso_oam_net_gw: "172.18.25.1"
  nso_oam_net_mask: "255.255.255.0"
  nso_sec_grp_id: "36f48d82-f099-4437-bfbc-70d9e5d420d1"
  nso_srv_grp_id: "e431c477-5bd1-476a-bfa9-e4ce16b8356b"
  oam_net_id: "nso_oam"
  vf_module_id: "145cd730797234b4a40aa99335abc143"
  vnf_id: "730797234b4a40aa99335157b02871cd"
  vnf_name: "Mobisupport"
', 'MWI2ODY0Yjc1NDJjNWU1NjdkMTAyMjVkNzFmZDU0MzA=', '2017-11-27 08:42:58');

INSERT INTO heat_files (artifact_uuid, name, version, description, body, artifact_checksum, creation_timestamp) VALUES
    ('00535bdd-0878-4478-b95a-c575c742bfb0', 'nimbus-ethernet-gw', '1', 'created from csar', 'DEVICE=$dev
BOOTPROTO=none
NM_CONTROLLED=no
IPADDR=$ip
NETMASK=$netmask
GATEWAY=$gateway
', 'MANUAL RECORD', '2017-01-21 23:56:43');

INSERT INTO heat_template (artifact_uuid, name, version, description, body, timeout_minutes, artifact_checksum, creation_timestamp) VALUES
    ('aa874603-4222-11e7-9252-005056850d2e', 'module_mns_zrdm3frwl01exn_01_rgvm_1.yml', '1', 'created from csar', 'heat_template_version: 2013-05-23 description: heat template that creates TEST VNF parameters: TEST_server_name: type: string label: TEST server name description: TEST server name TEST_image_name: type: string label: image name description: TEST image name TEST_flavor_name: type: string label: TEST flavor name description: flavor name of TEST instance TEST_Role_net_name: type: string label: TEST network name description: TEST network name TEST_vnf_id: type: string label: TEST VNF Id description: TEST VNF Id resources:TEST: type: OS::Nova::Server properties: name: { get_param: TEST_server_name } image: { get_param: TEST_image_name } flavor: { get_param: TEST_flavor_name } networks: - port: { get_resource: TEST_port_0} metadata: vnf_id: {get_param: TEST_vnf_id} TEST_port_0: type: OS::Neutron::Port properties: network: { get_param: TEST_Role_net_name }', 60, 'MANUAL RECORD', '2017-01-21 23:26:56'),
    ('ff874603-4222-11e7-9252-005056850d2e', 'module_mns_zrdm3frwl01exn_01_rgvm_1.yml', '1', 'created from csar', 'heat_template_version: 2013-05-23 description: heat template that creates TEST VNF parameters: TEST_server_name: type: string label: TEST server name description: TEST server name TEST_image_name: type: string label: image name description: TEST image name TEST_flavor_name: type: string label: TEST flavor name description: flavor name of TEST instance TEST_Role_net_name: type: string label: TEST network name description: TEST network name TEST_vnf_id: type: string label: TEST VNF Id description: TEST VNF Id resources:TEST: type: OS::Nova::Server properties: name: { get_param: TEST_server_name } image: { get_param: TEST_image_name } flavor: { get_param: TEST_flavor_name } networks: - port: { get_resource: TEST_port_0} metadata: vnf_id: {get_param: TEST_vnf_id} TEST_port_0: type: OS::Neutron::Port properties: network: { get_param: TEST_Role_net_name }', 60, 'MANUAL RECORD', '2017-01-21 23:26:56'),
    ('ff87482f-4222-11e7-9252-005056850d2e', 'module_mns_zrdm3frwl01exn_01_rgvm_1.yml', '1', 'created from csar', 'heat_template_version: 2013-05-23 description: heat template that creates TEST VNF parameters: TEST_server_name: type: string label: TEST server name description: TEST server name TEST_image_name: type: string label: image name description: TEST image name TEST_flavor_name: type: string label: TEST flavor name description: flavor name of TEST instance TEST_Role_net_name: type: string label: TEST network name description: TEST network name TEST_vnf_id: type: string label: TEST VNF Id description: TEST VNF Id resources:TEST: type: OS::Nova::Server properties: name: { get_param: TEST_server_name } image: { get_param: TEST_image_name } flavor: { get_param: TEST_flavor_name } networks: - port: { get_resource: TEST_port_0} metadata: vnf_id: {get_param: TEST_vnf_id} TEST_port_0: type: OS::Neutron::Port properties: network: { get_param: TEST_Role_net_name }', 60, 'MANUAL RECORD', '2017-01-21 23:26:56');

INSERT INTO network_recipe (id, model_name, action, description, orchestration_uri, network_param_xsd, recipe_timeout, service_type, creation_timestamp, version_str, resource_category, resource_sub_category) VALUES
    (1, 'CONTRAIL_BASIC', 'CREATE', '', '/mso/async/services/CreateNetworkV2', '', 180, '', '2016-09-14 19:00:57', '1', NULL, NULL),
    (2, 'CONTRAIL_BASIC', 'DELETE', '', '/mso/async/services/DeleteNetworkV2', '', 180, '', '2016-09-14 19:00:57', '1', NULL, NULL),
    (3, 'CONTRAIL_BASIC', 'UPDATE', '', '/mso/async/services/UpdateNetworkV2', '', 180, '', '2016-09-14 19:00:57', '1', NULL, NULL),
    (4, 'CONTRAIL_SHARED', 'CREATE', '', '/mso/async/services/CreateNetworkV2', '', 180, '', '2016-09-14 19:00:57', '1', NULL, NULL),
    (5, 'CONTRAIL_SHARED', 'UPDATE', '', '/mso/async/services/UpdateNetworkV2', '', 180, '', '2016-09-14 19:00:57', '1', NULL, NULL),
    (6, 'CONTRAIL_SHARED', 'DELETE', '', '/mso/async/services/DeleteNetworkV2', '', 180, '', '2016-09-14 19:00:57', '1', NULL, NULL),
    (7, 'CONTRAIL_EXTERNAL', 'CREATE', '', '/mso/async/services/CreateNetworkV2', '', 180, '', '2016-09-14 19:00:57', '1', NULL, NULL),
    (8, 'CONTRAIL_EXTERNAL', 'UPDATE', '', '/mso/async/services/UpdateNetworkV2', '', 180, '', '2016-09-14 19:00:57', '1', NULL, NULL),
    (9, 'CONTRAIL_EXTERNAL', 'DELETE', '', '/mso/async/services/DeleteNetworkV2', '', 180, '', '2016-09-14 19:00:57', '1', NULL, NULL),
    (10, 'CONTRAIL30_BASIC', 'CREATE', '', '/mso/async/services/CreateNetworkV2', '', 180, '', '2016-05-26 14:48:13', '1', NULL, NULL),
    (11, 'CONTRAIL30_BASIC', 'UPDATE', '', '/mso/async/services/UpdateNetworkV2', '', 180, '', '2016-05-26 14:48:13', '1', NULL, NULL),
    (12, 'CONTRAIL30_BASIC', 'DELETE', '', '/mso/async/services/DeleteNetworkV2', '', 180, '', '2016-05-26 14:48:13', '1', NULL, NULL),
    (13, 'NEUTRON_BASIC', 'CREATE', '', '/mso/async/services/CreateNetworkV2', '', 180, '', '2016-06-01 19:54:51', '1', NULL, NULL),
    (17, 'VID_DEFAULT', 'createInstance', 'VID_DEFAULT recipe to create network if no custom BPMN flow is found', '/mso/async/services/CreateNetworkInstance', '', 180, '', '2016-09-14 19:18:20', '1.0', NULL, NULL),
    (18, 'VID_DEFAULT', 'updateInstance', 'VID_DEFAULT recipe to update network if no custom BPMN flow is found', '/mso/async/services/UpdateNetworkInstance', '', 180, '', '2016-09-14 19:18:20', '1.0', NULL, NULL),
    (19, 'VID_DEFAULT', 'deleteInstance', 'VID_DEFAULT recipe to delete network if no custom BPMN flow is found', '/mso/async/services/DeleteNetworkInstance', '', 180, '', '2016-09-14 19:18:20', '1.0', NULL, NULL),
    (124, 'CONTRAIL30_MPSCE', 'CREATE', '', '/mso/async/services/CreateNetworkV2', '', 180, '', '2016-10-18 18:47:52', '1', NULL, NULL),
    (126, 'CONTRAIL30_MPSCE', 'UPDATE', '', '/mso/async/services/UpdateNetworkV2', '', 180, '', '2016-10-18 18:47:52', '1', NULL, NULL),
    (128, 'CONTRAIL30_MPSCE', 'DELETE', '', '/mso/async/services/DeleteNetworkV2', '', 180, '', '2016-10-18 18:47:52', '1', NULL, NULL),
    (141, 'CONTRAIL30_L2NODHCP', 'CREATE', '', '/mso/async/services/CreateNetworkV2', '', 180, '', '2017-01-03 20:12:46', '1', NULL, NULL),
    (144, 'CONTRAIL30_L2NODHCP', 'UPDATE', '', '/mso/async/services/UpdateNetworkV2', '', 180, '', '2017-01-03 20:12:46', '1', NULL, NULL),
    (147, 'CONTRAIL30_L2NODHCP', 'DELETE', '', '/mso/async/services/DeleteNetworkV2', '', 180, '', '2017-01-03 20:12:46', '1', NULL, NULL),
    (169, 'CONTRAIL30_GNDIRECT', 'CREATE', '', '/mso/async/services/CreateNetworkV2', '', 180, '', '2017-01-17 20:25:34', '1', NULL, NULL),
    (172, 'CONTRAIL30_GNDIRECT', 'UPDATE', '', '/mso/async/services/UpdateNetworkV2', '', 180, '', '2017-01-17 20:25:34', '1', NULL, NULL),
    (175, 'CONTRAIL30_GNDIRECT', 'DELETE', '', '/mso/async/services/DeleteNetworkV2', '', 180, '', '2017-01-17 20:25:34', '1', NULL, NULL),
    (176, 'NEUTRON_BASIC', 'DELETE', '', '/mso/async/services/DeleteNetworkV2', '', 180, '', '2017-09-22 18:47:31', '1', NULL, NULL),
    (177, 'NEUTRON_BASIC', 'UPDATE', '', '/mso/async/services/UpdateNetworkV2', '', 180, '', '2017-09-22 18:47:31', '1', NULL, NULL);

INSERT INTO northbound_request_ref_lookup (id, request_scope, macro_action, action, is_alacarte, min_api_version, max_api_version, is_toplevelflow, cloud_owner) VALUES
    (86, 'Service', 'Service-Create', 'createInstance', true, 7, 7, true, 'cloudOwner'),
    (87, 'Service', 'Service-Delete', 'deleteInstance', true, 7, 7, true, 'cloudOwner'),
    (88, 'Service', 'Service-Macro-Assign', 'assignInstance', false, 7, 7, true, 'cloudOwner'),
    (89, 'Service', 'Service-Macro-Activate', 'activateInstance', false, 7, 7, true, 'cloudOwner'),
    (90, 'Service', 'Service-Macro-Unassign', 'unassignInstance', false, 7, 7, true, 'cloudOwner'),
    (91, 'Service', 'Service-Macro-Create', 'createInstance', false, 7, 7, true, 'cloudOwner'),
    (92, 'Service', 'Service-Macro-Delete', 'deleteInstance', false, 7, 7, true, 'cloudOwner'),
    (93, 'Network', 'Network-Create', 'createInstance', true, 7, 7, true, 'cloudOwner'),
    (94, 'Network', 'Network-Delete', 'deleteInstance', true, 7, 7, true, 'cloudOwner'),
    (95, 'Vnf', 'VNF-Macro-Recreate', 'replaceInstance', false, 7, 7, false, 'cloudOwner'),
    (96, 'Vnf', 'VNF-Macro-Replace', 'internalReplace', false, 7, 7, false, 'cloudOwner'),
    (97, 'Vnf', 'VNF-Create', 'createInstance', true, 7, 7, true, 'cloudOwner'),
    (98, 'Vnf', 'VNF-Delete', 'deleteInstance', true, 7, 7, true, 'cloudOwner'),
    (99, 'VolumeGroup', 'VolumeGroup-Create', 'createInstance', true, 7, 7, true, 'cloudOwner'),
    (100, 'VolumeGroup', 'VolumeGroup-Delete', 'deleteInstance', true, 7, 7, true, 'cloudOwner'),
    (101, 'VfModule', 'VFModule-Create', 'createInstance', true, 7, 7, true, 'cloudOwner'),
    (102, 'VfModule', 'VFModule-Delete', 'deleteInstance', true, 7, 7, true, 'cloudOwner'),
    (103, 'VfModule', 'VFModule-DeactivateAndCloudDelete', 'deactivateAndCloudDelete', true, 7, 7, true, 'cloudOwner'),
    (104, 'NetworkCollection', 'NetworkCollection-Macro-Create', 'createInstance', false, 7, 7, true, 'cloudOwner'),
    (105, 'NetworkCollection', 'NetworkCollection-Macro-Delete', 'deleteInstance', false, 7, 7, true, 'cloudOwner'),
    (106, 'InstanceGroup', 'InstanceGroup-Create', 'createInstance', true, 7, 7, true, 'cloudOwner'),
    (107, 'InstanceGroup', 'InstanceGroup-Delete', 'deleteInstance', true, 7, 7, true, 'cloudOwner'),
    (108, 'InstanceGroupMembers', 'InstanceGroupMembers-Add', 'addMembers', true, 7, 7, true, 'cloudOwner'),
    (109, 'InstanceGroupMembers', 'InstanceGroupMembers-Remove', 'removeMembers', true, 7, 7, true, 'cloudOwner');

ALTER TABLE northbound_request_ref_lookup ALTER COLUMN id RESTART WITH 110;

INSERT INTO orchestration_status_state_transition_directive (id, resource_type, orchestration_status, target_action, flow_directive) VALUES
    (686, 'SERVICE', 'PRECREATED', 'ASSIGN', 'CONTINUE'),
    (687, 'VNF', 'PRECREATED', 'ASSIGN', 'CONTINUE'),
    (688, 'VOLUME_GROUP', 'PRECREATED', 'ASSIGN', 'CONTINUE'),
    (689, 'VF_MODULE', 'PRECREATED', 'ASSIGN', 'CONTINUE'),
    (690, 'NETWORK', 'PRECREATED', 'ASSIGN', 'CONTINUE'),
    (691, 'SERVICE', 'INVENTORIED', 'ASSIGN', 'CONTINUE'),
    (692, 'VNF', 'INVENTORIED', 'ASSIGN', 'CONTINUE'),
    (693, 'VOLUME_GROUP', 'INVENTORIED', 'ASSIGN', 'FAIL'),
    (694, 'VF_MODULE', 'INVENTORIED', 'ASSIGN', 'CONTINUE'),
    (695, 'NETWORK', 'INVENTORIED', 'ASSIGN', 'CONTINUE'),
    (696, 'SERVICE', 'ASSIGNED', 'ASSIGN', 'SILENT_SUCCESS'),
    (697, 'VNF', 'ASSIGNED', 'ASSIGN', 'SILENT_SUCCESS'),
    (698, 'VOLUME_GROUP', 'ASSIGNED', 'ASSIGN', 'SILENT_SUCCESS'),
    (699, 'VF_MODULE', 'ASSIGNED', 'ASSIGN', 'SILENT_SUCCESS'),
    (700, 'NETWORK', 'ASSIGNED', 'ASSIGN', 'SILENT_SUCCESS'),
    (701, 'SERVICE', 'CREATED', 'ASSIGN', 'SILENT_SUCCESS'),
    (702, 'VNF', 'CREATED', 'ASSIGN', 'CONTINUE'),
    (703, 'VOLUME_GROUP', 'CREATED', 'ASSIGN', 'FAIL'),
    (704, 'VF_MODULE', 'CREATED', 'ASSIGN', 'SILENT_SUCCESS'),
    (705, 'NETWORK', 'CREATED', 'ASSIGN', 'SILENT_SUCCESS'),
    (706, 'SERVICE', 'ACTIVE', 'ASSIGN', 'SILENT_SUCCESS'),
    (707, 'VNF', 'ACTIVE', 'ASSIGN', 'SILENT_SUCCESS'),
    (708, 'VOLUME_GROUP', 'ACTIVE', 'ASSIGN', 'SILENT_SUCCESS'),
    (709, 'VF_MODULE', 'ACTIVE', 'ASSIGN', 'SILENT_SUCCESS'),
    (710, 'NETWORK', 'ACTIVE', 'ASSIGN', 'SILENT_SUCCESS'),
    (711, 'SERVICE', 'PENDING_CREATE', 'ASSIGN', 'FAIL'),
    (712, 'VNF', 'PENDING_CREATE', 'ASSIGN', 'FAIL'),
    (713, 'VOLUME_GROUP', 'PENDING_CREATE', 'ASSIGN', 'FAIL'),
    (714, 'VF_MODULE', 'PENDING_CREATE', 'ASSIGN', 'CONTINUE'),
    (715, 'NETWORK', 'PENDING_CREATE', 'ASSIGN', 'SILENT_SUCCESS'),
    (716, 'SERVICE', 'PENDING_DELETE', 'ASSIGN', 'SILENT_SUCCESS'),
    (717, 'VNF', 'PENDING_DELETE', 'ASSIGN', 'SILENT_SUCCESS'),
    (718, 'VOLUME_GROUP', 'PENDING_DELETE', 'ASSIGN', 'FAIL'),
    (719, 'VF_MODULE', 'PENDING_DELETE', 'ASSIGN', 'SILENT_SUCCESS'),
    (720, 'NETWORK', 'PENDING_DELETE', 'ASSIGN', 'SILENT_SUCCESS'),
    (721, 'SERVICE', 'PENDING_ACTIVATION', 'ASSIGN', 'FAIL'),
    (722, 'VNF', 'PENDING_ACTIVATION', 'ASSIGN', 'FAIL'),
    (723, 'VOLUME_GROUP', 'PENDING_ACTIVATION', 'ASSIGN', 'FAIL'),
    (724, 'VF_MODULE', 'PENDING_ACTIVATION', 'ASSIGN', 'SILENT_SUCCESS'),
    (725, 'NETWORK', 'PENDING_ACTIVATION', 'ASSIGN', 'FAIL'),
    (726, 'SERVICE', 'PENDING', 'ASSIGN', 'FAIL'),
    (727, 'VNF', 'PENDING', 'ASSIGN', 'FAIL'),
    (728, 'VOLUME_GROUP', 'PENDING', 'ASSIGN', 'SILENT_SUCCESS'),
    (729, 'VF_MODULE', 'PENDING', 'ASSIGN', 'FAIL'),
    (730, 'NETWORK', 'PENDING', 'ASSIGN', 'FAIL'),
    (731, 'SERVICE', 'PRECREATED', 'UNASSIGN', 'SILENT_SUCCESS'),
    (732, 'VNF', 'PRECREATED', 'UNASSIGN', 'SILENT_SUCCESS'),
    (733, 'VOLUME_GROUP', 'PRECREATED', 'UNASSIGN', 'SILENT_SUCCESS'),
    (734, 'VF_MODULE', 'PRECREATED', 'UNASSIGN', 'SILENT_SUCCESS'),
    (735, 'NETWORK', 'PRECREATED', 'UNASSIGN', 'SILENT_SUCCESS'),
    (736, 'SERVICE', 'INVENTORIED', 'UNASSIGN', 'CONTINUE'),
    (737, 'VNF', 'INVENTORIED', 'UNASSIGN', 'CONTINUE'),
    (738, 'VOLUME_GROUP', 'INVENTORIED', 'UNASSIGN', 'FAIL'),
    (739, 'VF_MODULE', 'INVENTORIED', 'UNASSIGN', 'CONTINUE'),
    (740, 'NETWORK', 'INVENTORIED', 'UNASSIGN', 'CONTINUE'),
    (741, 'SERVICE', 'ASSIGNED', 'UNASSIGN', 'CONTINUE'),
    (742, 'VNF', 'ASSIGNED', 'UNASSIGN', 'CONTINUE'),
    (743, 'VOLUME_GROUP', 'ASSIGNED', 'UNASSIGN', 'CONTINUE'),
    (744, 'VF_MODULE', 'ASSIGNED', 'UNASSIGN', 'CONTINUE'),
    (745, 'NETWORK', 'ASSIGNED', 'UNASSIGN', 'CONTINUE'),
    (746, 'SERVICE', 'CREATED', 'UNASSIGN', 'CONTINUE'),
    (747, 'VNF', 'CREATED', 'UNASSIGN', 'CONTINUE'),
    (748, 'VOLUME_GROUP', 'CREATED', 'UNASSIGN', 'FAIL'),
    (749, 'VF_MODULE', 'CREATED', 'UNASSIGN', 'FAIL'),
    (750, 'NETWORK', 'CREATED', 'UNASSIGN', 'FAIL'),
    (751, 'SERVICE', 'ACTIVE', 'UNASSIGN', 'FAIL'),
    (752, 'VNF', 'ACTIVE', 'UNASSIGN', 'FAIL'),
    (753, 'VOLUME_GROUP', 'ACTIVE', 'UNASSIGN', 'FAIL'),
    (754, 'VF_MODULE', 'ACTIVE', 'UNASSIGN', 'FAIL'),
    (755, 'NETWORK', 'ACTIVE', 'UNASSIGN', 'FAIL'),
    (756, 'SERVICE', 'PENDING_CREATE', 'UNASSIGN', 'FAIL'),
    (757, 'VNF', 'PENDING_CREATE', 'UNASSIGN', 'FAIL'),
    (758, 'VOLUME_GROUP', 'PENDING_CREATE', 'UNASSIGN', 'FAIL'),
    (759, 'VF_MODULE', 'PENDING_CREATE', 'UNASSIGN', 'CONTINUE'),
    (760, 'NETWORK', 'PENDING_CREATE', 'UNASSIGN', 'CONTINUE'),
    (761, 'SERVICE', 'PENDING_DELETE', 'UNASSIGN', 'CONTINUE'),
    (762, 'VNF', 'PENDING_DELETE', 'UNASSIGN', 'CONTINUE'),
    (763, 'VOLUME_GROUP', 'PENDING_DELETE', 'UNASSIGN', 'FAIL'),
    (764, 'VF_MODULE', 'PENDING_DELETE', 'UNASSIGN', 'CONTINUE'),
    (765, 'NETWORK', 'PENDING_DELETE', 'UNASSIGN', 'CONTINUE'),
    (766, 'SERVICE', 'PENDING_ACTIVATION', 'UNASSIGN', 'FAIL'),
    (767, 'VNF', 'PENDING_ACTIVATION', 'UNASSIGN', 'FAIL'),
    (768, 'VOLUME_GROUP', 'PENDING_ACTIVATION', 'UNASSIGN', 'FAIL'),
    (769, 'VF_MODULE', 'PENDING_ACTIVATION', 'UNASSIGN', 'CONTINUE'),
    (770, 'NETWORK', 'PENDING_ACTIVATION', 'UNASSIGN', 'FAIL'),
    (771, 'SERVICE', 'PENDING', 'UNASSIGN', 'FAIL'),
    (772, 'VNF', 'PENDING', 'UNASSIGN', 'FAIL'),
    (773, 'VOLUME_GROUP', 'PENDING', 'UNASSIGN', 'CONTINUE'),
    (774, 'VF_MODULE', 'PENDING', 'UNASSIGN', 'FAIL'),
    (775, 'NETWORK', 'PENDING', 'UNASSIGN', 'FAIL'),
    (776, 'SERVICE', 'PRECREATED', 'ACTIVATE', 'FAIL'),
    (777, 'VNF', 'PRECREATED', 'ACTIVATE', 'FAIL'),
    (778, 'VOLUME_GROUP', 'PRECREATED', 'ACTIVATE', 'FAIL'),
    (779, 'VF_MODULE', 'PRECREATED', 'ACTIVATE', 'FAIL'),
    (780, 'NETWORK', 'PRECREATED', 'ACTIVATE', 'FAIL'),
    (781, 'SERVICE', 'INVENTORIED', 'ACTIVATE', 'FAIL'),
    (782, 'VNF', 'INVENTORIED', 'ACTIVATE', 'FAIL'),
    (783, 'VOLUME_GROUP', 'INVENTORIED', 'ACTIVATE', 'FAIL'),
    (784, 'VF_MODULE', 'INVENTORIED', 'ACTIVATE', 'FAIL'),
    (785, 'NETWORK', 'INVENTORIED', 'ACTIVATE', 'FAIL'),
    (786, 'SERVICE', 'ASSIGNED', 'ACTIVATE', 'CONTINUE'),
    (787, 'VNF', 'ASSIGNED', 'ACTIVATE', 'CONTINUE'),
    (788, 'VOLUME_GROUP', 'ASSIGNED', 'ACTIVATE', 'FAIL'),
    (789, 'VF_MODULE', 'ASSIGNED', 'ACTIVATE', 'FAIL'),
    (790, 'NETWORK', 'ASSIGNED', 'ACTIVATE', 'FAIL'),
    (791, 'SERVICE', 'CREATED', 'ACTIVATE', 'CONTINUE'),
    (792, 'VNF', 'CREATED', 'ACTIVATE', 'FAIL'),
    (793, 'VOLUME_GROUP', 'CREATED', 'ACTIVATE', 'CONTINUE'),
    (794, 'VF_MODULE', 'CREATED', 'ACTIVATE', 'CONTINUE'),
    (795, 'NETWORK', 'CREATED', 'ACTIVATE', 'CONTINUE'),
    (796, 'SERVICE', 'ACTIVE', 'ACTIVATE', 'SILENT_SUCCESS'),
    (797, 'VNF', 'ACTIVE', 'ACTIVATE', 'SILENT_SUCCESS'),
    (798, 'VOLUME_GROUP', 'ACTIVE', 'ACTIVATE', 'SILENT_SUCCESS'),
    (799, 'VF_MODULE', 'ACTIVE', 'ACTIVATE', 'SILENT_SUCCESS'),
    (800, 'NETWORK', 'ACTIVE', 'ACTIVATE', 'SILENT_SUCCESS'),
    (801, 'SERVICE', 'PENDING_CREATE', 'ACTIVATE', 'FAIL'),
    (802, 'VNF', 'PENDING_CREATE', 'ACTIVATE', 'FAIL'),
    (803, 'VOLUME_GROUP', 'PENDING_CREATE', 'ACTIVATE', 'FAIL'),
    (804, 'VF_MODULE', 'PENDING_CREATE', 'ACTIVATE', 'FAIL'),
    (805, 'NETWORK', 'PENDING_CREATE', 'ACTIVATE', 'FAIL'),
    (806, 'SERVICE', 'PENDING_DELETE', 'ACTIVATE', 'CONTINUE'),
    (807, 'VNF', 'PENDING_DELETE', 'ACTIVATE', 'CONTINUE'),
    (808, 'VOLUME_GROUP', 'PENDING_DELETE', 'ACTIVATE', 'FAIL'),
    (809, 'VF_MODULE', 'PENDING_DELETE', 'ACTIVATE', 'FAIL'),
    (810, 'NETWORK', 'PENDING_DELETE', 'ACTIVATE', 'FAIL'),
    (811, 'SERVICE', 'PENDING_ACTIVATION', 'ACTIVATE', 'FAIL'),
    (812, 'VNF', 'PENDING_ACTIVATION', 'ACTIVATE', 'FAIL'),
    (813, 'VOLUME_GROUP', 'PENDING_ACTIVATION', 'ACTIVATE', 'FAIL'),
    (814, 'VF_MODULE', 'PENDING_ACTIVATION', 'ACTIVATE', 'SILENT_SUCCESS'),
    (815, 'NETWORK', 'PENDING_ACTIVATION', 'ACTIVATE', 'FAIL'),
    (816, 'SERVICE', 'PENDING', 'ACTIVATE', 'FAIL'),
    (817, 'VNF', 'PENDING', 'ACTIVATE', 'FAIL'),
    (818, 'VOLUME_GROUP', 'PENDING', 'ACTIVATE', 'FAIL'),
    (819, 'VF_MODULE', 'PENDING', 'ACTIVATE', 'FAIL'),
    (820, 'NETWORK', 'PENDING', 'ACTIVATE', 'FAIL'),
    (821, 'SERVICE', 'PRECREATED', 'DEACTIVATE', 'FAIL'),
    (822, 'VNF', 'PRECREATED', 'DEACTIVATE', 'FAIL'),
    (823, 'VOLUME_GROUP', 'PRECREATED', 'DEACTIVATE', 'FAIL'),
    (824, 'VF_MODULE', 'PRECREATED', 'DEACTIVATE', 'FAIL'),
    (825, 'NETWORK', 'PRECREATED', 'DEACTIVATE', 'FAIL'),
    (826, 'SERVICE', 'INVENTORIED', 'DEACTIVATE', 'FAIL'),
    (827, 'VNF', 'INVENTORIED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (828, 'VOLUME_GROUP', 'INVENTORIED', 'DEACTIVATE', 'FAIL'),
    (829, 'VF_MODULE', 'INVENTORIED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (830, 'NETWORK', 'INVENTORIED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (831, 'SERVICE', 'ASSIGNED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (832, 'VNF', 'ASSIGNED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (833, 'VOLUME_GROUP', 'ASSIGNED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (834, 'VF_MODULE', 'ASSIGNED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (835, 'NETWORK', 'ASSIGNED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (836, 'SERVICE', 'CREATED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (837, 'VNF', 'CREATED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (838, 'VOLUME_GROUP', 'CREATED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (839, 'VF_MODULE', 'CREATED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (840, 'NETWORK', 'CREATED', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (841, 'SERVICE', 'ACTIVE', 'DEACTIVATE', 'CONTINUE'),
    (842, 'VNF', 'ACTIVE', 'DEACTIVATE', 'CONTINUE'),
    (843, 'VOLUME_GROUP', 'ACTIVE', 'DEACTIVATE', 'CONTINUE'),
    (844, 'VF_MODULE', 'ACTIVE', 'DEACTIVATE', 'CONTINUE'),
    (845, 'NETWORK', 'ACTIVE', 'DEACTIVATE', 'CONTINUE'),
    (846, 'SERVICE', 'PENDING_CREATE', 'DEACTIVATE', 'FAIL'),
    (847, 'VNF', 'PENDING_CREATE', 'DEACTIVATE', 'FAIL'),
    (848, 'VOLUME_GROUP', 'PENDING_CREATE', 'DEACTIVATE', 'FAIL'),
    (849, 'VF_MODULE', 'PENDING_CREATE', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (850, 'NETWORK', 'PENDING_CREATE', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (851, 'SERVICE', 'PENDING_DELETE', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (852, 'VNF', 'PENDING_DELETE', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (853, 'VOLUME_GROUP', 'PENDING_DELETE', 'DEACTIVATE', 'FAIL'),
    (854, 'VF_MODULE', 'PENDING_DELETE', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (855, 'NETWORK', 'PENDING_DELETE', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (856, 'SERVICE', 'PENDING_ACTIVATION', 'DEACTIVATE', 'FAIL'),
    (857, 'VNF', 'PENDING_ACTIVATION', 'DEACTIVATE', 'FAIL'),
    (858, 'VOLUME_GROUP', 'PENDING_ACTIVATION', 'DEACTIVATE', 'FAIL'),
    (859, 'VF_MODULE', 'PENDING_ACTIVATION', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (860, 'NETWORK', 'PENDING_ACTIVATION', 'DEACTIVATE', 'FAIL'),
    (861, 'SERVICE', 'PENDING', 'DEACTIVATE', 'FAIL'),
    (862, 'VNF', 'PENDING', 'DEACTIVATE', 'FAIL'),
    (863, 'VOLUME_GROUP', 'PENDING', 'DEACTIVATE', 'SILENT_SUCCESS'),
    (864, 'VF_MODULE', 'PENDING', 'DEACTIVATE', 'FAIL'),
    (865, 'NETWORK', 'PENDING', 'DEACTIVATE', 'FAIL'),
    (866, 'SERVICE', 'PRECREATED', 'CHANGE_MODEL', 'FAIL'),
    (867, 'VNF', 'PRECREATED', 'CHANGE_MODEL', 'FAIL'),
    (868, 'VF_MODULE', 'PRECREATED', 'CHANGE_MODEL', 'FAIL'),
    (869, 'SERVICE', 'INVENTORIED', 'CHANGE_MODEL', 'FAIL'),
    (870, 'VNF', 'INVENTORIED', 'CHANGE_MODEL', 'FAIL'),
    (871, 'VF_MODULE', 'INVENTORIED', 'CHANGE_MODEL', 'FAIL'),
    (872, 'SERVICE', 'ASSIGNED', 'CHANGE_MODEL', 'FAIL'),
    (873, 'VNF', 'ASSIGNED', 'CHANGE_MODEL', 'CONTINUE'),
    (874, 'VF_MODULE', 'ASSIGNED', 'CHANGE_MODEL', 'CONTINUE'),
    (875, 'SERVICE', 'CREATED', 'CHANGE_MODEL', 'FAIL'),
    (876, 'VNF', 'CREATED', 'CHANGE_MODEL', 'FAIL'),
    (877, 'VF_MODULE', 'CREATED', 'CHANGE_MODEL', 'FAIL'),
    (878, 'SERVICE', 'ACTIVE', 'CHANGE_MODEL', 'CONTINUE'),
    (879, 'VNF', 'ACTIVE', 'CHANGE_MODEL', 'CONTINUE'),
    (880, 'VF_MODULE', 'ACTIVE', 'CHANGE_MODEL', 'CONTINUE'),
    (881, 'SERVICE', 'PENDING_CREATE', 'CHANGE_MODEL', 'FAIL'),
    (882, 'VNF', 'PENDING_CREATE', 'CHANGE_MODEL', 'FAIL'),
    (883, 'VF_MODULE', 'PENDING_CREATE', 'CHANGE_MODEL', 'FAIL'),
    (884, 'SERVICE', 'PENDING_DELETE', 'CHANGE_MODEL', 'FAIL'),
    (885, 'VNF', 'PENDING_DELETE', 'CHANGE_MODEL', 'CONTINUE'),
    (886, 'VF_MODULE', 'PENDING_DELETE', 'CHANGE_MODEL', 'CONTINUE'),
    (887, 'SERVICE', 'PENDING_ACTIVATION', 'CHANGE_MODEL', 'FAIL'),
    (888, 'VNF', 'PENDING_ACTIVATION', 'CHANGE_MODEL', 'CONTINUE'),
    (889, 'VF_MODULE', 'PENDING_ACTIVATION', 'CHANGE_MODEL', 'CONTINUE'),
    (890, 'SERVICE', 'PENDING', 'CHANGE_MODEL', 'FAIL'),
    (891, 'VNF', 'PENDING', 'CHANGE_MODEL', 'FAIL'),
    (892, 'VF_MODULE', 'PENDING', 'CHANGE_MODEL', 'FAIL'),
    (893, 'VOLUME_GROUP', 'PRECREATED', 'CREATE', 'FAIL'),
    (894, 'VF_MODULE', 'PRECREATED', 'CREATE', 'FAIL'),
    (895, 'NETWORK', 'PRECREATED', 'CREATE', 'FAIL'),
    (896, 'VOLUME_GROUP', 'INVENTORIED', 'CREATE', 'FAIL'),
    (897, 'VF_MODULE', 'INVENTORIED', 'CREATE', 'FAIL'),
    (898, 'NETWORK', 'INVENTORIED', 'CREATE', 'FAIL'),
    (899, 'VOLUME_GROUP', 'ASSIGNED', 'CREATE', 'CONTINUE'),
    (900, 'VF_MODULE', 'ASSIGNED', 'CREATE', 'CONTINUE'),
    (901, 'NETWORK', 'ASSIGNED', 'CREATE', 'CONTINUE'),
    (902, 'VOLUME_GROUP', 'CREATED', 'CREATE', 'SILENT_SUCCESS'),
    (903, 'VF_MODULE', 'CREATED', 'CREATE', 'SILENT_SUCCESS'),
    (904, 'NETWORK', 'CREATED', 'CREATE', 'SILENT_SUCCESS'),
    (905, 'VOLUME_GROUP', 'ACTIVE', 'CREATE', 'SILENT_SUCCESS'),
    (906, 'VF_MODULE', 'ACTIVE', 'CREATE', 'SILENT_SUCCESS'),
    (907, 'NETWORK', 'ACTIVE', 'CREATE', 'SILENT_SUCCESS'),
    (908, 'VOLUME_GROUP', 'PENDING_CREATE', 'CREATE', 'FAIL'),
    (909, 'VF_MODULE', 'PENDING_CREATE', 'CREATE', 'FAIL'),
    (910, 'NETWORK', 'PENDING_CREATE', 'CREATE', 'CONTINUE'),
    (911, 'VOLUME_GROUP', 'PENDING_DELETE', 'CREATE', 'FAIL'),
    (912, 'VF_MODULE', 'PENDING_DELETE', 'CREATE', 'CONTINUE'),
    (913, 'NETWORK', 'PENDING_DELETE', 'CREATE', 'CONTINUE'),
    (914, 'VOLUME_GROUP', 'PENDING_ACTIVATION', 'CREATE', 'FAIL'),
    (915, 'VF_MODULE', 'PENDING_ACTIVATION', 'CREATE', 'SILENT_SUCCESS'),
    (916, 'NETWORK', 'PENDING_ACTIVATION', 'CREATE', 'FAIL'),
    (917, 'VOLUME_GROUP', 'PENDING', 'CREATE', 'CONTINUE'),
    (918, 'VF_MODULE', 'PENDING', 'CREATE', 'FAIL'),
    (919, 'NETWORK', 'PENDING', 'CREATE', 'FAIL'),
    (920, 'VOLUME_GROUP', 'PRECREATED', 'DELETE', 'FAIL'),
    (921, 'VF_MODULE', 'PRECREATED', 'DELETE', 'FAIL'),
    (922, 'NETWORK', 'PRECREATED', 'DELETE', 'FAIL'),
    (923, 'VOLUME_GROUP', 'INVENTORIED', 'DELETE', 'FAIL'),
    (924, 'VF_MODULE', 'INVENTORIED', 'DELETE', 'SILENT_SUCCESS'),
    (925, 'NETWORK', 'INVENTORIED', 'DELETE', 'SILENT_SUCCESS'),
    (926, 'VOLUME_GROUP', 'ASSIGNED', 'DELETE', 'SILENT_SUCCESS'),
    (927, 'VF_MODULE', 'ASSIGNED', 'DELETE', 'SILENT_SUCCESS'),
    (928, 'NETWORK', 'ASSIGNED', 'DELETE', 'SILENT_SUCCESS'),
    (929, 'VOLUME_GROUP', 'CREATED', 'DELETE', 'CONTINUE'),
    (930, 'VF_MODULE', 'CREATED', 'DELETE', 'CONTINUE'),
    (931, 'NETWORK', 'CREATED', 'DELETE', 'CONTINUE'),
    (932, 'VOLUME_GROUP', 'ACTIVE', 'DELETE', 'FAIL'),
    (933, 'VF_MODULE', 'ACTIVE', 'DELETE', 'FAIL'),
    (934, 'NETWORK', 'ACTIVE', 'DELETE', 'FAIL'),
    (935, 'VOLUME_GROUP', 'PENDING_CREATE', 'DELETE', 'FAIL'),
    (936, 'VF_MODULE', 'PENDING_CREATE', 'DELETE', 'SILENT_SUCCESS'),
    (937, 'NETWORK', 'PENDING_CREATE', 'DELETE', 'SILENT_SUCCESS'),
    (938, 'VOLUME_GROUP', 'PENDING_DELETE', 'DELETE', 'FAIL'),
    (939, 'VF_MODULE', 'PENDING_DELETE', 'DELETE', 'SILENT_SUCCESS'),
    (940, 'NETWORK', 'PENDING_DELETE', 'DELETE', 'SILENT_SUCCESS'),
    (941, 'VOLUME_GROUP', 'PENDING_ACTIVATION', 'DELETE', 'FAIL'),
    (942, 'VF_MODULE', 'PENDING_ACTIVATION', 'DELETE', 'SILENT_SUCCESS'),
    (943, 'NETWORK', 'PENDING_ACTIVATION', 'DELETE', 'FAIL'),
    (944, 'VOLUME_GROUP', 'PENDING', 'DELETE', 'SILENT_SUCCESS'),
    (945, 'VF_MODULE', 'PENDING', 'DELETE', 'FAIL'),
    (946, 'NETWORK', 'PENDING', 'DELETE', 'FAIL'),
    (947, 'NO_VALIDATE', 'ACTIVE', 'CUSTOM', 'CONTINUE'),
    (948, 'NO_VALIDATE', 'ASSIGNED', 'CUSTOM', 'CONTINUE'),
    (949, 'NO_VALIDATE', 'CREATED', 'CUSTOM', 'CONTINUE'),
    (950, 'NO_VALIDATE', 'INVENTORIED', 'CUSTOM', 'CONTINUE'),
    (951, 'NO_VALIDATE', 'PENDING', 'CUSTOM', 'CONTINUE'),
    (952, 'NO_VALIDATE', 'PENDING_ACTIVATION', 'CUSTOM', 'CONTINUE'),
    (953, 'NO_VALIDATE', 'PENDING_CREATE', 'CUSTOM', 'CONTINUE'),
    (954, 'NO_VALIDATE', 'PENDING_DELETE', 'CUSTOM', 'CONTINUE'),
    (955, 'NO_VALIDATE', 'PRECREATED', 'CUSTOM', 'CONTINUE');

ALTER TABLE orchestration_status_state_transition_directive ALTER COLUMN id RESTART WITH 956;

INSERT INTO pnf_resource (orchestration_mode, description, creation_timestamp, model_uuid, model_invariant_uuid, model_version, model_name, tosca_node_type, resource_category, resource_sub_category) VALUES
    ('', 'PNF routing', '2019-03-08 12:00:28', 'ff2ae348-214a-11e7-93ae-92361f002680', '2fff5b20-214b-11e7-93ae-92361f002680', '1.0', 'PNF resource', NULL, NULL, NULL);

INSERT INTO pnf_resource_customization_to_service (service_model_uuid, resource_model_customization_uuid) VALUES
    ('5df8b6de-2083-11e7-93ae-92361f002676', '68dc9a92-214c-11e7-93ae-92361f002680');

INSERT INTO workflow (id, artifact_uuid, artifact_name, name, operation_name, version, description, body, resource_target, source, timeout_minutes, artifact_checksum, creation_timestamp) VALUES
    (1, '5b0c4322-643d-4c9f-b184-4516049e99b1', 'testingWorkflow.bpmn', 'testingWorkflow', 'create', 1, 'Test Workflow', NULL, 'vnf', 'sdc', NULL, 'MANUAL RECORD', DEFAULT),
    (2, 'b2fd5627-55e4-4f4f-8064-9e6f443e9152', 'DummyPnfWorkflow', 'Dummy Pnf Workflow', 'DummyPnfWorkflow', 1, 'Dummy Pnf Workflow to test custom Pnf workflow', NULL, 'pnf', 'native', NULL, 'MANUAL RECORD', DEFAULT);

INSERT INTO processing_flags (id, flag, value, endpoint, description, creation_timestamp, update_timestamp) VALUES
    (1, 'TESTFLAG', 'NO', 'TESTENDPOINT', 'TEST FLAG', DEFAULT, DEFAULT);

ALTER TABLE processing_flags ALTER COLUMN id RESTART WITH 2;

INSERT INTO tosca_csar (artifact_uuid, name, version, description, artifact_checksum, url, creation_timestamp) VALUES
    ('0513f839-459d-46b6-aa3d-2edfef89a079', 'service-Ciservicee3756aea561a-csar.csar', '1', 'TOSCA definition package of the asset', 'YTk1MmY2MGVlNzVhYTU4YjgzYjliMjNjMmM3NzU1NDc=', '/sdc/v1/catalog/services/Ciservicee3756aea561a/1.0/artifacts/service-Ciservicee3756aea561a-csar.csar', '2017-11-27 11:38:27');

INSERT INTO vnf_components (vnf_id, component_type, heat_template_id, heat_environment_id, creation_timestamp) VALUES
    (13961, 'VOLUME', 13843, 13961, '2016-05-19 20:22:02');

INSERT INTO vnf_components_recipe (id, vnf_type, vnf_component_type, action, service_type, version, description, orchestration_uri, vnf_component_param_xsd, recipe_timeout, creation_timestamp, vf_module_model_uuid) VALUES
    (5, '*', 'VOLUME_GROUP', 'CREATE', '', '1', 'Recipe Match All for VF Modules if no custom flow exists', '/mso/async/services/createCinderVolumeV1', '', 180, '2016-06-03 10:15:11', ''),
    (7, '*', 'VOLUME_GROUP', 'DELETE', '', '1', 'Recipe Match All for VF Modules if no custom flow exists', '/mso/async/services/deleteCinderVolumeV1', '', 180, '2016-06-03 10:15:11', ''),
    (9, '*', 'VOLUME_GROUP', 'UPDATE', '', '1', 'Recipe Match All for VF Modules if no custom flow exists', '/mso/async/services/updateCinderVolumeV1', '', 180, '2016-06-03 10:15:11', ''),
    (13, '', 'VOLUME_GROUP', 'DELETE_VF_MODULE_VOL', '', '1', 'Recipe Match All for VF Modules if no custom flow exists', '/mso/async/services/DeleteVfModuleVolume', '', 180, '2016-06-03 10:15:11', '*'),
    (15, '', 'VOLUME_GROUP', 'UPDATE_VF_MODULE_VOL', '', '1', 'Recipe Match All for VF Modules if no custom flow exists', '/mso/async/services/UpdateVfModuleVolume', '', 180, '2016-06-03 10:15:11', '*'),
    (16, '', 'volumeGroup', 'createInstance', '', '1', 'VID_DEFAULT recipe to create volume-group if no custom BPMN flow is found', '/mso/async/services/CreateVfModuleVolumeInfraV1', '', 180, '2016-09-14 19:18:20', 'VID_DEFAULT'),
    (17, '', 'volumeGroup', 'deleteInstance', '', '1', 'VID_DEFAULT recipe to delete volume-group if no custom BPMN flow is found', '/mso/async/services/DeleteVfModuleVolumeInfraV1', '', 180, '2016-09-14 19:18:20', 'VID_DEFAULT'),
    (18, '', 'volumeGroup', 'updateInstance', '', '1', 'VID_DEFAULT recipe to update volume-group if no custom BPMN flow is found', '/mso/async/services/UpdateVfModuleVolumeInfraV1', '', 180, '2016-09-14 19:18:20', 'VID_DEFAULT'),
    (19, '', 'vfModule', 'createInstance', '', '1', 'VID_DEFAULT recipe to create vf-module if no custom BPMN flow is found', '/mso/async/services/CreateVfModuleInfra', '', 180, '2016-09-14 19:18:20', 'VID_DEFAULT'),
    (20, '', 'vfModule', 'deleteInstance', '', '1', 'VID_DEFAULT recipe to delete vf-module if no custom BPMN flow is found', '/mso/async/services/DeleteVfModuleInfra', '', 180, '2016-09-14 19:18:20', 'VID_DEFAULT'),
    (21, '', 'vfModule', 'updateInstance', '', '1', 'VID_DEFAULT recipe to update vf-module if no custom BPMN flow is found', '/mso/async/services/UpdateVfModuleInfra', '', 180, '2016-09-14 19:18:20', 'VID_DEFAULT'),
    (25, '', 'vfModule', 'replaceInstance', '', '1', 'VID_DEFAULT vfModule replace', '/mso/async/services/ReplaceVfModuleInfra', '', 180, '2017-07-28 18:25:06', 'VID_DEFAULT');

INSERT INTO vnf_recipe (id, nf_role, action, service_type, version_str, description, orchestration_uri, vnf_param_xsd, recipe_timeout, creation_timestamp, vf_module_id) VALUES
    (61, '*', 'CREATE', '', '1', 'Recipe Match All for VNFs if no custom flow exists', '/mso/workflow/services/CreateGenericVNFV1', '', 180, '2016-06-03 10:14:10', ''),
    (63, '*', 'DELETE', '', '1', 'Recipe Match All for VNFs if no custom flow exists', '/mso/async/services/deleteGenericVNFV1', '', 180, '2016-06-03 10:14:10', ''),
    (65, '*', 'UPDATE', '', '1', 'Recipe Match All for VNFs if no custom flow exists', '/mso/workflow/services/updateGenericVNFV1', '', 180, '2016-06-03 10:14:10', ''),
    (67, '*', 'CREATE_VF_MODULE', '', '1', 'Recipe Match All for VNFs if no custom flow exists', '/mso/async/services/CreateVfModule', '', 180, '2016-06-03 10:14:10', '*'),
    (69, '*', 'DELETE_VF_MODULE', '', '1', 'Recipe Match All for VNFs if no custom flow exists', '/mso/async/services/DeleteVfModule', '', 180, '2016-06-03 10:14:10', '*'),
    (71, '*', 'UPDATE_VF_MODULE', '', '1', 'Recipe Match All for VNFs if no custom flow exists', '/mso/async/services/UpdateVfModule', '', 180, '2016-06-03 10:14:10', '*'),
    (77, 'VID_DEFAULT', 'createInstance', '', '1', 'VID_DEFAULT recipe to create VNF if no custom BPMN flow is found', '/mso/async/services/CreateVnfInfra', '', 180, '2016-09-14 19:18:20', ''),
    (78, 'VID_DEFAULT', 'deleteInstance', '', '1', 'VID_DEFAULT recipe to delete VNF if no custom BPMN flow is found', '/mso/async/services/DeleteVnfInfra', '', 180, '2016-09-14 19:18:20', ''),
    (81, 'VID_DEFAULT', 'updateInstance', '', '1', 'VID_DEFAULT update', '/mso/async/services/UpdateVnfInfra', '', 180, '2017-07-28 18:19:39', ''),
    (85, 'VID_DEFAULT', 'replaceInstance', '', '1', 'VID_DEFAULT replace', '/mso/async/services/ReplaceVnfInfra', '', 180, '2017-07-28 18:19:45', ''),
    (10000, 'VID_DEFAULT', 'inPlaceSoftwareUpdate', '', '1', 'VID_DEFAULT inPlaceSoftwareUpdate', '/mso/async/services/VnfInPlaceUpdate', '', 180, '2017-10-25 18:19:45', ''),
    (10001, 'VID_DEFAULT', 'applyUpdatedConfig', '', '1', 'VID_DEFAULT applyUpdatedConfig', '/mso/async/services/VnfConfigUpdate', '', 180, '2017-10-25 18:19:45', '');

INSERT INTO activity_spec_to_activity_spec_categories (id, activity_spec_id, activity_spec_categories_id) VALUES
    (1, 2, 1),
    (2, 3, 1),
    (3, 4, 1),
    (4, 5, 1),
    (5, 6, 1),
    (6, 7, 1),
    (7, 8, 1),
    (8, 9, 1),
    (9, 10, 1),
    (10, 11, 1),
    (11, 12, 1),
    (12, 13, 1),
    (13, 14, 1),
    (14, 15, 1),
    (15, 16, 1),
    (16, 17, 1),
    (17, 18, 1),
    (18, 19, 1),
    (19, 20, 1),
    (20, 21, 1),
    (21, 22, 1),
    (22, 23, 1),
    (23, 24, 1),
    (24, 25, 1);

INSERT INTO activity_spec_to_activity_spec_parameters (id, activity_spec_id, activity_spec_parameters_id) VALUES
    (1, 2, 1),
    (2, 3, 1),
    (3, 4, 1),
    (4, 5, 1),
    (5, 6, 1),
    (6, 7, 1),
    (7, 8, 1),
    (8, 9, 1),
    (9, 10, 1),
    (10, 11, 1),
    (11, 12, 1),
    (12, 13, 1),
    (13, 14, 1),
    (14, 15, 1),
    (15, 16, 1),
    (16, 17, 1),
    (17, 18, 1),
    (18, 19, 1),
    (19, 20, 1),
    (20, 21, 1),
    (21, 22, 1),
    (22, 23, 1),
    (23, 24, 1);

INSERT INTO activity_spec_to_user_parameters (id, activity_spec_id, user_parameters_id) VALUES
    (2, 10, 4),
    (1, 10, 6),
    (4, 11, 4),
    (3, 11, 6),
    (6, 12, 4),
    (5, 12, 6),
    (7, 18, 2),
    (8, 21, 3),
    (9, 21, 5),
    (10, 22, 3),
    (11, 22, 5),
    (12, 23, 3),
    (13, 23, 5),
    (14, 24, 3),
    (15, 24, 5);

INSERT INTO allotted_resource_customization (model_customization_uuid, model_instance_name, providing_service_model_uuid, providing_service_model_invariant_uuid, providing_service_model_name, target_network_role, nf_type, nf_role, nf_function, nf_naming_code, min_instances, max_instances, ar_model_uuid, creation_timestamp, resource_input) VALUES
    ('367a8ba9-057a-4506-b106-fbae818597c6', 'Sec_Tunnel_Xconn 11', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 'f6b7d4c6-e8a4-46e2-81bc-31cad5072842', '2017-01-20 16:14:20', NULL);

INSERT INTO cloud_sites (id, region_id, identity_service_id, cloud_version, clli, cloudify_id, platform, orchestrator, last_updated_by, creation_timestamp, update_timestamp, support_fabric, cloud_owner) VALUES
    ('mtn13', 'mtn13', 'MTN13', '2.5', 'MDT13', 'mtn13', NULL, 'orchestrator', 'MSO_USER', '2018-07-17 14:06:28', '2018-07-17 14:06:28', true, 'cloudOwner');

INSERT INTO collection_resource_customization (model_customization_uuid, model_instance_name, role, object_type, function, collection_resource_type, creation_timestamp, cr_model_uuid) VALUES
    ('c51096a4-6081-41f4-a540-3ed015a8064a', 'Dror_CR_Network_Resource_1806', 'Dror2', 'NetworkCollection', 'Dror1', 'Dror3', DEFAULT, '5e3fca45-e2d8-4987-bef1-016d9bda1a8c');

INSERT INTO heat_template_params (heat_template_artifact_uuid, param_name, is_required, param_type, param_alias) VALUES
    ('ff874603-4222-11e7-9252-005056850d2e', 'availability_zone_0', true, 'string', ''),
    ('ff874603-4222-11e7-9252-005056850d2e', 'exn_direct_net_fqdn', true, 'string', ''),
    ('ff874603-4222-11e7-9252-005056850d2e', 'exn_hsl_net_fqdn', true, 'string', '');

INSERT INTO network_resource (model_uuid, model_name, model_invariant_uuid, description, heat_template_artifact_uuid, neutron_network_type, model_version, tosca_node_type, aic_version_min, aic_version_max, orchestration_mode, creation_timestamp, resource_category, resource_sub_category) VALUES
    ('10b36f65-f4e6-4be6-ae49-9596dc1c47fc', 'CONTRAIL30_GNDIRECT', 'ce4ff476-9641-4e60-b4d5-b4abbec1271d', 'Contrail 30 GNDIRECT NW', 'aa874603-4222-11e7-9252-005056850d2e', 'BASIC', '1.0', '', '3.0', '', 'HEAT', '2017-01-17 20:35:05', NULL, NULL),
    ('10b36f65-f4e6-4be6-ae49-9596dc1c47fx', 'CONTRAIL30_GNDIRECT', 'ce4ff476-9641-4e60-b4d5-b4abbec1271d', 'Contrail 30 GNDIRECT NW', 'aa874603-4222-11e7-9252-005056850d2e', 'BASIC', '3.0', '', '3.0', '', 'HEAT', '2017-01-17 20:35:05', NULL, NULL),
    ('10b36f65-f4e6-4be6-ae49-9596dc1c47fy', 'CONTRAIL30_GNDIRECT', 'ce4ff476-9641-4e60-b4d5-b4abbec1271d', 'Contrail 30 GNDIRECT NW', 'aa874603-4222-11e7-9252-005056850d2e', 'BASIC', '2.0', '', '3.0', '', 'HEAT', '2017-01-17 20:35:05', NULL, NULL),
    ('10b36f65-f4e6-4be6-ae49-9596dc1c47fz', 'CONTRAIL30_GNDIRECT', 'ce4ff476-9641-4e60-b4d5-b4abbec1271d', 'Contrail 30 GNDIRECT NW', 'aa874603-4222-11e7-9252-005056850d2e', 'BASIC', '3.1', '', '3.0', '', 'HEAT', '2017-01-17 20:35:05', NULL, NULL);

INSERT INTO temp_network_heat_template_lookup (network_resource_model_name, heat_template_artifact_uuid, aic_version_min, aic_version_max) VALUES
    ('CONTRAIL30_GNDIRECT', 'ff874603-4222-11e7-9252-005056850d2e', '3', '3');

INSERT INTO vnf_resource (orchestration_mode, description, creation_timestamp, model_uuid, aic_version_min, aic_version_max, model_invariant_uuid, model_version, model_name, tosca_node_type, heat_template_artifact_uuid, resource_category, resource_sub_category) VALUES
    ('HEAT', '1607 vSAMP10a - inherent network', '2017-04-14 21:46:28', 'ff2ae348-214a-11e7-93ae-92361f002671', '', '', '2fff5b20-214b-11e7-93ae-92361f002671', '1.0', 'vSAMP10a', 'VF', NULL, NULL, NULL),
    ('HEAT', '1607 vSAMP10a - inherent network', '2017-04-14 21:46:28', 'ff2ae348-214a-11e7-93ae-92361f002672', '', '', '2fff5b20-214b-11e7-93ae-92361f002671', '2.0', 'vSAMP10a', 'VF', NULL, NULL, NULL);

INSERT INTO orchestration_flow_reference (id, composite_action, seq_no, flow_name, flow_version, nb_req_ref_lookup_id, scope, action) VALUES
    (398, 'Service-Create', 1, 'AssignServiceInstanceBB', 1, 86, NULL, NULL),
    (399, 'Service-Create', 2, 'ActivateServiceInstanceBB', 1, 86, NULL, NULL),
    (400, 'Service-Delete', 1, 'DeactivateServiceInstanceBB', 1, 87, NULL, NULL),
    (401, 'Service-Delete', 2, 'UnassignServiceInstanceBB', 1, 87, NULL, NULL),
    (402, 'Service-Macro-Assign', 1, 'AssignServiceInstanceBB', 1, 88, NULL, NULL),
    (403, 'Service-Macro-Assign', 2, 'AssignNetworkBB', 1, 88, NULL, NULL),
    (404, 'Service-Macro-Assign', 3, 'AssignVnfBB', 1, 88, NULL, NULL),
    (405, 'Service-Macro-Assign', 4, 'AssignVolumeGroupBB', 1, 88, NULL, NULL),
    (406, 'Service-Macro-Assign', 5, 'AssignVfModuleBB', 1, 88, NULL, NULL),
    (407, 'Service-Macro-Activate', 1, 'CreateNetworkBB', 1, 89, NULL, NULL),
    (408, 'Service-Macro-Activate', 2, 'ActivateNetworkBB', 1, 89, NULL, NULL),
    (409, 'Service-Macro-Activate', 3, 'CreateVolumeGroupBB', 1, 89, NULL, NULL),
    (410, 'Service-Macro-Activate', 4, 'ActivateVolumeGroupBB', 1, 89, NULL, NULL),
    (411, 'Service-Macro-Activate', 5, 'CreateVfModuleBB', 1, 89, NULL, NULL),
    (412, 'Service-Macro-Activate', 6, 'ActivateVfModuleBB', 1, 89, NULL, NULL),
    (413, 'Service-Macro-Activate', 7, 'ActivateVnfBB', 1, 89, NULL, NULL),
    (414, 'Service-Macro-Activate', 8, 'ActivateServiceInstanceBB', 1, 89, NULL, NULL),
    (415, 'Service-Macro-Unassign', 1, 'UnassignVfModuleBB', 1, 90, NULL, NULL),
    (416, 'Service-Macro-Unassign', 2, 'UnassignVolumeGroupBB', 1, 90, NULL, NULL),
    (417, 'Service-Macro-Unassign', 3, 'UnassignVnfBB', 1, 90, NULL, NULL),
    (418, 'Service-Macro-Unassign', 4, 'UnassignNetworkBB', 1, 90, NULL, NULL),
    (419, 'Service-Macro-Unassign', 5, 'UnassignServiceInstanceBB', 1, 90, NULL, NULL),
    (420, 'Service-Macro-Create', 1, 'AssignServiceInstanceBB', 1, 91, NULL, NULL),
    (421, 'Service-Macro-Create', 2, 'CreateNetworkCollectionBB', 1, 91, NULL, NULL),
    (422, 'Service-Macro-Create', 3, 'AssignNetworkBB', 1, 91, NULL, NULL),
    (423, 'Service-Macro-Create', 4, 'AssignVnfBB', 1, 91, NULL, NULL),
    (424, 'Service-Macro-Create', 5, 'AssignVolumeGroupBB', 1, 91, NULL, NULL),
    (425, 'Service-Macro-Create', 6, 'AssignVfModuleBB', 1, 91, NULL, NULL),
    (426, 'Service-Macro-Create', 7, 'CreateNetworkBB', 1, 91, NULL, NULL),
    (427, 'Service-Macro-Create', 8, 'ActivateNetworkBB', 1, 91, NULL, NULL),
    (428, 'Service-Macro-Create', 9, 'CreateVolumeGroupBB', 1, 91, NULL, NULL),
    (429, 'Service-Macro-Create', 10, 'ActivateVolumeGroupBB', 1, 91, NULL, NULL),
    (430, 'Service-Macro-Create', 11, 'CreateVfModuleBB', 1, 91, NULL, NULL),
    (431, 'Service-Macro-Create', 12, 'ActivateVfModuleBB', 1, 91, NULL, NULL),
    (432, 'Service-Macro-Create', 13, 'ActivateVnfBB', 1, 91, NULL, NULL),
    (433, 'Service-Macro-Create', 14, 'ActivateNetworkCollectionBB', 1, 91, NULL, NULL),
    (434, 'Service-Macro-Create', 15, 'ActivateServiceInstanceBB', 1, 91, NULL, NULL),
    (435, 'Service-Macro-Delete', 1, 'DeactivateVfModuleBB', 1, 92, NULL, NULL),
    (436, 'Service-Macro-Delete', 2, 'DeleteVfModuleBB', 1, 92, NULL, NULL),
    (437, 'Service-Macro-Delete', 3, 'DeactivateVolumeGroupBB', 1, 92, NULL, NULL),
    (438, 'Service-Macro-Delete', 4, 'DeleteVolumeGroupBB', 1, 92, NULL, NULL),
    (439, 'Service-Macro-Delete', 5, 'DeactivateVnfBB', 1, 92, NULL, NULL),
    (440, 'Service-Macro-Delete', 6, 'DeactivateNetworkBB', 1, 92, NULL, NULL),
    (441, 'Service-Macro-Delete', 7, 'DeleteNetworkBB', 1, 92, NULL, NULL),
    (442, 'Service-Macro-Delete', 8, 'DeleteNetworkCollectionBB', 1, 92, NULL, NULL),
    (443, 'Service-Macro-Delete', 9, 'DeactivateServiceInstanceBB', 1, 92, NULL, NULL),
    (444, 'Service-Macro-Delete', 10, 'UnassignVfModuleBB', 1, 92, NULL, NULL),
    (445, 'Service-Macro-Delete', 11, 'UnassignVolumeGroupBB', 1, 92, NULL, NULL),
    (446, 'Service-Macro-Delete', 12, 'UnassignVnfBB', 1, 92, NULL, NULL),
    (447, 'Service-Macro-Delete', 13, 'UnassignNetworkBB', 1, 92, NULL, NULL),
    (448, 'Service-Macro-Delete', 14, 'UnassignServiceInstanceBB', 1, 92, NULL, NULL),
    (449, 'Network-Create', 1, 'AssignNetwork1802BB', 1, 93, NULL, NULL),
    (450, 'Network-Create', 2, 'CreateNetworkBB', 1, 93, NULL, NULL),
    (451, 'Network-Create', 3, 'ActivateNetworkBB', 1, 93, NULL, NULL),
    (452, 'Network-Delete', 1, 'DeactivateNetworkBB', 1, 94, NULL, NULL),
    (453, 'Network-Delete', 2, 'DeleteNetworkBB', 1, 94, NULL, NULL),
    (454, 'Network-Delete', 3, 'UnassignNetwork1802BB', 1, 94, NULL, NULL),
    (455, 'VNF-Create', 1, 'AssignVnfBB', 1, 97, NULL, NULL),
    (456, 'VNF-Create', 2, 'ActivateVnfBB', 1, 97, NULL, NULL),
    (457, 'VNF-Delete', 1, 'DeactivateVnfBB', 1, 98, NULL, NULL),
    (458, 'VNF-Delete', 2, 'UnassignVnfBB', 1, 98, NULL, NULL),
    (459, 'VNF-Macro-Recreate', 1, 'AAICheckVnfInMaintBB', 1, 95, NULL, NULL),
    (460, 'VNF-Macro-Recreate', 2, 'AAISetVnfInMaintBB', 1, 95, NULL, NULL),
    (461, 'VNF-Macro-Recreate', 3, 'VNF-Macro-Replace', 1, 95, NULL, NULL),
    (462, 'VNF-Macro-Recreate', 4, 'SDNOVnfHealthCheckBB', 1, 95, NULL, NULL),
    (463, 'VNF-Macro-Recreate', 5, 'AAIUnsetVnfInMaintBB', 1, 95, NULL, NULL),
    (464, 'VNF-Macro-Replace', 1, 'DeactivateVfModuleBB', 1, 96, NULL, NULL),
    (465, 'VNF-Macro-Replace', 2, 'DeleteVfModuleBB', 1, 96, NULL, NULL),
    (466, 'VNF-Macro-Replace', 3, 'DeactivateVnfBB', 1, 96, NULL, NULL),
    (467, 'VNF-Macro-Replace', 4, 'CreateVfModuleBB', 1, 96, NULL, NULL),
    (468, 'VNF-Macro-Replace', 5, 'ActivateVfModuleBB', 1, 96, NULL, NULL),
    (469, 'VNF-Macro-Replace', 6, 'ActivateVnfBB', 1, 96, NULL, NULL),
    (470, 'VolumeGroup-Create', 1, 'AssignVolumeGroupBB', 1, 99, NULL, NULL),
    (471, 'VolumeGroup-Create', 2, 'CreateVolumeGroupBB', 1, 99, NULL, NULL),
    (472, 'VolumeGroup-Create', 3, 'ActivateVolumeGroupBB', 1, 99, NULL, NULL),
    (473, 'VolumeGroup-Delete', 1, 'DeactivateVolumeGroupBB', 1, 100, NULL, NULL),
    (474, 'VolumeGroup-Delete', 2, 'DeleteVolumeGroupBB', 1, 100, NULL, NULL),
    (475, 'VolumeGroup-Delete', 3, 'UnassignVolumeGroupBB', 1, 100, NULL, NULL),
    (476, 'VFModule-Create', 1, 'AssignVfModuleBB', 1, 101, NULL, NULL),
    (477, 'VFModule-Create', 2, 'CreateVfModuleBB', 1, 101, NULL, NULL),
    (478, 'VFModule-Create', 3, 'ActivateVfModuleBB', 1, 101, NULL, NULL),
    (479, 'VFModule-Delete', 1, 'DeactivateVfModuleBB', 1, 102, NULL, NULL),
    (480, 'VFModule-Delete', 2, 'DeleteVfModuleBB', 1, 102, NULL, NULL),
    (481, 'VFModule-Delete', 3, 'UnassignVfModuleBB', 1, 102, NULL, NULL),
    (482, 'VFModule-DeactivateAndCloudDelete', 1, 'DeactivateVfModuleBB', 1, 103, NULL, NULL),
    (483, 'VFModule-DeactivateAndCloudDelete', 2, 'DeleteVfModuleBB', 1, 103, NULL, NULL),
    (484, 'NetworkCollection-Macro-Create', 1, 'CreateNetworkCollectionBB', 1, 104, NULL, NULL),
    (485, 'NetworkCollection-Macro-Create', 2, 'AssignNetworkBB', 1, 104, NULL, NULL),
    (486, 'NetworkCollection-Macro-Create', 3, 'CreateNetworkBB', 1, 104, NULL, NULL),
    (487, 'NetworkCollection-Macro-Create', 4, 'ActivateNetworkBB', 1, 104, NULL, NULL),
    (488, 'NetworkCollection-Macro-Create', 5, 'ActivateNetworkCollectionBB', 1, 104, NULL, NULL),
    (489, 'NetworkCollection-Macro-Delete', 1, 'DeactivateNetworkBB', 1, 105, NULL, NULL),
    (490, 'NetworkCollection-Macro-Delete', 2, 'DeleteNetworkBB', 1, 105, NULL, NULL),
    (491, 'NetworkCollection-Macro-Delete', 3, 'UnassignNetworkBB', 1, 105, NULL, NULL),
    (492, 'NetworkCollection-Macro-Delete', 4, 'DeleteNetworkCollectionBB', 1, 105, NULL, NULL),
    (493, 'InstanceGroup-Create', 1, 'CreateInstanceGroupBB', 1, 106, NULL, NULL),
    (494, 'InstanceGroup-Delete', 1, 'DeleteInstanceGroupBB', 1, 107, NULL, NULL),
    (495, 'InstanceGroupMembers-Add', 1, 'AddInstanceGroupMembersBB', 1, 108, NULL, NULL),
    (496, 'InstanceGroupmembers-Remove', 1, 'RemoveInstanceGroupMembersBB', 1, 109, NULL, NULL);

ALTER TABLE orchestration_flow_reference ALTER COLUMN id RESTART WITH 497;

INSERT INTO pnf_resource_customization (model_customization_uuid, model_instance_name, nf_type, nf_role, nf_function, nf_naming_code, creation_timestamp, pnf_resource_model_uuid, multi_stage_design, resource_input, cds_blueprint_name, cds_blueprint_version, skip_post_instantiation_configuration, controller_actor, default_software_version) VALUES
    ('68dc9a92-214c-11e7-93ae-92361f002680', 'PNF routing', 'routing', 'routing', 'routing', 'routing', '2019-03-08 12:00:29', 'ff2ae348-214a-11e7-93ae-92361f002680', NULL, NULL, 'test_configuration_restconf', '1.0.0', true, NULL, NULL);

INSERT INTO pnf_resource_to_workflow (id, pnf_resource_model_uuid, workflow_id) VALUES
    (1, 'ff2ae348-214a-11e7-93ae-92361f002680', 2);

ALTER TABLE pnf_resource_to_workflow ALTER COLUMN id RESTART WITH 2;

INSERT INTO workflow_activity_spec_sequence (id, workflow_id, activity_spec_id, seq_no) VALUES
    (1, 1, 1, 1);

ALTER TABLE workflow_activity_spec_sequence ALTER COLUMN id RESTART WITH 2;

INSERT INTO service (model_uuid, model_name, model_invariant_uuid, model_version, description, creation_timestamp, tosca_csar_artifact_uuid, service_type, service_role, environment_context, workload_context, service_category, resource_order, overall_distribution_status, onap_generated_naming, naming_policy, controller_actor, cds_blueprint_name, cds_blueprint_version, skip_post_instantiation_configuration, service_function) VALUES
    ('5df8b6de-2083-11e7-93ae-92361f002671', 'MSOTADevInfra_vSAMP10a_Service', '9647dfc4-2083-11e7-93ae-92361f002671', '1.0', 'MSO aLaCarte Vfmodule with addon', '2017-04-14 13:42:39', '0513f839-459d-46b6-aa3d-2edfef89a079', 'NA', 'NA', 'Luna', 'Oxygen', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL),
    ('5df8b6de-2083-11e7-93ae-92361f002672', 'MSOTADevInfra_vSAMP10a_Service', '9647dfc4-2083-11e7-93ae-92361f002671', '2.0', 'MSO aLaCarte Vfmodule with addon', '2017-04-14 13:42:39', NULL, 'NA', 'NA', 'Luna', 'Oxygen', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL),
    ('5df8b6de-2083-11e7-93ae-92361f002673', 'MSOTADevInfra_vSAMP10a_Service', '9647dfc4-2083-11e7-93ae-92361f002671', '2.1', 'MSO aLaCarte Vfmodule with addon', '2017-04-14 13:42:39', NULL, 'NA', 'NA', 'Luna', 'Oxygen', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL),
    ('5df8b6de-2083-11e7-93ae-92361f002674', 'MSOTADevInfra_vSAMP10a_Service', '9647dfc4-2083-11e7-93ae-92361f002671', '2.1.1', 'MSO aLaCarte Vfmodule with addon', '2017-04-14 13:42:39', NULL, 'NA', 'NA', 'Luna', 'Oxygen', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL),
    ('5df8b6de-2083-11e7-93ae-92361f002675', 'MSOTADevInfra_vSAMP10a_Service', '9647dfc4-2083-11e7-93ae-92361f002671', '2.1.2', 'MSO aLaCarte Vfmodule with addon', '2017-04-14 13:42:39', NULL, 'NA', 'NA', 'Luna', 'Oxygen', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL),
    ('5df8b6de-2083-11e7-93ae-92361f002676', 'PNF_routing_service', '9647dfc4-2083-11e7-93ae-92361f002676', '1.0', 'PNF service', '2019-03-08 12:00:29', NULL, 'NA', 'NA', 'Luna', 'Oxygen', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL);

INSERT INTO collection_network_resource_customization (model_customization_uuid, model_instance_name, network_technology, network_type, network_role, network_scope, creation_timestamp, network_resource_model_uuid, instance_group_model_uuid, crc_model_customization_uuid) VALUES
    ('3bdbb104-ffff-483e-9f8b-c095b3d3068c', 'ExtVL 01', 'CONTRAIL', 'L3-NETWORK', '', '', DEFAULT, '10b36f65-f4e6-4be6-ae49-9596dc1c47fz', '21e43a7c-d823-4f5b-a427-5235f63035ff', 'c51096a4-6081-41f4-a540-3ed015a8064a'),
    ('3bdbb104-ffff-483e-9f8b-c095b3d30844', 'ExtVL 0', 'CONTRAIL', 'L3-NETWORK', '', '', DEFAULT, '10b36f65-f4e6-4be6-ae49-9596dc1c47fz', '21e43a7c-d823-4f5b-a427-5235f63035ff', 'c51096a4-6081-41f4-a540-3ed015a8064a');

INSERT INTO network_resource_customization (model_customization_uuid, model_instance_name, network_technology, network_type, network_role, network_scope, creation_timestamp, network_resource_model_uuid, resource_input) VALUES
    ('3bdbb104-476c-483e-9f8b-c095b3d308ac', 'CONTRAIL30_GNDIRECT 9', '', '', '', '', '2017-04-19 14:28:32', '10b36f65-f4e6-4be6-ae49-9596dc1c47fc', NULL);

INSERT INTO vf_module (model_uuid, model_invariant_uuid, model_version, model_name, description, is_base, heat_template_artifact_uuid, vol_heat_template_artifact_uuid, creation_timestamp, vnf_resource_model_uuid) VALUES
    ('066de97e-253e-11e7-93ae-92361f002671', '64efd51a-2544-11e7-93ae-92361f002671', '2', 'vSAMP10aDEV::PCM::module-1', 'vSAMP10a DEV PCM', false, 'ff87482f-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:56', 'ff2ae348-214a-11e7-93ae-92361f002671'),
    ('066de97e-253e-11e7-93ae-92361f002672', '64efd51a-2544-11e7-93ae-92361f002671', '2', 'vSAMP10aDEV::PCM::module-1', 'vSAMP10a DEV PCM', false, 'ff87482f-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:56', 'ff2ae348-214a-11e7-93ae-92361f002671'),
    ('066de97e-253e-11e7-93ae-92361f002673', '64efd51a-2544-11e7-93ae-92361f002671', '3', 'vSAMP10aDEV::PCM::module-1', 'vSAMP10a DEV PCM', false, 'ff87482f-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:54', 'ff2ae348-214a-11e7-93ae-92361f002671'),
    ('066de97e-253e-11e7-93ae-92361f002674', '64efd51a-2544-11e7-93ae-92361f002671', '3.1', 'vSAMP10aDEV::PCM::module-1', 'vSAMP10a DEV PCM', false, 'ff87482f-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:56', 'ff2ae348-214a-11e7-93ae-92361f002671'),
    ('066de97e-253e-11e7-93ae-92361f002675', '64efd51a-2544-11e7-93ae-92361f002671', '3.1.1', 'vSAMP10aDEV::PCM::module-1', 'vSAMP10a DEV PCM', false, 'ff87482f-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:56', 'ff2ae348-214a-11e7-93ae-92361f002671'),
    ('20c4431c-246d-11e7-93ae-92361f002671', '78ca26d0-246d-11e7-93ae-92361f002671', '2', 'vSAMP10aDEV::base::module-0', 'vSAMP10a DEV Base', true, 'ff874603-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:56', 'ff2ae348-214a-11e7-93ae-92361f002671'),
    ('20c4431c-246d-11e7-93ae-92361f002672', '78ca26d0-246d-11e7-93ae-92361f002671', '2', 'vSAMP10aDEV::base::module-0', 'vSAMP10a DEV Base', true, 'ff874603-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:56', 'ff2ae348-214a-11e7-93ae-92361f002671');

INSERT INTO vnf_resource_to_workflow (id, vnf_resource_model_uuid, workflow_id) VALUES
    (1, 'ff2ae348-214a-11e7-93ae-92361f002671', 1);

ALTER TABLE vnf_resource_to_workflow ALTER COLUMN id RESTART WITH 2;

INSERT INTO allotted_resource_customization_to_service (service_model_uuid, resource_model_customization_uuid) VALUES
    ('5df8b6de-2083-11e7-93ae-92361f002671', '367a8ba9-057a-4506-b106-fbae818597c6'),
    ('5df8b6de-2083-11e7-93ae-92361f002672', '367a8ba9-057a-4506-b106-fbae818597c6');

INSERT INTO service_recipe (id, action, version_str, description, orchestration_uri, service_param_xsd, recipe_timeout, service_timeout_interim, creation_timestamp, service_model_uuid) VALUES
    (1, 'createInstance', '1', 'MSOTADevInfra aLaCarte', '/mso/async/services/CreateGenericALaCarteServiceInstance', NULL, 180, 0, '2017-04-14 19:18:20', '5df8b6de-2083-11e7-93ae-92361f002671');

INSERT INTO vnf_resource_customization (id, model_customization_uuid, model_instance_name, min_instances, max_instances, availability_zone_max_count, nf_type, nf_role, nf_function, nf_naming_code, multi_stage_design, creation_timestamp, vnf_resource_model_uuid, service_model_uuid, resource_input, cds_blueprint_name, cds_blueprint_version, skip_post_instantiation_configuration, vnfcinstancegroup_order, nf_data_valid, controller_actor) VALUES
    (2, '68dc9a92-214c-11e7-93ae-92361f002671', 'vSAMP10a 1', 0, 0, 0, 'vSAMP', 'vSAMP', 'vSAMP', 'vSAMP', NULL, '2017-05-26 15:08:24', 'ff2ae348-214a-11e7-93ae-92361f002671', '5df8b6de-2083-11e7-93ae-92361f002671', NULL, NULL, NULL, true, NULL, false, NULL),
    (1429, '68dc9a92-214c-11e7-93ae-92361f002672', 'vSAMP10a 2', 0, 0, 0, 'vSAMP', 'vSAMP', 'vSAMP', 'vSAMP', NULL, '2017-05-26 15:08:24', 'ff2ae348-214a-11e7-93ae-92361f002672', '5df8b6de-2083-11e7-93ae-92361f002672', NULL, NULL, NULL, true, NULL, false, NULL);

ALTER TABLE vnf_resource_customization ALTER COLUMN id RESTART WITH 1430;

INSERT INTO network_resource_customization_to_service (service_model_uuid, resource_model_customization_uuid) VALUES
    ('5df8b6de-2083-11e7-93ae-92361f002671', '3bdbb104-476c-483e-9f8b-c095b3d308ac'),
    ('5df8b6de-2083-11e7-93ae-92361f002672', '3bdbb104-476c-483e-9f8b-c095b3d308ac');

INSERT INTO vf_module_to_heat_files (vf_module_model_uuid, heat_files_artifact_uuid) VALUES
    ('066de97e-253e-11e7-93ae-92361f002671', '00535bdd-0878-4478-b95a-c575c742bfb0'),
    ('20c4431c-246d-11e7-93ae-92361f002671', '00535bdd-0878-4478-b95a-c575c742bfb0');

INSERT INTO vf_module_customization (id, model_customization_uuid, label, initial_count, min_instances, max_instances, availability_zone_count, heat_environment_artifact_uuid, vol_environment_artifact_uuid, creation_timestamp, vf_module_model_uuid, vnf_resource_customization_id, skip_post_instantiation_configuration) VALUES
    (3, 'cb82ffd8-252a-11e7-93ae-92361f002671', 'base', 1, 0, 0, 0, 'fefb1601-4222-11e7-9252-005056850d2e', NULL, '2017-05-26 15:08:23', '20c4431c-246d-11e7-93ae-92361f002671', 2, true),
    (4, 'b4ea86b4-253f-11e7-93ae-92361f002671', 'PCM', 0, 0, 0, 0, 'fefb1751-4333-11e7-9252-005056850d2e', NULL, '2017-05-26 15:08:23', '066de97e-253e-11e7-93ae-92361f002671', 2, true),
    (5, 'cb82ffd8-252a-11e7-93ae-92361f002672', 'base', 1, 0, 0, 0, 'fefb1601-4222-11e7-9252-005056850d2e', NULL, '2017-05-26 15:08:23', '20c4431c-246d-11e7-93ae-92361f002672', 2, true),
    (6, 'b4ea86b4-253f-11e7-93ae-92361f002672', 'PCM', 0, 0, 0, 0, 'fefb1751-4333-11e7-9252-005056850d2e', NULL, '2017-05-26 15:08:23', '066de97e-253e-11e7-93ae-92361f002672', 2, true);

ALTER TABLE vf_module_customization ALTER COLUMN id RESTART WITH 7;

INSERT INTO vnfc_instance_group_customization (id, instance_group_model_uuid, function, description, creation_timestamp, vnf_resource_customization_id) VALUES
    (1450, '21e43a7c-d823-4f5b-a427-5235f63035ff', 'FUNCTION', NULL, DEFAULT, 1429);

ALTER TABLE vnfc_instance_group_customization ALTER COLUMN id RESTART WITH 1451;

INSERT INTO cvnfc_customization (id, model_customization_uuid, model_instance_name, model_uuid, model_invariant_uuid, model_version, model_name, tosca_node_type, description, nfc_function, nfc_naming_code, creation_timestamp, vnfc_cust_model_customization_uuid, vf_module_customization_id) VALUES
    (1, '9bcce658-9b37-11e8-98d0-529269fb1459', 'testModelInstanceName', 'b25735fe-9b37-11e8-98d0-529269fb1459', 'ba7e6ef0-9b37-11e8-98d0-529269fb1459', 'testModelVersion', 'testModelName', 'testToscaNodeType', 'testCvnfcCustomzationDescription', 'testNfcFunction', 'testNfcNamingCode', '2018-07-17 14:05:08', '9bcce658-9b37-11e8-98d0-529269fb1459', 3);

ALTER TABLE cvnfc_customization ALTER COLUMN id RESTART WITH 20655;
