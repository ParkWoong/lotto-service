ALTER TABLE strategy
    ADD COLUMN replay_draws INT NULL,
    ADD COLUMN arm_hit_rate DECIMAL(7,6) NULL,
    ADD COLUMN random_hit_rate DECIMAL(7,6) NULL;
