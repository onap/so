-- Catalog records referenced by the integration tests, with their original primary keys.

INSERT INTO allotted_resource (model_uuid, model_invariant_uuid, model_version, model_name, tosca_node_type, subcategory, description, creation_timestamp) VALUES
    ('25e2d69b-3b22-47b8-b4c9-7b14fd4a80df', '8f5fe343-9a3a-4d31-a829-49b27bbfc1c4', '2.0', 'sotnvpnattachmentvF', 'org.openecomp.resource.vf.Sdwanvpnattachmentvf', 'Allotted Resource', 'sdwanvpnattachmentVF', '2019-01-24 09:59:16'),
    ('f6b7d4c6-e8a4-46e2-81bc-31cad5072842', 'b7a1b78e-6b6b-4b36-9698-8c9530da14af', '1.0', 'Tunnel_Xconn', '', '', '', '2017-05-26 15:08:24');

INSERT INTO ar_recipe (id, model_name, action, version_str, service_type, description, orchestration_uri, ar_param_xsd, recipe_timeout, creation_timestamp) VALUES
    (1, 'sotnvpnattachmentvF', 'createInstance', '2.0', 'VF', 'sotnvpnattachmentvF', '/mso/async/services/CreateSDNCNetworkResource', '', 180, '2019-01-24 09:59:16');

ALTER TABLE ar_recipe ALTER COLUMN id RESTART WITH 2;

INSERT INTO identity_services (id, identity_url, mso_id, mso_pass, admin_tenant, member_role, tenant_metadata, identity_server_type, identity_authentication_type, last_updated_by, creation_timestamp, update_timestamp, project_domain_name, user_domain_name, admin_project_domain_name) VALUES
    ('MTN13', 'http://localhost:28090/v2.0', 'm93945', '93937EA01B94A10A49279D4572B48369', 'admin', 'admin', true, 'KEYSTONE', 'USERNAME_PASSWORD', 'MSO_USER', '2018-07-17 14:02:33', '2018-07-17 14:02:33', NULL, NULL, 'Default');

INSERT INTO cloudify_managers (id, cloudify_url, username, password, version, last_updated_by, creation_timestamp, update_timestamp) VALUES
    ('mtn13', 'http://localhost:28090/v2.0', 'm93945', '93937EA01B94A10A49279D4572B48369', NULL, 'MSO_USER', '2018-07-17 14:05:08', '2018-07-17 14:05:08');

INSERT INTO instance_group (model_uuid, model_name, model_invariant_uuid, model_version, tosca_node_type, role, object_type, creation_timestamp, cr_model_uuid, instance_group_type) VALUES
    ('0c8692ef-b9c0-435d-a738-edf31e71f38b', 'network_collection_resource_1806..NetworkCollection..0', 'c675f5f6-c017-40cb-807a-cb806ad24c0f', '1', 'org.openecomp.resource.cr.NetworkCollectionResource1806', 'SUB_INTERFACE', 'L3_NETWORK', '2018-05-25 14:33:28', 'e083bdcd-449d-433d-9699-1bbc2d363f06', 'L3_NETWORK');

INSERT INTO collection_resource (model_uuid, model_name, model_invariant_uuid, model_version, tosca_node_type, description, creation_timestamp) VALUES
    ('e083bdcd-449d-433d-9699-1bbc2d363f06', 'Network_Collection_Resource_1806', '38273494-f61a-4645-bfe2-d971994bc3e5', '1.0', 'org.openecomp.resource.cr.NetworkCollectionResource1806', 'tbd', '2018-06-20 12:53:34');

INSERT INTO configuration (model_uuid, model_invariant_uuid, model_version, model_name, tosca_node_type, description, creation_timestamp) VALUES
    ('d2195b0e-307a-4d30-b82f-9c82001d965e', '2f0a4b7a-dfdb-4f82-a2ab-b65d1ddd5e8e', '13.0', 'Fabric Configuration', 'org.openecomp.nodes.FabricConfiguration', 'A fabric Configuration object', '2019-06-04 20:12:20');

