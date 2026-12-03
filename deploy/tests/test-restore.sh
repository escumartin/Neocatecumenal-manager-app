#!/usr/bin/env bash
set -uo pipefail

project="neocatecumenal-restore-test"
. "$(cd "$(dirname "$0")" && pwd)/backup-lib.sh"

backup="$deploy/bin/neocat-backup"
restore="$deploy/bin/neocat-restore"
report="$work/restore.report"

community_1="00000000-0000-0000-0000-000000000c01"
community_2="00000000-0000-0000-0000-000000000c02"
user_erased="00000000-0000-0000-0000-0000000000a1"
user_kept="00000000-0000-0000-0000-0000000000a2"
member_deleted="00000000-0000-0000-0000-0000000000d1"
member_withdrawn="00000000-0000-0000-0000-0000000000d2"
member_responsible="00000000-0000-0000-0000-0000000000d3"
member_linked="00000000-0000-0000-0000-0000000000d4"
member_old_erasure="00000000-0000-0000-0000-0000000000d5"
member_untouched="00000000-0000-0000-0000-0000000000d6"
member_spouse_of_deleted="00000000-0000-0000-0000-0000000000d7"
member_spouse_of_responsible="00000000-0000-0000-0000-0000000000d8"
member_married_kept="00000000-0000-0000-0000-0000000000d9"
member_spouse_of_kept="00000000-0000-0000-0000-0000000000da"
draw_one="00000000-0000-0000-0000-000000000d11"
draw_two="00000000-0000-0000-0000-000000000d12"
draw_three="00000000-0000-0000-0000-000000000d13"
eucharist_event="00000000-0000-0000-0000-000000000523"
hotel_event="00000000-0000-0000-0000-000000000524"
hotel_venue="00000000-0000-0000-0000-000000000531"
hotel_booking="00000000-0000-0000-0000-000000000541"
community_news="00000000-0000-0000-0000-000000000551"
parish_news="00000000-0000-0000-0000-000000000552"
legacy_member="00000000-0000-0000-0000-0000000000db"
legacy_erasure="00000000-0000-0000-0000-000000000b11"

run_backup() {
  "$backup" >"$output" 2>&1
}

run_restore() {
  "$restore" "$@" >"$report" 2>&1
}

restored() {
  sql "$1" "$2"
}

production_fingerprint() {
  sql "select md5(string_agg(t, '|' order by t)) from (
         select 'u:' || id || user_id from identity_erasure
         union all select 'm:' || id || member_id || coalesce(field, '') from community_erasure
         union all select 'c:' || id || coalesce(mobile, '') || given_name from community_member
         union all select 's:' || id from identity_session) rows"
}

seed_database() {
  sql "insert into identity_community (id, number, active) values ('$community_1', 1, true), ('$community_2', 2, true)" >/dev/null
  sql "insert into community (id, number, status, version) values ('$community_1', 1, 'ACTIVE', 0), ('$community_2', 2, 'ACTIVE', 0)" >/dev/null
  sql "insert into identity_user (id, access_id, name, role, community_id, password_hash, password_change_required, version) values
         ('$user_erased', 100001, 'Usuaria Borrada', 'REGISTERED', '$community_1', 'hash-ficticio', false, 0),
         ('$user_kept', 100002, 'Usuario Conservado', 'MODERATOR', '$community_1', 'hash-ficticio', false, 0)" >/dev/null
  sql "insert into identity_session (id, user_id, token_hash, created_at, last_used_at) values
         ('00000000-0000-0000-0000-0000000000e1', '$user_erased', decode('01', 'hex'), now(), now()),
         ('00000000-0000-0000-0000-0000000000e2', '$user_kept', decode('02', 'hex'), now(), now())" >/dev/null
  sql "insert into community_member (id, community_id, given_name, surnames, mobile, landline, email, user_id, version) values
         ('$member_deleted', '$community_1', 'Zenobia', 'Quirógrafo', '600000101', null, 'zenobia.q@example.test', null, 0),
         ('$member_withdrawn', '$community_1', 'Hermenegilda', 'Valdemoro', '600000102', null, 'hermenegilda.v@example.test', null, 0),
         ('$member_responsible', '$community_1', 'Anselmo', 'Piedrahita', '600000103', '900000103', null, null, 0),
         ('$member_linked', '$community_1', 'Casimira', 'Villamayor', null, null, null, '$user_erased', 0),
         ('$member_old_erasure', '$community_2', 'Eufrasio', 'Garrapata', '600000104', null, null, null, 0),
         ('$member_untouched', '$community_2', 'Telesforo', 'Almendral', '600000105', null, null, null, 0),
         ('$member_spouse_of_deleted', '$community_1', 'Prudencia', 'Mataelpino', null, null, null, null, 0),
         ('$member_spouse_of_responsible', '$community_1', 'Leocadia', 'Cenicientos', null, null, null, null, 0),
         ('$member_married_kept', '$community_1', 'Baldomero', 'Navalcarnero', null, null, null, null, 0),
         ('$member_spouse_of_kept', '$community_1', 'Engracia', 'Colmenarejo', null, null, null, null, 0)" >/dev/null
  seed_marriages_and_used_draws
  sql "update community set responsible_member_id = '$member_responsible' where id = '$community_1'" >/dev/null
  seed_spaces_and_agenda
  seed_news
  sql "insert into community_contact_consent (id, member_id, field, decision, channel, recorded_by_user_id, recorder_role, notice_given, recorded_at) values
         ('00000000-0000-0000-0000-0000000000f1', '$member_deleted', 'MOBILE', 'GRANTED', 'VERBAL', '$user_kept', 'MODERATOR', true, now())" >/dev/null
  sql "insert into community_erasure (id, member_id, field, erased_at) values
         ('00000000-0000-0000-0000-0000000000f9', '$member_old_erasure', null, now() - interval '1 day')" >/dev/null
}

