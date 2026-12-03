create table news (
    id                  uuid          primary key,
    author_community_id uuid,
    title               varchar(120)  not null check (length(btrim(title)) > 0),
    body                varchar(4000) not null check (length(btrim(body)) > 0),
    published_at        timestamptz   not null,
    edited_at           timestamptz   check (edited_at is null or edited_at >= published_at),
    version             bigint        not null
);

create index idx_news_published on news (published_at desc, id desc);
create index idx_news_author_published on news (author_community_id, published_at desc, id desc);
