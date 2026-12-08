create table if not exists jobs (
    id uuid primary key,
    status varchar(16) not null,
    query_json clob not null,
    body clob not null
);
