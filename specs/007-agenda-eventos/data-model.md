# Data Model: Agenda de eventos

**Feature**: `007-agenda-eventos` | **Fecha**: 2026-12-02 | **Plan**: [plan.md](./plan.md) | **Research**: [research.md](./research.md)

Amplía los módulos `agenda` y `spaces` de la 001. Nombres de dominio en inglés; entre paréntesis, el término del
glosario. Zona horaria `Europe/Madrid`; `now` lo pasa el servicio desde el `Clock`.

## Módulo `agenda`

### Value objects nuevos o ampliados (`agenda.domain`, Java puro)

| Tipo | Campos | Reglas |
|---|---|---|
| `EventType` | `WORD`, `CONVIVENCE`, `EUCHARIST`, `PASSAGE` | inmutable tras el alta |
| `EventTitle` | `String value` | 1..120, recortado (sin cambios) |
| `WordTitle` | — | regla de Palabra: `EventTitle` igual a «palabra» o «penitencial», sin distinguir mayúsculas (`TITLE_NOT_ALLOWED`) |
| `Readings` (lecturas) | `String value` | 1..1000, recortado |
| `ConvivenceBody` (cuerpo) | `String value` | 1..2000, recortado |
| `Price` (precio) | `BigDecimal euros` | `>= 0`, escala ≤ 2, ≤ 99 999,99 (`PRICE_INVALID`) |
| `EventSchedule` | sellado: `SingleDay(LocalDate date, TimeSlot slot)` \| `FullDays(LocalDate startDate, LocalDate endDate)` | `start()` y `end()` efectivos (R2); `FullDays`: `endDate > startDate` |
| `EventPlace` | sellado: `NoPlace` \| `RoomPlace(RoomId)` \| `VenuePlace(VenueId, VenueKind)` | |
| `VenueKind` | `HOTEL`, `RESTAURANT` | espejo del de `spaces`, propio de `agenda` |
| `EventContent` | sellado: `EucharistContent(Set<CommunityId> participants, CommunityId holder)` \| `WordContent(Readings readings, SeriesId seriesId?)` \| `ConvivenceContent(ConvivenceBody body?, Price price?)` \| `PassageContent` | cuerpo y precio nulos solo vía `restore` (FR-020) |
| `SeriesId`, `VenueId`, `VenueBookingId`, `BookingId` | `UUID value` | ids opacos |
| `EventBookingRef` | sellado: `RoomBookingRef(BookingRequestId, Optional<BookingId> occurrence)` \| `VenueBookingRef(VenueBookingId)` | referencia a la reserva en `spaces` |
| `EventBookingStatus` | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`, `CONFIRMED` | `CONFIRMED` solo en hoteles y restaurantes |
| `EditScope` | `OCCURRENCE`, `SERIES` | solo aplica a Palabras con serie |

### Reglas por tipo (`EventTypeRules`, sellada)

| Tipo | Día (`schedule`) | Comunidades | Lugar | Contenido |
|---|---|---|---|---|
| `EUCHARIST` | `SingleDay` en sábado | ≥ 1 participante; moderador creador: la suya incluida; `holder` ∈ participantes | opcional: salón, hotel o restaurante | — |
| `WORD` | `SingleDay` de lunes a viernes | 1 | salón obligatorio | `WordTitle`, `Readings` obligatorias |
| `CONVIVENCE` | `SingleDay` en domingo o `FullDays` sábado → domingo siguiente | 1 | un día: opcional (salón, hotel o restaurante); fin de semana: hotel o restaurante obligatorio, salón no | `ConvivenceBody` y `Price` obligatorios; ≤ 1 por comunidad y mes de inicio (R9) |
| `PASSAGE` | `FullDays` de viernes o sábado → domingo siguiente | 1 | hotel obligatorio | — |

Errores de validación (`422`, campo y código): `DAY_NOT_ALLOWED` (`date`/`startDate`/`endDate`), `TITLE_NOT_ALLOWED`,
`REQUIRED`, `TOO_LONG`, `PRICE_INVALID`, `PLACE_REQUIRED`, `PLACE_NOT_ALLOWED`, `PARTICIPANTS_REQUIRED`,
`OWN_COMMUNITY_REQUIRED`, `HOLDER_NOT_PARTICIPANT`, `FIELD_NOT_ALLOWED` (dato de otro tipo, p. ej. lecturas en un
Paso), `START_NOT_IN_FUTURE`, `END_NOT_AFTER_START`, `RECURRENCE_UNTIL_BEFORE_DATE`, `RECURRENCE_TOO_LONG`,
`RECURRENCE_NOT_ALLOWED` (serie en un tipo que no es Palabra), `COMMUNITY_REQUIRED`, `COMMUNITY_NOT_FOUND`,
`COMMUNITY_DEACTIVATED`.

### Agregado `Event` (evento)

| Campo | Tipo | Notas |
|---|---|---|
| `id` | `EventId` | generado en `agenda` antes de reservar |
| `type` | `EventType` | inmutable |
| `communityId` | `CommunityId` | propietaria; en Eucaristía, la titular (R7, R8) |
| `title` | `EventTitle` | |
| `schedule` | `EventSchedule` | |
| `place` | `EventPlace` | |
| `content` | `EventContent` | coherente con `type` |
| `booking` | `EventBookingRef?` | nula si no hay lugar |
| `createdBy` | `UserId?` | nulo tras anonimizar (FR-017) |
| `createdAt` | `Instant` | |
| `version` | `long` | bloqueo optimista (R11) |

Comportamiento:

| Método | Quién | Reglas |
|---|---|---|
| `Event.create(id, actor, actingCommunity, type, title, schedule, place, content, booking?, now, at)` | moderador o administrador | `EventPolicy.requireCanCreate`; `EventTypeRules.of(type).validate(...)`; inicio efectivo > `now` |
| `edit(actor, changes, now)` | ver `EventPolicy.requireCanManage` | evento no empezado (`EVENT_ALREADY_STARTED`); valida el estado final completo con las reglas vigentes (FR-020); devuelve `EditOutcome` (`TextsOnly` \| `Rescheduled(newPlacement)` \| `HolderChanged(newHolder)`, con cualquier lugar y aunque la reserva esté rechazada o cancelada) para que el servicio sepa si toca la reserva |
| `editTexts(actor, title, readings, now)` | igual | para `scope=SERIES` sobre ocurrencias futuras |
| `requireDeletableBy(actor)` | igual | borrar se permite también empezado (Edge Cases) |
| `attach(EventBookingRef)` / `detachBooking()` | servicio | tras reservar o al quedarse sin lugar |
| `isSeriesOccurrence()` | — | `WordContent.seriesId` presente; cambiar fecha, franja o salón → `SERIES_SCHEDULE_LOCKED` |

`EucharistContent`:

- `withParticipants(actor, newSet, numbersById)`: moderador no quita la suya (`OWN_COMMUNITY_REQUIRED`); el
  administrador sí; nunca vacío (`PARTICIPANTS_REQUIRED`).
- Si `holder ∉ newSet`: `holder = nextHolder(numbersById)`, la de menor número de comunidad (R7).
- Alta con salón por administrador: `holder` = el elegido o, por defecto, la comunidad con la que opera, que debe
  participar (`HOLDER_NOT_PARTICIPANT`). Alta por moderador: `holder` = su comunidad. Sin salón: la regla de R7.

### Política (`EventPolicy`)

| Acción | Registrado | Moderador | Administrador |
|---|---|---|---|
| Listar próximos | su comunidad | su comunidad | la elegida (`COMMUNITY_REQUIRED` si falta) |
| Ver detalle | titular o participante = la suya; si no, `404` | igual | cualquiera |
| Crear | `403` | su comunidad (Eucaristía: incluida entre participantes) | la elegida |
| Editar o borrar | `403` | propietaria = la suya, o Eucaristía en que participa (FR-014) | cualquiera |

### Casos de uso (`agenda.application.port.in`)

`CreateEvent` (amplía), `CreateWordSeries`, `GetEvent` (amplía), `ListUpcomingEvents`, `EditEvent`, `EditSeriesTexts`,
`DeleteEvent` (`scope`), `AnonymizeCreator` y `PurgeExpiredEvents` (fin efectivo + 1 año).

Puertos `out`:

- `EventRepository`: `save` (con `version`), `saveAll`, `findById`, `findFutureInSeries(seriesId, now)`,
  `findUpcoming(communityId, now, page, size)`, `existsConvivenceInMonth(communityId, YearMonth, excludedId?)`,
  `existsByCommunityOrParticipant(communityId)`, `delete`, `deleteAll`, `anonymize`, `deleteEndedBefore(date)`.
- `CommunityDirectory` (sustituye a `CommunityLock`): `lockForShare(id)`, `find(id) → Optional<CommunityInfo(number,
  active)>` sobre `IdentityApi.community` y `lockCommunityForShare`.
- `ConvivenceCalendarLock`: `lock(communityId, YearMonth)` (`pg_advisory_xact_lock`, R9).
- `EventBookings` no hace falta: `SpacesApi` es la API pública del otro módulo y se usa directamente desde `application`,
  como hoy.

### Servicios: flujo de reserva (todo en una transacción, R5)

| Caso | Llamada a `SpacesApi` | Resultado no feliz |
|---|---|---|
| Alta con salón | `requestForEvent` | `Occupied` → `RoomOccupied(conflicts)` `409`; `RoomUnavailable` → `404`/`409 ROOM_INACTIVE` |
| Alta de serie | `requestSeriesForEvents` | igual, con todas las fechas en conflicto |
| Alta con hotel o restaurante | `bookVenueForEvent` | `VenueOccupied(dates)` → `409 VENUE_OCCUPIED`; `VenueUnavailable` → `404`/`409 VENUE_INACTIVE` |
| Edición con `Rescheduled` | `replaceEventBooking(current?, next?)` (alta, cambio de lugar, cambio de tipo de lugar o quitar lugar) | igual; no cambia nada |
| Edición con `HolderChanged` (salón, hotel o restaurante) | `transferEventBooking(ref, holder)`, sea cual sea el estado de la reserva | — |
| Borrar | `cancelEventBooking(ref, actor)` (no empezada) | ya empezada: se conserva |
| Borrar serie | `cancelEventSeriesBooking(ref, actor)` | conserva lo empezado |
| Detalle y listado | `eventBookings(refs)` en lote | reserva purgada → evento sin estado de reserva |

## Módulo `spaces`

### Agregado `Venue` (hotel o restaurante, «Lugar»)

| Campo | Tipo | Notas |
|---|---|---|
| `id` | `VenueId` | |
| `kind` | `VenueKind` | `HOTEL`, `RESTAURANT`; inmutable |
| `name` | `VenueName` | 1..80, recortado; único entre activos del mismo tipo, sin distinguir mayúsculas |
| `active` | `boolean` | baja lógica y definitiva |

Métodos espejo de `Room`: `create(actor, kind, name)`, `rename(actor, name)`, `deactivate(actor,
activeFutureBookings)` → `VenueHasActiveBookings(count)` (FR-021). Solo administrador: se reutiliza `RoomPolicy.requireAdministrator`
tal cual, sin renombrarla (su única regla es «solo administrador» y renombrar tocaría código de la 001 sin ganancia).

### Agregado `VenueBooking` (reserva por días completos)

| Campo | Tipo | Notas |
|---|---|---|
| `id` | `VenueBookingId` | |
| `venueId` | `VenueId` | |
| `communityId` | `CommunityId` | titular; transferible |
| `eventId` | `EventId` | siempre de un evento |
| `startsAt` | `LocalDateTime` | inicio real del evento; columna `starts_at` (V13), nullable: sin valor equivale a 00:00 de `firstDate` |
| `firstDate`, `lastDate` | `LocalDate` | `firstDate` deriva de `startsAt`; `lastDate >= firstDate`; un día si son iguales |
| `status` | `VenueBookingStatus` | `CONFIRMED`, `CANCELLED` |

| Método | Desde | Hacia | Reglas |
|---|---|---|---|
| `VenueBooking.confirm(venue, community, eventId, startsAt, last, now)` | — | `CONFIRMED` | `venue` activo; `startsAt > now` |
| `cancel(now)` | `CONFIRMED` | `CANCELLED` | solo si no ha empezado; si no, `BookingAlreadyStarted` |
| `transferTo(community)` | cualquiera | el mismo | también `CANCELLED`: la titular siempre es participante (FR-003) |

`overlaps(other)`: comparten algún día. Sin historial de estados ni usuario (R15).

### Cambios en `BookingRequest` y `Booking`

- `Booking` gana `EventId? eventId` (ocurrencias de una serie de Palabras).
- `BookingRequest.forEventSeries(requestedBy, community, roomId, occurrences[(eventId, date)], slot, reason,
  recurrence, now, at)`.
- `BookingRequest.transferTo(CommunityId)`: en cualquier estado (`PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`), para que
  la titular de cualquier reserva de una Eucaristía, activa o no, sea siempre participante (FR-003, FR-014); no cambia
  el estado ni añade `StatusChange`.
- `cancel` y `cancelBooking` ganan una variante sin `Actor` de política (`cancelOnBehalfOfEvent(changedBy, now, at)`)
  usada solo por `SpacesApi`; los endpoints REST siguen con `BookingPolicy` (001 FR-007).
- `findConflicts` acepta un `EventId` excluido (ya cancelado en la misma transacción; la exclusión es defensiva).

### API pública del módulo

Ver [contracts/spaces-api.md](./contracts/spaces-api.md).

### Puertos nuevos (`spaces.application.port`)

- `in`: `CreateVenue`, `RenameVenue`, `DeactivateVenue`, `ListVenues`, `BookVenueForEvent`, `ReplaceEventBooking`,
  `CancelEventBooking`, `TransferEventBooking`, `GetEventBookings`, `PurgeExpiredVenueBookings`.
- `out`: `VenueRepository` (`findByIdForShare`, `findByIdForUpdate`, `existsActiveByKindAndName`, `findAllActive`,
  `save`), `VenueBookingRepository` (`save` con traducción de `23P01`, `findById`, `findActiveByEventId`,
  `findConflicts(venueId, first, last, excludedEventId?)`, `existsByCommunity`, `deleteWithLastDateBefore`),
  `VenueBookingCounter` (`activeFutureBookings(venueId, today)`).

## Persistencia

### `V11__spaces_venues.sql` (módulo `spaces`)

```text
venue
  id          uuid        PK
  kind        varchar(16) not null check in (HOTEL, RESTAURANT)
  name        varchar(80) not null
  active      boolean     not null default true
  version     bigint      not null
  created_at  timestamptz not null
  índice único parcial: (kind, lower(name)) WHERE active

