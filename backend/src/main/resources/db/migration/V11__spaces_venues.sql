create table venue (
    id         uuid        primary key,
    kind       varchar(16) not null check (kind in ('HOTEL', 'RESTAURANT')),
    name       varchar(80) not null,
    active     boolean     not null default true,
    version    bigint      not null,
    created_at timestamptz not null
);

create unique index uk_venue_active_kind_name on venue (kind, lower(name)) where active;

create table venue_booking (
    id           uuid        primary key,
    venue_id     uuid        not null references venue (id),
    community_id uuid        not null,
    event_id     uuid        not null,
    first_date   date        not null,
    last_date    date        not null,
    status       varchar(16) not null check (status in ('CONFIRMED', 'CANCELLED')),
    period       daterange   generated always as (daterange(first_date, last_date, '[]')) stored,
    version      bigint      not null,
    created_at   timestamptz not null,
    check (last_date >= first_date),
    constraint ex_venue_booking_venue_period exclude using gist (venue_id with =, period with &&)
        where (status = 'CONFIRMED')
);

create unique index uk_venue_booking_confirmed_event on venue_booking (event_id) where status = 'CONFIRMED';
create index idx_venue_booking_community on venue_booking (community_id);
create index idx_venue_booking_last_date on venue_booking (last_date);

alter table booking add column event_id uuid;

create unique index uk_booking_active_event on booking (event_id)
    where event_id is not null and status in ('PENDING', 'APPROVED');

alter table booking_request drop constraint booking_request_event_id_key;

create unique index uk_booking_request_active_event on booking_request (event_id)
    where event_id is not null and status in ('PENDING', 'APPROVED');