INSERT INTO vnfc_customization (model_customization_uuid, model_instance_name, model_uuid, model_invariant_uuid, model_version, model_name, tosca_node_type, description, creation_timestamp, resource_input, vnfc_instance_group_customization_id) VALUES
    ('9bcce658-9b37-11e8-98d0-529269fb1459', 'testModelInstanceName', 'b25735fe-9b37-11e8-98d0-529269fb1459', 'ba7e6ef0-9b37-11e8-98d0-529269fb1459', 'testModelVersion', 'testModelName', 'toscaNodeType', 'testVnfcCustomizationDescription', '2018-07-17 14:05:08', NULL, NULL);

INSERT INTO external_service_to_internal_model_mapping (id, service_name, product_flavor, subscription_service_type, service_model_uuid) VALUES
    (3, 'MySpecialServiceName', 'Gold', 'Test', 'c94b1098-3c71-11e8-b467-0ed5f89f7199');

ALTER TABLE external_service_to_internal_model_mapping ALTER COLUMN id RESTART WITH 4;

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

INSERT INTO homing_instances (service_instance_id, cloud_owner, cloud_region_id, oof_directives) VALUES
    ('5df8b6de-2083-11e7-93ae-92361f232671', 'CloudOwner', 'CloudRegionId', '{"directives": [{"directives": [{"attributes": [{"attribute_value": "onap.hpa.flavor32","attribute_name": "firewall_flavor_name"}],"type": "flavor_directives"}],"type": "vnfc","id": "vfw"},{"directives": [{"attributes": [{"attribute_value": "onap.hpa.flavor33","attribute_name": "packetgen_flavor_name"}],"type": "flavor_directives"}],"type": "vnfc","id": "vgenerator"},{"directives": [{"attributes": [{"attribute_value": "onap.hpa.flavor32","attribute_name": "sink_flavor_name"}],"type": "flavor_directives"}],"type": "vnfc","id": "vsink"}]}'),
    ('5df8b6de-2083-11e7-93ae-92361f562672', 'CloudOwner', 'CloudRegionId', '{"directives": [{"directives": [{"attributes": [{"attribute_value": "onap.hpa.flavor32","attribute_name": "firewall_flavor_name"}],"type": "flavor_directives"}],"type": "vnfc","id": "vfw"},{"directives": [{"attributes": [{"attribute_value": "onap.hpa.flavor33","attribute_name": "packetgen_flavor_name"}],"type": "flavor_directives"}],"type": "vnfc","id": "vgenerator"},{"directives": [{"attributes": [{"attribute_value": "onap.hpa.flavor32","attribute_name": "sink_flavor_name"}],"type": "flavor_directives"}],"type": "vnfc","id": "vsink"}]}');

INSERT INTO northbound_request_ref_lookup (id, request_scope, macro_action, action, is_alacarte, min_api_version, max_api_version, is_toplevelflow, cloud_owner, service_type) VALUES
    (67, 'Service', 'Service-Create', 'createInstance', true, 7, 7, NULL, 'my-custom-cloud-owner', '*'),
    (68, 'Service', 'Service-Create', 'createInstance', true, 7, 7, NULL, 'my-custom-cloud-owner', 'TRANSPORT');

ALTER TABLE northbound_request_ref_lookup ALTER COLUMN id RESTART WITH 69;

INSERT INTO pnf_resource (orchestration_mode, description, creation_timestamp, model_uuid, model_invariant_uuid, model_version, model_name, tosca_node_type, resource_category, resource_sub_category) VALUES
    ('', 'PNF routing', '2019-03-08 12:00:28', 'ff2ae348-214a-11e7-93ae-92361f002680', '2fff5b20-214b-11e7-93ae-92361f002680', '1.0', 'PNF resource', NULL, NULL, NULL);

INSERT INTO pnf_resource_customization_to_service (service_model_uuid, resource_model_customization_uuid) VALUES
    ('5df8b6de-2083-11e7-93ae-92361f002676', '68dc9a92-214c-11e7-93ae-92361f002680');

INSERT INTO workflow (id, artifact_uuid, artifact_name, name, operation_name, version, description, body, resource_target, source, timeout_minutes, artifact_checksum, creation_timestamp) VALUES
    (8, '5b0c4322-643d-4c9f-b184-4516049e99b1', 'testingWorkflow.bpmn', 'testingWorkflow', 'create', 1, 'Test Workflow', NULL, 'vnf', 'sdc', NULL, 'MANUAL RECORD', DEFAULT);

ALTER TABLE workflow ALTER COLUMN id RESTART WITH 9;