venue_booking
  id           uuid        PK
  venue_id     uuid        not null FK venue(id)
  community_id uuid        not null
  event_id     uuid        not null
  first_date   date        not null
  last_date    date        not null, check (last_date >= first_date)
  status       varchar(16) not null check in (CONFIRMED, CANCELLED)
  period       daterange   generated always as (daterange(first_date, last_date, '[]')) stored
  version      bigint      not null
  created_at   timestamptz not null
  restricción: EXCLUDE USING gist (venue_id WITH =, period WITH &&) WHERE (status = 'CONFIRMED')
  índices: único parcial (event_id) WHERE status = 'CONFIRMED'; (community_id); (last_date)

booking
  + event_id  uuid null
  índice único parcial: (event_id) WHERE event_id IS NOT NULL AND status IN ('PENDING','APPROVED')

booking_request
  - restricción booking_request_event_id_key (UNIQUE event_id)
  + índice único parcial: (event_id) WHERE event_id IS NOT NULL AND status IN ('PENDING','APPROVED')
```

### `V12__agenda_event_types.sql` (módulo `agenda`)

```text
event
  type               check ampliado: (WORD, CONVIVENCE, EUCHARIST, PASSAGE)
  room_id            drop not null
  booking_request_id drop not null; se quita UNIQUE (series) y queda índice simple
  start_time         drop not null
  end_time           drop not null   (check end_time > start_time se mantiene; con nulos pasa)
  + end_date         date          null   (días completos)
  + venue_id         uuid          null
  + venue_kind       varchar(16)   null check in (HOTEL, RESTAURANT)
  + venue_booking_id uuid          null
  + booking_id       uuid          null   (ocurrencia de serie)
  + series_id        uuid          null
  + readings         varchar(1000) null
  + body             varchar(2000) null
  + price            numeric(7,2)  null check (price >= 0)
  + version          bigint        not null default 0
  checks estructurales: not (room_id is not null and venue_id is not null);
                        (start_time is null) = (end_time is null);
                        end_date is null or end_date > event_date
  índices: (community_id, event_date); (series_id); (venue_booking_id)

