-- пароли аккаунтов приложения: только соль и хеш
create table if not exists app_passwords (
    chat_id bigint not null primary key,
    hash varchar(200) not null
);
