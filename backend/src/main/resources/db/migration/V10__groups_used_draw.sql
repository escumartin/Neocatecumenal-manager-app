create table groups_used_draw (
    id           uuid        primary key,
    community_id uuid        not null,
    group_count  smallint    not null check (group_count between 2 and 20),
    marked_at    timestamptz not null
);
create index idx_groups_used_draw_community_marked on groups_used_draw (community_id, marked_at, id);

create table groups_used_draw_member (
    used_draw_id uuid     not null references groups_used_draw (id) on delete cascade,
    member_id    uuid     not null,
    group_number smallint not null check (group_number between 1 and 20),
    primary key (used_draw_id, member_id)
);
create index idx_groups_used_draw_member_member on groups_used_draw_member (member_id);