INSERT INTO processing_flags (id, flag, value, endpoint, description, creation_timestamp, update_timestamp) VALUES
    (1, 'TESTFLAG', 'NO', 'TESTENDPOINT', 'TEST FLAG', DEFAULT, DEFAULT);

ALTER TABLE processing_flags ALTER COLUMN id RESTART WITH 2;

INSERT INTO rainy_day_handler_macro (id, flow_name, service_type, vnf_type, error_code, work_step, policy, secondary_policy, reg_ex_error_message, service_role) VALUES
    (111, 'AssignServiceInstanceBB', '*', '*', '*', '*', 'Rollback', 'Rollback', 'The Flavor ID.*could not be found.', '*');

ALTER TABLE rainy_day_handler_macro ALTER COLUMN id RESTART WITH 112;

INSERT INTO tosca_csar (artifact_uuid, name, version, description, artifact_checksum, url, creation_timestamp) VALUES
    ('0513f839-459d-46b6-aa3d-2edfef89a079', 'service-Ciservicee3756aea561a-csar.csar', '1', 'TOSCA definition package of the asset', 'YTk1MmY2MGVlNzVhYTU4YjgzYjliMjNjMmM3NzU1NDc=', '/sdc/v1/catalog/services/Ciservicee3756aea561a/1.0/artifacts/service-Ciservicee3756aea561a-csar.csar', '2017-11-27 11:38:27'),
    ('266eaf78-af74-45cd-83ec-9c477f189dc1', 'service-NetworkCollectionSvc0106-csar.csar', '1', 'TOSCA definition package of the asset', 'OGQ1M2QyYjU0OWMzZTY4MWVlYTNhOWIxNmQ2NjEyZDQ=', '/sdc/v1/catalog/services/NetworkCollectionSvc0106/1.0/artifacts/service-NetworkCollectionSvc0106-csar.csar', '2018-06-01 16:06:52');

INSERT INTO vnf_components (vnf_id, component_type, heat_template_id, heat_environment_id, creation_timestamp) VALUES
    (13961, 'VOLUME', 13843, 13961, '2016-05-19 20:22:02');

INSERT INTO vnf_components_recipe (id, vnf_type, vnf_component_type, action, service_type, version, description, orchestration_uri, vnf_component_param_xsd, recipe_timeout, creation_timestamp, vf_module_model_uuid) VALUES
    (39, NULL, 'volumeGroup', 'createInstance', NULL, '1', 'Gr api recipe to create volume-group', '/mso/async/services/WorkflowActionBB', NULL, 180, DEFAULT, '20c4431c-246d-11e7-93ae-92361f002671');

ALTER TABLE vnf_components_recipe ALTER COLUMN id RESTART WITH 40;

INSERT INTO vnf_recipe (id, nf_role, action, service_type, version_str, description, orchestration_uri, vnf_param_xsd, recipe_timeout, creation_timestamp, vf_module_id) VALUES
    (10041, 'GR-API-DEFAULT', 'createInstance', NULL, '1', 'Gr api recipe to create vnf', '/mso/async/services/WorkflowActionBB', NULL, 180, DEFAULT, NULL);

ALTER TABLE vnf_recipe ALTER COLUMN id RESTART WITH 10042;

INSERT INTO allotted_resource_customization (model_customization_uuid, model_instance_name, providing_service_model_uuid, providing_service_model_invariant_uuid, providing_service_model_name, target_network_role, nf_type, nf_role, nf_function, nf_naming_code, min_instances, max_instances, ar_model_uuid, creation_timestamp, resource_input) VALUES
    ('367a8ba9-057a-4506-b106-fbae818597c6', 'Sec_Tunnel_Xconn 11', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 'f6b7d4c6-e8a4-46e2-81bc-31cad5072842', '2017-01-20 16:14:20', NULL);

INSERT INTO cloud_sites (id, region_id, identity_service_id, cloud_version, clli, cloudify_id, platform, orchestrator, last_updated_by, creation_timestamp, update_timestamp, support_fabric, cloud_owner) VALUES
    ('mtn13', 'mtn13', 'MTN13', '2.5', 'MDT13', 'mtn13', NULL, 'orchestrator', 'MSO_USER', '2018-07-17 14:06:28', '2018-07-17 14:06:28', true, NULL);

