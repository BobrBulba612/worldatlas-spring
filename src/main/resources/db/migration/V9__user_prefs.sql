-- Оформление приложения, общее для всех устройств человека.
CREATE TABLE user_prefs (
    chat_id BIGINT PRIMARY KEY,
    data VARCHAR(8000) NOT NULL
);
