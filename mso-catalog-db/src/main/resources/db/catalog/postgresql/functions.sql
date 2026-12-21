-- MariaDB updates this timestamp on JDBC writes that change another column.
CREATE FUNCTION catalog_touch_processing_flag() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.update_timestamp IS NOT DISTINCT FROM OLD.update_timestamp
        AND NEW::text COLLATE "C" IS DISTINCT FROM OLD::text COLLATE "C" THEN
        NEW.update_timestamp := statement_timestamp();
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER touch_processing_flag BEFORE UPDATE ON processing_flags
    FOR EACH ROW EXECUTE FUNCTION catalog_touch_processing_flag();

-- Row locks alone cannot make a newly committed child visible to a parent
-- cascade's repeatable-read snapshot. Each child write creates an MVCC row
-- version in its relationship's guard. A stale parent snapshot encounters
-- SQLSTATE 40001 when it tries to lock that row.
CREATE SCHEMA so_catalog_internal;

CREATE TABLE so_catalog_internal.reference_guard (
    parent_name name PRIMARY KEY,
    version_marker boolean NOT NULL DEFAULT false
);

INSERT INTO so_catalog_internal.reference_guard (parent_name) VALUES ('model_recipe'), ('vf_module');

CREATE FUNCTION so_catalog_internal.mark_child_write() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    -- Acquire the parent table lock before the guard, in the same order as
    -- parent statements. This also waits for a parent TRUNCATE to finish.
    EXECUTE format('LOCK TABLE %I.%I IN ROW SHARE MODE', TG_TABLE_SCHEMA, TG_ARGV[0]);
    UPDATE so_catalog_internal.reference_guard
        SET version_marker = NOT version_marker WHERE parent_name = TG_ARGV[0]::name;
    RETURN NULL;
END;
$$;

CREATE FUNCTION so_catalog_internal.lock_before_parent_change() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    PERFORM 1 FROM so_catalog_internal.reference_guard WHERE parent_name = TG_TABLE_NAME FOR NO KEY UPDATE;
    RETURN NULL;
END;
$$;

CREATE TRIGGER guard_child_write BEFORE INSERT OR UPDATE OF recipe ON model
    FOR EACH STATEMENT EXECUTE FUNCTION so_catalog_internal.mark_child_write('model_recipe');
CREATE TRIGGER guard_child_write BEFORE INSERT OR UPDATE OF vf_module_model_uuid ON vf_module_customization
    FOR EACH STATEMENT EXECUTE FUNCTION so_catalog_internal.mark_child_write('vf_module');
CREATE TRIGGER guard_child_write BEFORE INSERT OR UPDATE OF vf_module_model_uuid ON vf_module_to_heat_files
    FOR EACH STATEMENT EXECUTE FUNCTION so_catalog_internal.mark_child_write('vf_module');

CREATE TRIGGER guard_parent_change BEFORE DELETE OR UPDATE OF model_id OR TRUNCATE ON model_recipe
    FOR EACH STATEMENT EXECUTE FUNCTION so_catalog_internal.lock_before_parent_change();
CREATE TRIGGER guard_parent_change BEFORE DELETE OR UPDATE OF model_uuid OR TRUNCATE ON vf_module
    FOR EACH STATEMENT EXECUTE FUNCTION so_catalog_internal.lock_before_parent_change();

REVOKE EXECUTE ON FUNCTION so_catalog_internal.mark_child_write() FROM PUBLIC;
REVOKE EXECUTE ON FUNCTION so_catalog_internal.lock_before_parent_change() FROM PUBLIC;

-- The legacy model.recipe relationship targets model_recipe.model_id, which can have
-- several actions. PostgreSQL foreign keys require a unique target. Lock matching
-- parent rows during the check and cascade each parent key change as InnoDB does.
CREATE FUNCTION catalog_check_recipe_group() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.recipe IS NOT NULL THEN
        PERFORM 1 FROM model_recipe WHERE model_id = NEW.recipe FOR KEY SHARE;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'No model_recipe for model.recipe %', NEW.recipe USING ERRCODE = '23503';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER check_recipe_group BEFORE INSERT OR UPDATE OF recipe ON model
    FOR EACH ROW EXECUTE FUNCTION catalog_check_recipe_group();

CREATE FUNCTION catalog_cascade_recipe_group() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        DELETE FROM model WHERE recipe = OLD.model_id;
    ELSIF NEW.model_id IS DISTINCT FROM OLD.model_id THEN
        UPDATE model SET recipe = NEW.model_id WHERE recipe = OLD.model_id;
    END IF;
    RETURN NULL;