INSERT INTO collection_resource_customization (model_customization_uuid, model_instance_name, role, object_type, function, collection_resource_type, creation_timestamp, cr_model_uuid) VALUES
    ('a07a5826-3281-485c-8f40-6988011ef3f2', 'Network_Collection_Resource_1806', '', 'NetworkCollection', '', '', '2018-06-01 16:06:52', 'e083bdcd-449d-433d-9699-1bbc2d363f06'),
    ('a07a5826-3281-485c-8f40-6988011ef3f3', 'Network_Collection_Resource_1806', '', 'NetworkCollection', '', '', '2018-06-01 16:06:52', 'e083bdcd-449d-433d-9699-1bbc2d363f06');

INSERT INTO heat_template_params (heat_template_artifact_uuid, param_name, is_required, param_type, param_alias) VALUES
    ('ff874603-4222-11e7-9252-005056850d2e', 'availability_zone_0', true, 'string', ''),
    ('ff874603-4222-11e7-9252-005056850d2e', 'exn_direct_net_fqdn', true, 'string', ''),
    ('ff874603-4222-11e7-9252-005056850d2e', 'exn_hsl_net_fqdn', true, 'string', '');

INSERT INTO network_resource (model_uuid, model_name, model_invariant_uuid, description, heat_template_artifact_uuid, neutron_network_type, model_version, tosca_node_type, aic_version_min, aic_version_max, orchestration_mode, creation_timestamp, resource_category, resource_sub_category) VALUES
    ('10b36f65-f4e6-4be6-ae49-9596dc1c47fc', 'CONTRAIL30_GNDIRECT', 'ce4ff476-9641-4e60-b4d5-b4abbec1271d', 'Contrail 30 GNDIRECT NW', 'aa874603-4222-11e7-9252-005056850d2e', 'BASIC', '1.0', '', '3.0', '', 'HEAT', '2017-01-17 20:35:05', NULL, NULL);

INSERT INTO temp_network_heat_template_lookup (network_resource_model_name, heat_template_artifact_uuid, aic_version_min, aic_version_max) VALUES
    ('CONTRAIL30_GNDIRECT', 'ff874603-4222-11e7-9252-005056850d2e', '3', '3');

INSERT INTO vnf_resource (orchestration_mode, description, creation_timestamp, model_uuid, aic_version_min, aic_version_max, model_invariant_uuid, model_version, model_name, tosca_node_type, heat_template_artifact_uuid, resource_category, resource_sub_category) VALUES
    ('HEAT', '1607 vSAMP10a - inherent network', '2017-04-14 21:46:28', 'ff2ae348-214a-11e7-93ae-92361f002671', '', '', '2fff5b20-214b-11e7-93ae-92361f002671', '1.0', 'vSAMP10a', 'VF', 'ff874603-4222-11e7-9252-005056850d2e', NULL, NULL),
    ('HEAT', '1607 vSAMP10a - inherent network', '2017-04-14 21:46:28', 'ff2ae348-214a-11e7-93ae-92361f002672', '', '', '2fff5b20-214b-11e7-93ae-92361f002671', '2.0', 'vSAMP10a', 'VF', 'ff874603-4222-11e7-9252-005056850d2e', NULL, NULL);

INSERT INTO orchestration_flow_reference (id, composite_action, seq_no, flow_name, flow_version, nb_req_ref_lookup_id, scope, action) VALUES
    (366, 'Service-Create', 1, 'AssignServiceInstanceBB', 1, 67, NULL, NULL),
    (367, 'Service-Create', 1, 'AssignServiceInstanceBB', 1, 68, NULL, NULL);

ALTER TABLE orchestration_flow_reference ALTER COLUMN id RESTART WITH 368;

INSERT INTO pnf_resource_customization (model_customization_uuid, model_instance_name, nf_type, nf_role, nf_function, nf_naming_code, creation_timestamp, pnf_resource_model_uuid, multi_stage_design, resource_input, cds_blueprint_name, cds_blueprint_version, skip_post_instantiation_configuration, controller_actor, default_software_version) VALUES
    ('68dc9a92-214c-11e7-93ae-92361f002680', 'PNF routing', 'routing', 'routing', 'routing', 'routing', '2019-03-08 12:00:29', 'ff2ae348-214a-11e7-93ae-92361f002680', NULL, NULL, 'test_configuration_restconf', '1.0.0', true, NULL, NULL);

