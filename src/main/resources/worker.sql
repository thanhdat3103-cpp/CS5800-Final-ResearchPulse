create table if not exists processed_jobs (
    id uuid primary key,
    body clob not null
);
