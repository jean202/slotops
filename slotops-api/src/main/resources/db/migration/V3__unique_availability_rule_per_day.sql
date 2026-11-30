-- Booking validation looks up a single availability rule per (resource, weekday); a second rule for
-- the same day made that lookup fail. Fails if duplicates already exist: remove them first.
alter table availability_rules
    add constraint uk_availability_rules_resource_day unique (resource_id, day_of_week);