INSERT INTO service (model_uuid, model_name, model_invariant_uuid, model_version, description, creation_timestamp, tosca_csar_artifact_uuid, service_type, service_role, environment_context, workload_context, service_category, resource_order, overall_distribution_status, onap_generated_naming, naming_policy, controller_actor, cds_blueprint_name, cds_blueprint_version, skip_post_instantiation_configuration, service_function) VALUES
    ('4694a55f-58b3-4f17-92a5-796d6f5ffd0d', 'Network_Collection_SVC_0106', 'afa5911f-87a7-4e99-a6dc-8e6cd7b86573', '1.0', 'tbd', '2018-06-01 16:06:52', '266eaf78-af74-45cd-83ec-9c477f189dc1', 'INFRASTRUCTURE', '', 'General_Revenue-Bearing', 'Production', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL),
    ('5df8b6de-2083-11e7-93ae-92361f002671', 'MSOTADevInfra_vSAMP10a_Service', '9647dfc4-2083-11e7-93ae-92361f002671', '1.0', 'MSO aLaCarte Vfmodule with addon', '2017-04-14 13:42:39', '0513f839-459d-46b6-aa3d-2edfef89a079', 'NA', 'NA', 'Luna', 'Oxygen', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL),
    ('5df8b6de-2083-11e7-93ae-92361f002672', 'MSOTADevInfra_vSAMP10a_Service', '9647dfc4-2083-11e7-93ae-92361f002671', '2.0', 'MSO aLaCarte Vfmodule with addon', '2017-04-14 13:42:39', NULL, 'NA', 'NA', 'Luna', 'Oxygen', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL),
    ('5df8b6de-2083-11e7-93ae-92361f002676', 'PNF_routing_service', '9647dfc4-2083-11e7-93ae-92361f002676', '1.0', 'PNF service', '2019-03-08 12:00:29', NULL, 'NA', 'NA', 'Luna', 'Oxygen', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL),
    ('5df8b6de-2083-11e7-93ae-92361f002679', 'MSOTADevInfra_Test_Service', '9647dfc4-2083-11e7-93ae-92361f002673', '3.0', 'MSO aLaCarte Vfmodule with addon', '2017-04-14 13:42:39', '0513f839-459d-46b6-aa3d-2edfef89a079', 'NA', 'NA', 'Luna', 'Oxygen', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL);

INSERT INTO collection_resource_instance_group_customization (collection_resource_customization_model_uuid, instance_group_model_uuid, function, description, subinterface_network_quantity, creation_timestamp) VALUES
    ('a07a5826-3281-485c-8f40-6988011ef3f2', '0c8692ef-b9c0-435d-a738-edf31e71f38b', 'ncfunction', 'ncdescription', 5, '2018-06-01 16:06:52'),
    ('a07a5826-3281-485c-8f40-6988011ef3f3', '0c8692ef-b9c0-435d-a738-edf31e71f38b', 'ncfunction', 'ncdescription', 5, '2018-06-01 16:06:52');

INSERT INTO collection_network_resource_customization (model_customization_uuid, model_instance_name, network_technology, network_type, network_role, network_scope, creation_timestamp, network_resource_model_uuid, instance_group_model_uuid, crc_model_customization_uuid) VALUES
    ('1a61be4b-3378-4c9a-91c8-c919519b2d01', 'CONTRAIL30_GNDIRECT 9', '', '', '', '', '2017-04-19 14:28:32', '10b36f65-f4e6-4be6-ae49-9596dc1c47fc', '0c8692ef-b9c0-435d-a738-edf31e71f38b', 'a07a5826-3281-485c-8f40-6988011ef3f2');

INSERT INTO network_resource_customization (model_customization_uuid, model_instance_name, network_technology, network_type, network_role, network_scope, creation_timestamp, network_resource_model_uuid, resource_input) VALUES
    ('3bdbb104-476c-483e-9f8b-c095b3d308ac', 'CONTRAIL30_GNDIRECT 9', '', '', '', '', '2017-04-19 14:28:32', '10b36f65-f4e6-4be6-ae49-9596dc1c47fc', NULL);

