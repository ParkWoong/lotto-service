CREATE TABLE bandit_arm (
    id BIGINT NOT NULL AUTO_INCREMENT,
    game VARCHAR(20) NOT NULL,
    cold_weight DECIMAL(4,3) NOT NULL,
    hot_weight DECIMAL(4,3) NOT NULL,
    recent_window SMALLINT NOT NULL,
    hits BIGINT NOT NULL,
    misses BIGINT NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_bandit_arm_game_grid (game, cold_weight, hot_weight, recent_window)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE bandit_state (
    game VARCHAR(20) NOT NULL,
    rule_valid_from DATE NOT NULL,
    grid_signature CHAR(64) NOT NULL,
    last_draw_date DATE NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (game)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
