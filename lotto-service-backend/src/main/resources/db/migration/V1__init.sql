CREATE TABLE draw (
    id BIGINT NOT NULL AUTO_INCREMENT,
    game VARCHAR(20) NOT NULL,
    draw_date DATE NOT NULL,
    draw_no INT NULL,
    main_numbers VARCHAR(40) NOT NULL,
    extra_numbers VARCHAR(20) NOT NULL,
    source VARCHAR(20) NOT NULL,
    graded_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_draw_game_date (game, draw_date),
    UNIQUE KEY uk_draw_game_no (game, draw_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE strategy (
    id BIGINT NOT NULL AUTO_INCREMENT,
    game VARCHAR(20) NOT NULL,
    draw_date DATE NOT NULL,
    cold_weight DECIMAL(4,3) NOT NULL,
    hot_weight DECIMAL(4,3) NOT NULL,
    recent_window SMALLINT NOT NULL,
    reason VARCHAR(300) NULL,
    model VARCHAR(60) NOT NULL,
    fallback BOOLEAN NOT NULL,
    fallback_reason VARCHAR(30) NULL,
    total_duration_ms INT NULL,
    load_duration_ms INT NULL,
    eval_count INT NULL,
    score_avg_main DECIMAL(5,3) NULL,
    score_avg_extra DECIMAL(5,3) NULL,
    score_best_rank TINYINT NULL,
    scored_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_strategy_game_date (game, draw_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE pick (
    id BIGINT NOT NULL AUTO_INCREMENT,
    game VARCHAR(20) NOT NULL,
    draw_date DATE NOT NULL,
    main_numbers VARCHAR(40) NOT NULL,
    extra_numbers VARCHAR(20) NULL,
    algorithm VARCHAR(20) NOT NULL,
    strategy_id BIGINT NULL,
    prize_rank TINYINT NULL,
    matched_main TINYINT NULL,
    matched_extra TINYINT NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_pick_game_date (game, draw_date),
    KEY idx_pick_created (created_at),
    CONSTRAINT fk_pick_strategy FOREIGN KEY (strategy_id) REFERENCES strategy (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE draw_pick_stats (
    id BIGINT NOT NULL AUTO_INCREMENT,
    game VARCHAR(20) NOT NULL,
    draw_date DATE NOT NULL,
    algorithm VARCHAR(20) NOT NULL,
    prize_rank TINYINT NOT NULL,
    pick_count INT NOT NULL,
    matched_main_sum INT NOT NULL,
    matched_extra_sum INT NOT NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_stats (game, draw_date, algorithm, prize_rank)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE collect_status (
    game VARCHAR(20) NOT NULL,
    consecutive_failures INT NOT NULL DEFAULT 0,
    last_success_at DATETIME(3) NULL,
    last_failure_at DATETIME(3) NULL,
    last_error VARCHAR(500) NULL,
    alert_state VARCHAR(10) NOT NULL DEFAULT 'NONE',
    alerted_at DATETIME(3) NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (game)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ai_status (
    id TINYINT NOT NULL,
    consecutive_failures INT NOT NULL DEFAULT 0,
    last_success_at DATETIME(3) NULL,
    last_failure_at DATETIME(3) NULL,
    last_error VARCHAR(500) NULL,
    alerted_at DATETIME(3) NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO ai_status (id, updated_at) VALUES (1, UTC_TIMESTAMP(3));
