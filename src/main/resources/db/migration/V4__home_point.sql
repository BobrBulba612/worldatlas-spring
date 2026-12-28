-- Точка дома на карте: широта и долгота, если человек указал её сам.
alter table users add column if not exists home_lat double precision;
alter table users add column if not exists home_lon double precision;