INSERT INTO vf_module (model_uuid, model_invariant_uuid, model_version, model_name, description, is_base, heat_template_artifact_uuid, vol_heat_template_artifact_uuid, creation_timestamp, vnf_resource_model_uuid) VALUES
    ('066de97e-253e-11e7-93ae-92361f002671', '64efd51a-2544-11e7-93ae-92361f002671', '2', 'vSAMP10aDEV::PCM::module-1', 'vSAMP10a DEV PCM', false, 'ff87482f-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:56', 'ff2ae348-214a-11e7-93ae-92361f002671'),
    ('066de97e-253e-11e7-93ae-92361f002672', '64efd51a-2544-11e7-93ae-92361f002671', '2', 'vSAMP10aDEV::PCM::module-1', 'vSAMP10a DEV PCM', false, 'ff87482f-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:56', 'ff2ae348-214a-11e7-93ae-92361f002671'),
    ('20c4431c-246d-11e7-93ae-92361f002671', '78ca26d0-246d-11e7-93ae-92361f002671', '2', 'vSAMP10aDEV::base::module-0', 'vSAMP10a DEV Base', true, 'ff874603-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:56', 'ff2ae348-214a-11e7-93ae-92361f002671'),
    ('20c4431c-246d-11e7-93ae-92361f002672', '78ca26d0-246d-11e7-93ae-92361f002671', '2', 'vSAMP10aDEV::base::module-0', 'vSAMP10a DEV Base', true, 'ff874603-4222-11e7-9252-005056850d2e', NULL, '2016-09-14 18:19:56', 'ff2ae348-214a-11e7-93ae-92361f002671');

INSERT INTO vnf_resource_to_workflow (id, vnf_resource_model_uuid, workflow_id) VALUES
    (1, 'ff2ae348-214a-11e7-93ae-92361f002671', 8);

ALTER TABLE vnf_resource_to_workflow ALTER COLUMN id RESTART WITH 2;

INSERT INTO allotted_resource_customization_to_service (service_model_uuid, resource_model_customization_uuid) VALUES
    ('5df8b6de-2083-11e7-93ae-92361f002671', '367a8ba9-057a-4506-b106-fbae818597c6'),
    ('5df8b6de-2083-11e7-93ae-92361f002672', '367a8ba9-057a-4506-b106-fbae818597c6');

INSERT INTO collection_resource_customization_to_service (service_model_uuid, resource_model_customization_uuid) VALUES
    ('4694a55f-58b3-4f17-92a5-796d6f5ffd0d', 'a07a5826-3281-485c-8f40-6988011ef3f2');

INSERT INTO service_recipe (id, action, version_str, description, orchestration_uri, service_param_xsd, recipe_timeout, service_timeout_interim, creation_timestamp, service_model_uuid) VALUES
    (8, 'createInstance', '8', 'MSOTADevInfra aLaCarte', '/mso/async/services/CreateGenericALaCarteServiceInstance', NULL, 180, 0, '2017-04-14 19:18:20', '4694a55f-58b3-4f17-92a5-796d6f5ffd0d');

INSERT INTO vnf_resource_customization (id, model_customization_uuid, model_instance_name, min_instances, max_instances, availability_zone_max_count, nf_type, nf_role, nf_function, nf_naming_code, multi_stage_design, creation_timestamp, vnf_resource_model_uuid, service_model_uuid, resource_input, cds_blueprint_name, cds_blueprint_version, skip_post_instantiation_configuration, vnfcinstancegroup_order, nf_data_valid, controller_actor) VALUES
    (1, '68dc9a92-214c-11e7-93ae-92361f002671', 'vSAMP10a 1', 0, 0, 0, 'vSAMP', 'vSAMP', 'vSAMP', 'vSAMP', NULL, '2017-05-26 15:08:24', 'ff2ae348-214a-11e7-93ae-92361f002671', '5df8b6de-2083-11e7-93ae-92361f002671', '{\"resource_input\":\"test\"}', NULL, NULL, false, NULL, false, NULL),
    (2, '68dc9a92-214c-11e7-93ae-92361f002672', 'vSAMP10a 2', 0, 0, 0, 'vSAMP', 'vSAMP', 'vSAMP', 'vSAMP', NULL, '2017-05-26 15:08:24', 'ff2ae348-214a-11e7-93ae-92361f002672', '5df8b6de-2083-11e7-93ae-92361f002672', NULL, NULL, NULL, false, NULL, false, NULL);

ALTER TABLE vnf_resource_customization ALTER COLUMN id RESTART WITH 3;

