-- Add indexes for performance optimization
CREATE INDEX IF NOT EXISTS idx_users_chat_id ON users(chat_id);
CREATE INDEX IF NOT EXISTS idx_users_language ON users(language);
CREATE INDEX IF NOT EXISTS idx_users_role ON users(role);
CREATE INDEX IF NOT EXISTS idx_city_photos_updated_at ON city_photos(updated_at);

-- Paginate broadcast queries instead of loading all users
