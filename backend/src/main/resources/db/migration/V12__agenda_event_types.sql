alter table event drop constraint event_type_check;
alter table event add constraint event_type_check
    check (type in ('WORD', 'CONVIVENCE', 'EUCHARIST', 'PASSAGE'));

alter table event alter column room_id drop not null;
alter table event alter column booking_request_id drop not null;
alter table event alter column start_time drop not null;
alter table event alter column end_time drop not null;

alter table event drop constraint event_booking_request_id_key;

alter table event
    add column end_date         date,
    add column venue_id         uuid,
    add column venue_kind       varchar(16) check (venue_kind in ('HOTEL', 'RESTAURANT')),
    add column venue_booking_id uuid,
    add column booking_id       uuid,
    add column series_id        uuid,
    add column readings         varchar(1000),
    add column body             varchar(2000),
    add column price            numeric(7, 2) check (price >= 0),
    add column version          bigint not null default 0;

alter table event add constraint ck_event_single_place check (not (room_id is not null and venue_id is not null));
alter table event add constraint ck_event_times_together check ((start_time is null) = (end_time is null));
alter table event add constraint ck_event_end_date_after check (end_date is null or end_date > event_date);

create index idx_event_community_event_date on event (community_id, event_date);
create index idx_event_series on event (series_id);
create index idx_event_venue_booking on event (venue_booking_id);
create index idx_event_booking_request on event (booking_request_id);

create table event_participant (
    event_id     uuid not null references event (id) on delete cascade,
    community_id uuid not null,
    primary key (event_id, community_id)
);

create index idx_event_participant_community on event_participant (community_id);
