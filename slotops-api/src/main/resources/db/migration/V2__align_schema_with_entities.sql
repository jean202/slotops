-- Align the schema with the JPA entities. The app runs with ddl-auto=validate, and V1 did not match
-- the entities, so the application could not start against a database migrated by V1 alone.

-- organization_members extends BaseEntity (created_at / updated_at).
alter table organization_members add column created_at timestamp with time zone not null default current_timestamp;
alter table organization_members add column updated_at timestamp with time zone not null default current_timestamp;