seed_marriages_and_used_draws() {
  sql "update community_member set spouse_id = case id
         when '$member_deleted' then '$member_spouse_of_deleted'::uuid
         when '$member_spouse_of_deleted' then '$member_deleted'::uuid
         when '$member_responsible' then '$member_spouse_of_responsible'::uuid
         when '$member_spouse_of_responsible' then '$member_responsible'::uuid
         when '$member_married_kept' then '$member_spouse_of_kept'::uuid
         when '$member_spouse_of_kept' then '$member_married_kept'::uuid end
       where id in ('$member_deleted', '$member_spouse_of_deleted', '$member_responsible',
         '$member_spouse_of_responsible', '$member_married_kept', '$member_spouse_of_kept')" >/dev/null
  sql "insert into groups_used_draw (id, community_id, group_count, marked_at) values
         ('$draw_one', '$community_1', 2, now()), ('$draw_two', '$community_1', 2, now()),
         ('$draw_three', '$community_1', 2, now())" >/dev/null
  sql "insert into groups_used_draw_member (used_draw_id, member_id, group_number) values
         ('$draw_one', '$member_deleted', 1), ('$draw_one', '$member_spouse_of_deleted', 1),
         ('$draw_one', '$member_responsible', 2), ('$draw_one', '$member_spouse_of_responsible', 2),
         ('$draw_one', '$member_married_kept', 1),
         ('$draw_two', '$member_deleted', 1), ('$draw_two', '$member_spouse_of_deleted', 1),
         ('$draw_two', '$member_responsible', 2), ('$draw_two', '$member_spouse_of_responsible', 2),
         ('$draw_two', '$member_married_kept', 1),
         ('$draw_three', '$member_deleted', 1), ('$draw_three', '$member_married_kept', 2)" >/dev/null
}

seed_spaces_and_agenda() {
  local room="00000000-0000-0000-0000-000000000501"
  sql "insert into room (id, name, active, version, created_at) values ('$room', 'Salón ficticio', true, 0, now())" >/dev/null
  sql "insert into booking_request (id, room_id, community_id, requested_by, event_id, reason, first_date, last_date, start_time, end_time, status, version, created_at) values
         ('00000000-0000-0000-0000-000000000511', '$room', '$community_1', '$user_erased', null, 'Motivo ficticio', current_date + 10, current_date + 10, '18:00', '19:00', 'APPROVED', 0, now()),
         ('00000000-0000-0000-0000-000000000512', '$room', '$community_1', '$user_kept', null, 'Motivo ficticio', current_date + 11, current_date + 11, '18:00', '19:00', 'APPROVED', 0, now())" >/dev/null
  sql "insert into booking_status_change (booking_request_id, from_status, to_status, changed_by, changed_at) values
         ('00000000-0000-0000-0000-000000000511', 'PENDING', 'APPROVED', '$user_erased', now()),
         ('00000000-0000-0000-0000-000000000512', 'PENDING', 'APPROVED', '$user_kept', now())" >/dev/null
  sql "insert into event (id, community_id, type, title, event_date, start_time, end_time, room_id, booking_request_id, created_by, created_at) values
         ('00000000-0000-0000-0000-000000000521', '$community_1', 'WORD', 'Evento ficticio', current_date + 10, '18:00', '19:00', '$room', '00000000-0000-0000-0000-000000000511', '$user_erased', now()),
         ('00000000-0000-0000-0000-000000000522', '$community_1', 'WORD', 'Evento ficticio', current_date + 11, '18:00', '19:00', '$room', '00000000-0000-0000-0000-000000000512', '$user_kept', now())" >/dev/null
  seed_eucharist_and_hotel
}

