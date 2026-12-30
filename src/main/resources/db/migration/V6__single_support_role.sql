-- Роль SUPPORTER (значок за донат) убрана: остаётся только SUPPORT для поддержки.
UPDATE users SET role = 'USER' WHERE role = 'SUPPORTER';