INSERT INTO network_resource_customization_to_service (service_model_uuid, resource_model_customization_uuid) VALUES
    ('5df8b6de-2083-11e7-93ae-92361f002671', '3bdbb104-476c-483e-9f8b-c095b3d308ac'),
    ('5df8b6de-2083-11e7-93ae-92361f002672', '3bdbb104-476c-483e-9f8b-c095b3d308ac');

INSERT INTO vf_module_to_heat_files (vf_module_model_uuid, heat_files_artifact_uuid) VALUES
    ('066de97e-253e-11e7-93ae-92361f002671', '00535bdd-0878-4478-b95a-c575c742bfb0'),
    ('20c4431c-246d-11e7-93ae-92361f002671', '00535bdd-0878-4478-b95a-c575c742bfb0');

INSERT INTO vf_module_customization (id, model_customization_uuid, label, initial_count, min_instances, max_instances, availability_zone_count, heat_environment_artifact_uuid, vol_environment_artifact_uuid, creation_timestamp, vf_module_model_uuid, vnf_resource_customization_id, skip_post_instantiation_configuration) VALUES
    (1, 'cb82ffd8-252a-11e7-93ae-92361f002671', 'base', 1, 0, 0, 0, 'fefb1601-4222-11e7-9252-005056850d2e', NULL, '2017-05-26 15:08:23', '20c4431c-246d-11e7-93ae-92361f002671', 1, true),
    (2, 'b4ea86b4-253f-11e7-93ae-92361f002671', 'PCM', 0, 0, 0, 0, 'fefb1751-4333-11e7-9252-005056850d2e', NULL, '2017-05-26 15:08:23', '066de97e-253e-11e7-93ae-92361f002671', 1, true),
    (3, 'cb82ffd8-252a-11e7-93ae-92361f002672', 'base', 1, 0, 0, 0, 'fefb1601-4222-11e7-9252-005056850d2e', NULL, '2017-05-26 15:08:23', '20c4431c-246d-11e7-93ae-92361f002672', 2, true),
    (4, 'b4ea86b4-253f-11e7-93ae-92361f002672', 'PCM', 0, 0, 0, 0, 'fefb1751-4333-11e7-9252-005056850d2e', NULL, '2017-05-26 15:08:23', '066de97e-253e-11e7-93ae-92361f002672', 2, true);

ALTER TABLE vf_module_customization ALTER COLUMN id RESTART WITH 5;

INSERT INTO cvnfc_customization (id, model_customization_uuid, model_instance_name, model_uuid, model_invariant_uuid, model_version, model_name, tosca_node_type, description, nfc_function, nfc_naming_code, creation_timestamp, vnfc_cust_model_customization_uuid, vf_module_customization_id) VALUES
    (1, 'dadc2c8c-2bab-11e9-b210-d663bd873d93', 'testModelInstanceName', 'b25735fe-9b37-11e8-98d0-529269fb1459', 'ba7e6ef0-9b37-11e8-98d0-529269fb1459', 'testModelVersion', 'testModelName', 'testToscaNodeType', 'testCvnfcCustomzationDescription', 'testNfcFunction', 'testNfcNamingCode', '2018-07-17 14:05:08', '9bcce658-9b37-11e8-98d0-529269fb1459', 1),
    (2, 'dadc2c8c-2bab-11e9-b210-d663bd873d95', 'testModelInstanceName', 'b25735fe-9b37-11e8-98d0-529269fb1459', 'ba7e6ef0-9b37-11e8-98d0-529269fb1459', 'testModelVersion', 'testModelName', 'testToscaNodeType', 'testCvnfcCustomzationDescription', 'testNfcFunction', 'testNfcNamingCode', '2018-07-17 14:05:08', '9bcce658-9b37-11e8-98d0-529269fb1459', 1);

INSERT INTO cvnfc_configuration_customization (id, model_customization_uuid, model_instance_name, configuration_type, configuration_role, configuration_function, policy_name, creation_timestamp, configuration_model_uuid, cvnfc_customization_id) VALUES
    (20654, '386c9aa7-9318-48ee-a6d1-1bf0f85de385', 'Fabric Configuration 0', '5G', 'Fabric Config', 'Network Cloud', 'Config_MS_fabric_configuration_FRWL.1.xml', '2019-06-04 20:12:20', 'd2195b0e-307a-4d30-b82f-9c82001d965e', 2);

ALTER TABLE cvnfc_configuration_customization ALTER COLUMN id RESTART WITH 20655;