event_participant
  event_id     uuid not null FK event(id) ON DELETE CASCADE
  community_id uuid not null
  PK (event_id, community_id)
  índice: (community_id)
```

- Sin `CHECK` de reglas de negocio por tipo: las filas heredadas no las cumplen (FR-020, R12).
- Sin FK entre módulos ni hacia `identity`: solo ids.
- Purga: `event` con `coalesce(end_date, event_date) < hoy - 1 año` (`event_participant` cae en cascada);
  `venue_booking` con `last_date < hoy - 1 año`.

### Justificación de campos (principio VIII)

| Campo | Por qué | Dato personal |
|---|---|---|
| `readings`, `body`, `title` | FR-004, FR-005, FR-002 | no previsto; aviso en pantalla (FR-016), nunca en logs |
| `price` | FR-005, informativo | no |
| `event_participant.community_id` | FR-003, FR-011 | no |
| `venue_booking.community_id`, `event_id` | titularidad y vínculo (FR-008, FR-013) | no |
| `event.created_by` | ya existente; anonimizable (FR-017) | id opaco |

No se añade ninguna columna con usuarios: `apply-erasures.sql` no cambia (regla 13, ver plan).

## Transiciones

```text
Event:         (alta) → futuro ─edit (no empezado)→ futuro
                        futuro|empezado ─delete→ (borrado)
               evento de serie: fecha, franja o salón bloqueados

VenueBooking:  (alta) → CONFIRMED ─cancel (no empezada)→ CANCELLED
                        CONFIRMED|CANCELLED ─transferTo→ mismo estado (titular nueva)

Venue:         (alta) → activo ─rename→ activo
               activo ─deactivate (sin CONFIRMED futuras)→ dado de baja (definitivo)

BookingRequest (001 + 007):
               cualquier estado ─transferTo→ mismo estado (titular nueva)
               PENDING|APPROVED ─cancelOnBehalfOfEvent→ CANCELLED (lo no empezado)
```
