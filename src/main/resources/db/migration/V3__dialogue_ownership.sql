ALTER TABLE dialogue_history ADD COLUMN owner_user_id VARCHAR(36) REFERENCES app_user(id);
ALTER TABLE dialogue_generation_request ADD COLUMN owner_user_id VARCHAR(36) REFERENCES app_user(id);
ALTER TABLE dialogue_generation_request DROP CONSTRAINT dialogue_generation_request_idempotency_key_key;
ALTER TABLE dialogue_generation_request ADD CONSTRAINT dialogue_generation_owner_key_unique
    UNIQUE (owner_user_id, idempotency_key);
CREATE INDEX dialogue_history_owner_order ON dialogue_history (owner_user_id, created_time DESC, id DESC);
CREATE INDEX dialogue_generation_owner_daily ON dialogue_generation_request (owner_user_id, daily_period_start, state);
CREATE INDEX dialogue_generation_owner_weekly ON dialogue_generation_request (owner_user_id, weekly_period_start, state);
