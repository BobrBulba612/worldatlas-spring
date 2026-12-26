-- Цитата вопроса над ответом поддержки.
alter table chat_messages add column if not exists quote varchar(200);

-- Hibernate вешал на роль проверку со списком значений того дня, когда создавалась таблица.
-- Из-за неё новые роли не записываются.
alter table users drop constraint if exists users_role_check;

-- Мини-приложение записывало новым людям вместо имени слово webapp.
-- Настоящие имя и ник вернутся, когда человек откроет бота или приложение.
update users set username = null, first_name = null, last_name = null
where username = 'webapp' and first_name = '';

update support_messages set username = 'unknown' where username = 'webapp';
