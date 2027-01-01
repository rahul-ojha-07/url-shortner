CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) UNIQUE,
    password VARCHAR(255),
    role ENUM('ADMIN','USER'),
    username VARCHAR(255)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE url_mapping (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    click_count BIGINT NOT NULL,
    created_at DATETIME(6),
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    destination_url TEXT NOT NULL,
    expires_at DATETIME(6),
    short_key VARCHAR(10) NOT NULL,
    user_id BIGINT,
    UNIQUE KEY idx_short_key (short_key),
    FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE click_event (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    clicked_at DATETIME(6) NOT NULL,
    url_mapping_id BIGINT,
    FOREIGN KEY (url_mapping_id) REFERENCES url_mapping(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