seed_eucharist_and_hotel() {
  sql "insert into event (id, community_id, type, title, event_date, created_by, created_at) values
         ('$eucharist_event', '$community_1', 'EUCHARIST', 'Eucaristía ficticia', current_date + 12, '$user_erased', now())" >/dev/null
  sql "insert into event_participant (event_id, community_id) values
         ('$eucharist_event', '$community_1'), ('$eucharist_event', '$community_2')" >/dev/null
  sql "insert into venue (id, kind, name, active, version, created_at) values
         ('$hotel_venue', 'HOTEL', 'Hotel ficticio', true, 0, now())" >/dev/null
  sql "insert into venue_booking (id, venue_id, community_id, event_id, first_date, last_date, status, version, created_at) values
         ('$hotel_booking', '$hotel_venue', '$community_1', '$hotel_event', current_date + 20, current_date + 21, 'CONFIRMED', 0, now())" >/dev/null
  sql "insert into event (id, community_id, type, title, event_date, end_date, venue_id, venue_kind, venue_booking_id, created_by, created_at) values
         ('$hotel_event', '$community_1', 'CONVIVENCE', 'Convivencia ficticia', current_date + 20, current_date + 21, '$hotel_venue', 'HOTEL', '$hotel_booking', '$user_erased', now())" >/dev/null
}

seed_news() {
  sql "insert into news (id, author_community_id, title, body, published_at, edited_at, version) values
         ('$community_news', '$community_1', 'Noticia ficticia de comunidad', 'Cuerpo ficticio de comunidad', now() - interval '2 days', now() - interval '1 day', 1),
         ('$parish_news', null, 'Noticia ficticia de parroquia', 'Cuerpo ficticio de parroquia', now() - interval '3 days', null, 0)" >/dev/null
}

erase_after_backup() {
  sql "update community set responsible_member_id = null where id = '$community_1'" >/dev/null
  sql "delete from community_member where id in ('$member_deleted', '$member_responsible')" >/dev/null
  sql "update community_member set mobile = null where id = '$member_withdrawn'" >/dev/null
  sql "update community_member set user_id = null where id = '$member_linked'" >/dev/null
  sql "delete from identity_user where id = '$user_erased'" >/dev/null
  sql "insert into identity_erasure (id, user_id, erased_at) values
         ('00000000-0000-0000-0000-000000000a01', '$user_erased', now())" >/dev/null
  sql "insert into community_erasure (id, member_id, field, erased_at) values
         ('00000000-0000-0000-0000-000000000b01', '$member_deleted', null, now()),
         ('00000000-0000-0000-0000-000000000b02', '$member_withdrawn', 'MOBILE', now()),
         ('00000000-0000-0000-0000-000000000b03', '$member_responsible', null, now())" >/dev/null
}

first_snapshot() {
  restic_run snapshots --json 2>/dev/null | grep -o '"short_id":"[^"]*"' | head -n 1 | sed 's/.*:"\(.*\)"/\1/'
}

member_exists() {
  [ "$(restored "select count(*) from community_member where id = '$2'" "$1")" = "1" ]
}

database_exists() {
  [ "$(sql "select count(*) from pg_database where datname = '$1'" postgres)" = "1" ]
}

report_lists_ids_and_actions() {
  grep -q "usuario $user_erased: borrado" "$report" \
    && grep -q "usuario $user_erased: referencias anonimizadas: 5" "$report" \
    && grep -q "hermano $member_deleted: borrado" "$report" \
    && grep -q "hermano $member_withdrawn campo MOBILE: vaciado" "$report" \
    && grep -q "hermano $member_responsible: anonimizado" "$report" \
    && grep -q 'supresiones aplicadas: 4' "$report"
}

report_has_no_names() {
  ! grep -qiE 'zenobia|hermenegilda|anselmo|casimira|eufrasio|telesforo|quirógrafo|valdemoro|piedrahita|villamayor|example\.test|60000010' "$report"
}

