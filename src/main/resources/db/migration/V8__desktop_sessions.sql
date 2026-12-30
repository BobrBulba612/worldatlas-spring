-- Входы из приложения для компьютера: хранится только хеш ключа.
CREATE TABLE desktop_sessions (
    token_hash VARCHAR(64) PRIMARY KEY,
    chat_id BIGINT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
