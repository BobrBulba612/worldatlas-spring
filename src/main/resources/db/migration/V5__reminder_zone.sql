-- Пояс напоминалки запоминается при создании: свои города и точки с карты по названию не найти.
alter table reminders add column if not exists time_zone varchar(64);