restored_database_has_the_erasures() {
  local db="$1"
  ! member_exists "$db" "$member_deleted" \
    && [ "$(restored "select count(*) from community_contact_consent where member_id = '$member_deleted'" "$db")" = "0" ] \
    && [ "$(restored "select coalesce(mobile, 'null') || '/' || email from community_member where id = '$member_withdrawn'" "$db")" = "null/hermenegilda.v@example.test" ] \
    && [ "$(restored "select given_name || '/' || coalesce(surnames, 'null') || '/' || coalesce(mobile, 'null') || '/' || coalesce(landline, 'null') || '/' || coalesce(email, 'null') from community_member where id = '$member_responsible'" "$db")" = "Suprimido/null/null/null/null" ] \
    && [ "$(restored "select count(*) from identity_user where id = '$user_erased'" "$db")" = "0" ] \
    && [ "$(restored "select count(*) from identity_user where id = '$user_kept'" "$db")" = "1" ] \
    && [ "$(restored "select coalesce(user_id::text, 'null') from community_member where id = '$member_linked'" "$db")" = "null" ] \
    && [ "$(restored "select given_name from community_member where id = '$member_old_erasure'" "$db")" = "Eufrasio" ] \
    && [ "$(restored "select given_name from community_member where id = '$member_untouched'" "$db")" = "Telesforo" ]
}

restored_database_clears_marriages_and_used_draws() {
  local db="$1"
  [ "$(restored "select count(*) from groups_used_draw_member where member_id in ('$member_deleted', '$member_responsible')" "$db")" = "0" ] \
    && [ "$(restored "select count(*) from community_member where spouse_id in ('$member_deleted', '$member_responsible') or id in ('$member_deleted', '$member_responsible') and spouse_id is not null" "$db")" = "0" ] \
    && [ "$(restored "select coalesce(spouse_id::text, 'null') from community_member where id = '$member_spouse_of_responsible'" "$db")" = "null" ] \
    && [ "$(restored "select coalesce(spouse_id::text, 'null') from community_member where id = '$member_spouse_of_deleted'" "$db")" = "null" ] \
    && [ "$(restored "select spouse_id from community_member where id = '$member_married_kept'" "$db")" = "$member_spouse_of_kept" ] \
    && [ "$(restored "select spouse_id from community_member where id = '$member_spouse_of_kept'" "$db")" = "$member_married_kept" ] \
    && [ "$(restored "select count(*) from groups_used_draw_member where member_id in ('$member_spouse_of_deleted', '$member_spouse_of_responsible', '$member_married_kept')" "$db")" = "6" ] \
    && [ "$(restored "select string_agg(id::text, ',' order by id) from groups_used_draw" "$db")" = "$draw_one,$draw_two" ]
}

legacy_backup_restores_with_the_usual_erasures() {
  sql "drop database neocatecumenal with (force)" postgres >/dev/null \
    && sql "create database neocatecumenal" postgres >/dev/null \
    && load_schema_until 8 \
    && sql "insert into identity_community (id, number, active) values ('$community_1', 1, true)" >/dev/null \
    && sql "insert into community (id, number, status, version) values ('$community_1', 1, 'ACTIVE', 0)" >/dev/null \
    && sql "insert into community_member (id, community_id, given_name, version) values ('$legacy_member', '$community_1', 'Ceferino', 0)" >/dev/null \
    && run_backup \
    && sql "delete from community_member where id = '$legacy_member'" >/dev/null \
    && sql "insert into community_erasure (id, member_id, field, erased_at) values ('$legacy_erasure', '$legacy_member', null, now())" >/dev/null \
    && run_restore latest neocat_restore_legacy \
    && grep -q "hermano $legacy_member: borrado" "$report" \
    && grep -q 'supresiones aplicadas: 1' "$report" \
    && ! member_exists neocat_restore_legacy "$legacy_member"
}

restored_database_anonymizes_spaces_and_agenda() {
  local db="$1"
  [ "$(restored "select coalesce(requested_by::text, 'null') from booking_request where id = '00000000-0000-0000-0000-000000000511'" "$db")" = "null" ] \
    && [ "$(restored "select coalesce(changed_by::text, 'null') from booking_status_change where booking_request_id = '00000000-0000-0000-0000-000000000511'" "$db")" = "null" ] \
    && [ "$(restored "select coalesce(created_by::text, 'null') from event where id = '00000000-0000-0000-0000-000000000521'" "$db")" = "null" ] \
    && [ "$(restored "select requested_by from booking_request where id = '00000000-0000-0000-0000-000000000512'" "$db")" = "$user_kept" ] \
    && [ "$(restored "select changed_by from booking_status_change where booking_request_id = '00000000-0000-0000-0000-000000000512'" "$db")" = "$user_kept" ] \
    && [ "$(restored "select created_by from event where id = '00000000-0000-0000-0000-000000000522'" "$db")" = "$user_kept" ]
}