END;
$$;

CREATE TRIGGER cascade_recipe_group AFTER DELETE OR UPDATE OF model_id ON model_recipe
    FOR EACH ROW EXECUTE FUNCTION catalog_cascade_recipe_group();

-- Both VF module link tables also refer to a prefix of a composite key.
CREATE FUNCTION catalog_check_vf_module() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.vf_module_model_uuid IS NOT NULL THEN
        PERFORM 1 FROM vf_module WHERE model_uuid = NEW.vf_module_model_uuid FOR KEY SHARE;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'Unknown vf_module %', NEW.vf_module_model_uuid USING ERRCODE = '23503';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER check_vf_module BEFORE INSERT OR UPDATE OF vf_module_model_uuid ON vf_module_customization
    FOR EACH ROW EXECUTE FUNCTION catalog_check_vf_module();
CREATE TRIGGER check_vf_module BEFORE INSERT OR UPDATE OF vf_module_model_uuid ON vf_module_to_heat_files
    FOR EACH ROW EXECUTE FUNCTION catalog_check_vf_module();

CREATE FUNCTION catalog_cascade_vf_module() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        DELETE FROM vf_module_customization WHERE vf_module_model_uuid = OLD.model_uuid;
        DELETE FROM vf_module_to_heat_files WHERE vf_module_model_uuid = OLD.model_uuid;
    ELSIF NEW.model_uuid::text COLLATE "C" IS DISTINCT FROM OLD.model_uuid::text COLLATE "C" THEN
        UPDATE vf_module_customization SET vf_module_model_uuid = NEW.model_uuid WHERE vf_module_model_uuid = OLD.model_uuid;
        UPDATE vf_module_to_heat_files SET vf_module_model_uuid = NEW.model_uuid WHERE vf_module_model_uuid = OLD.model_uuid;
    END IF;
    RETURN NULL;
END;
$$;

CREATE TRIGGER cascade_vf_module AFTER DELETE OR UPDATE OF model_uuid ON vf_module
    FOR EACH ROW EXECUTE FUNCTION catalog_cascade_vf_module();

CREATE FUNCTION catalog_check_truncated_parent() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME = 'model_recipe' THEN
        IF EXISTS (SELECT 1 FROM model WHERE recipe IS NOT NULL) THEN
            RAISE EXCEPTION 'TRUNCATE would orphan model.recipe' USING ERRCODE = '23503';
        END IF;
    ELSIF EXISTS (SELECT 1 FROM vf_module_customization WHERE vf_module_model_uuid IS NOT NULL)
        OR EXISTS (SELECT 1 FROM vf_module_to_heat_files WHERE vf_module_model_uuid IS NOT NULL) THEN
        RAISE EXCEPTION 'TRUNCATE would orphan VF module links' USING ERRCODE = '23503';
    END IF;
    RETURN NULL;
END;
$$;

CREATE TRIGGER check_truncated_recipe AFTER TRUNCATE ON model_recipe
    FOR EACH STATEMENT EXECUTE FUNCTION catalog_check_truncated_parent();
CREATE TRIGGER check_truncated_vf_module AFTER TRUNCATE ON vf_module
    FOR EACH STATEMENT EXECUTE FUNCTION catalog_check_truncated_parent();

-- Catalog model versions are ordered like the legacy INET_ATON over the first
-- four zero-padded components. Invalid components sort behind valid versions.
CREATE FUNCTION catalog_version_key(version text) RETURNS bigint
LANGUAGE plpgsql IMMUTABLE STRICT PARALLEL SAFE AS $$
DECLARE
    components text[] := string_to_array((version || '.0.0.0') COLLATE "C", '.');
    component text;
    value integer;
    result bigint := 0;
BEGIN
    FOR i IN 1..4 LOOP
        component := components[i] COLLATE "C";
        IF (i = 4 AND component = '') OR component COLLATE "C" ~ '[^0-9]' THEN
            RETURN NULL;
        END IF;
        component := ltrim(component, '0');
        IF length(component) > 3 THEN
            RETURN NULL;
        END IF;
        value := coalesce(nullif(component, ''), '0')::integer;
        IF value > 255 THEN
            RETURN NULL;
        END IF;
        result := result * 256 + value;
    END LOOP;
    RETURN result;
END;
$$;
