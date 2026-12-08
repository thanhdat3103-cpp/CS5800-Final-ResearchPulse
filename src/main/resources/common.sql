create table if not exists outbox (
    id uuid primary key,
    route varchar(100) not null,
    body clob not null,
    created_at timestamp with time zone default current_timestamp not null
);