restored_database_keeps_eucharist_and_hotel_booking() {
  local db="$1"
  [ "$(restored "select count(*) from event where id in ('$eucharist_event', '$hotel_event')" "$db")" = "2" ] \
    && [ "$(restored "select count(*) from event_participant where event_id = '$eucharist_event'" "$db")" = "2" ] \
    && [ "$(restored "select count(*) from venue where id = '$hotel_venue'" "$db")" = "1" ] \
    && [ "$(restored "select count(*) from venue_booking where id = '$hotel_booking' and event_id = '$hotel_event'" "$db")" = "1" ] \
    && [ "$(restored "select count(*) from event where id in ('$eucharist_event', '$hotel_event') and created_by is not null" "$db")" = "0" ]
}

erasures_script_needs_no_change_for_the_new_tables() {
  ! grep -qE 'venue|event_participant' "$deploy/sql/apply-erasures.sql"
}

restored_database_keeps_the_news() {
  local db="$1"
  [ "$(restored "select count(*) from news" "$db")" = "2" ] \
    && [ "$(restored "select count(*) from news where id = '$community_news' and author_community_id = '$community_1' and version = 1 and edited_at is not null" "$db")" = "1" ] \
    && [ "$(restored "select count(*) from news where id = '$parish_news' and author_community_id is null and version = 0 and edited_at is null" "$db")" = "1" ]
}

erasures_script_does_not_touch_the_news() {
  ! grep -qE '\bnews\b' "$deploy/sql/apply-erasures.sql"
}

restored_database_has_no_sessions() {
  [ "$(restored "select count(*) from identity_session" "$1")" = "0" ]
}

restored_database_keeps_the_applied_rows() {
  [ "$(restored "select count(*) from identity_erasure where id = '00000000-0000-0000-0000-000000000a01'" "$1")" = "1" ] \
    && [ "$(restored "select count(*) from community_erasure" "$1")" = "4" ]
}

restore_from_production_source() {
  local before after
  before="$(production_fingerprint)"
  run_restore "$snapshot_one" neocat_restore_one || return 1
  after="$(production_fingerprint)"
  [ "$before" = "$after" ] && grep -q 'fuente de supresiones: producción' "$report"
}

restore_reports_elapsed_time() {
  grep -qE '^tiempo de restauración: [0-9]+ s$' "$report"
}

refuses_a_database_with_data() {
  ! run_restore "$snapshot_one" neocat_restore_one \
    && ! run_restore latest neocatecumenal \
    && [ "$(sql "select count(*) from community_member where id = '$member_deleted'")" = "0" ]
}

rejects_invalid_database_names() {
  ! run_restore latest 'x"; drop database neocatecumenal; --' && database_exists neocatecumenal
}

refuses_an_unmounted_partition() {
  ! NEOCAT_BACKUP_REQUIRE_MOUNT=true run_restore latest neocat_restore_unmounted \
    && ! database_exists neocat_restore_unmounted
}

fails_for_an_unknown_snapshot() {
  ! run_restore ffffffff neocat_restore_unknown && ! database_exists neocat_restore_unknown
}

restore_from_latest_snapshot_source() {
  run_backup || return 1
  sql "drop database neocatecumenal with (force)" postgres >/dev/null || return 1
  run_restore "$snapshot_one" neocat_restore_two && grep -q 'fuente de supresiones: copia más reciente' "$report"
}

recovery_into_the_empty_production_database() {
  run_restore latest neocatecumenal && database_exists neocatecumenal \
    && ! member_exists neocatecumenal "$member_deleted" \
    && ! member_exists neocatecumenal "$member_responsible" \
    && member_exists neocatecumenal "$member_untouched" \
    && [ "$(restored "select count(*) from community_member where id = '$member_withdrawn' and mobile is null" neocatecumenal)" = "1" ] \
    && [ "$(restored "select count(*) from identity_user where id = '$user_erased'" neocatecumenal)" = "0" ] \
    && restored_database_has_no_sessions neocatecumenal
}

