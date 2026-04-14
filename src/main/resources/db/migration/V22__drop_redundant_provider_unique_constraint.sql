-- V22: Drop leftover unique constraint on (user_id, provider) in user_api_configs.
--
-- Background
-- ----------
-- V10 already intended to allow multiple API-key configs per provider per user
-- by dropping the SQL-level constraint named user_api_configs_user_id_provider_key.
-- However, Flyway was disabled (flyway.enabled=false) in application.yml, so V10
-- never executed.  Meanwhile, Hibernate ddl-auto=update was managing the schema
-- and had previously created a second, hash-named unique constraint
-- (uk3hwa0b418dtsc698mi88vo5tr) on the same columns.
--
-- Result: attempting to add a second "custom" (or any) provider config for the
-- same user triggers:
--   ERROR: duplicate key value violates unique constraint "uk3hwa0b418dtsc698mi88vo5tr"
--   Detail: Key (user_id, provider)=(1, custom) already exists.
--
-- This migration idempotently drops both possible constraint names so the feature
-- works as designed: unlimited configs per provider per user, one marked active.
--
-- Safety
-- ------
-- Both DROP statements use IF EXISTS, so:
--   - Existing DBs where only one or neither constraint was ever created are safe.
--   - Fresh installs (Flyway runs V1→V22 in order) are safe: neither constraint
--     exists at this point because the entity carries no @UniqueConstraint
--     annotation and V10's DDL-named drop has already cleared the SQL variant.
--
-- After this migration the only uniqueness invariant for this table is the
-- application-level "exactly one config per user may have active=true", enforced
-- by UserApiConfigService.activate() via repository.deactivateAllByUserId().

ALTER TABLE user_api_configs
    DROP CONSTRAINT IF EXISTS uk3hwa0b418dtsc698mi88vo5tr;

ALTER TABLE user_api_configs
    DROP CONSTRAINT IF EXISTS user_api_configs_user_id_provider_key;