no_temporary_database_is_left() {
  [ "$(sql "select count(*) from pg_database where datname like '%source%'" postgres)" = "0" ]
}

restore_never_prints_secrets() {
  ! grep -qF -e "$restic_secret" -e "$database_password" "$report" "$output"
}

apply_sql_and_restore_have_no_comments() {
  ! grep -nE '^\s*#[^!]' "$restore" \
    && ! grep -nE '^\s*--(\s|$)' "$deploy/sql/apply-erasures.sql"
}

if [ ! -x "$restore" ] || [ ! -f "$deploy/sql/apply-erasures.sql" ]; then
  echo "FALLO: faltan deploy/bin/neocat-restore o deploy/sql/apply-erasures.sql"
  exit 1
fi

start_ping_stub
use_repository restore
write_backup_env
check "el stack de PostgreSQL arranca sano" start_postgres
check "el esquema real de las migraciones se carga" load_schema
check "los datos sintéticos se cargan" seed_database
check "la copia previa a las supresiones termina bien" run_backup
snapshot_one="$(first_snapshot)"
check "la copia previa tiene instantánea" test -n "$snapshot_one"
check "las supresiones posteriores se registran en producción" erase_after_backup

check "restaurar usa la base de producción como fuente y no la modifica" restore_from_production_source
check "el informe lista ids y acciones" report_lists_ids_and_actions
check "el informe nunca muestra nombres ni contacto" report_has_no_names
check "la base restaurada reaplica usuario, hermano con cascada, campo de contacto y anonimización" restored_database_has_the_erasures neocat_restore_one
check "la base restaurada anonimiza creador de evento, solicitante y autor de cambios de reserva" restored_database_anonymizes_spaces_and_agenda neocat_restore_one
check "la base restaurada conserva la Eucaristía con participantes, el hotel y su reserva, con el creador anonimizado" restored_database_keeps_eucharist_and_hotel_booking neocat_restore_one
check "apply-erasures.sql no necesita cambios para las tablas nuevas de agenda y salones" erasures_script_needs_no_change_for_the_new_tables
check "la base restaurada conserva la noticia de comunidad y la de parroquia con sus fechas y versión" restored_database_keeps_the_news neocat_restore_one
check "apply-erasures.sql no menciona las noticias" erasures_script_does_not_touch_the_news
check "las filas anteriores a la copia no se reaplican" member_exists neocat_restore_one "$member_old_erasure"
check "identity_session queda vacía en la base restaurada" restored_database_has_no_sessions neocat_restore_one
check "las filas aplicadas se copian a la base restaurada" restored_database_keeps_the_applied_rows neocat_restore_one
check "el informe indica el tiempo de restauración" restore_reports_elapsed_time
check "una base de destino con datos se rechaza" refuses_a_database_with_data
check "un nombre de base inválido se rechaza sin tocar producción" rejects_invalid_database_names
check "con la partición sin montar se rechaza sin crear la base" refuses_an_unmounted_partition
check "una instantánea desconocida falla sin crear la base" fails_for_an_unknown_snapshot
check "sin producción, la fuente es la copia más reciente" restore_from_latest_snapshot_source
check "la restauración desde la copia más reciente reaplica las mismas supresiones" restored_database_has_the_erasures neocat_restore_two
check "la base restaurada quita matrimonio y rastro de repartos del hermano borrado y del anonimizado" restored_database_clears_marriages_and_used_draws neocat_restore_one
check "la restauración desde la copia más reciente quita matrimonio y rastro de repartos" restored_database_clears_marriages_and_used_draws neocat_restore_two
check "la restauración desde la copia más reciente anonimiza agenda y salones" restored_database_anonymizes_spaces_and_agenda neocat_restore_two
check "la restauración desde la copia más reciente conserva las noticias" restored_database_keeps_the_news neocat_restore_two
check "la restauración desde la copia más reciente conserva la Eucaristía y la reserva del hotel" restored_database_keeps_eucharist_and_hotel_booking neocat_restore_two
check "con el volumen de datos vacío, restaurar latest en la base de producción la deja en servicio" recovery_into_the_empty_production_database
check "una copia anterior a V9 se restaura sin error y reaplica las supresiones de siempre" legacy_backup_restores_with_the_usual_erasures
check "no quedan bases temporales" no_temporary_database_is_left
check "la salida nunca muestra secretos" restore_never_prints_secrets
check "neocat-restore y apply-erasures.sql no llevan comentarios" apply_sql_and_restore_have_no_comments

finish
