# Tasks: Agenda de eventos

**Input**: Design documents from `/specs/007-agenda-eventos/`

**Prerequisites**: plan.md, spec.md, research.md (R1-R17), data-model.md, contracts/agenda-events.openapi.yaml, contracts/spaces-api.md, quickstart.md, `.specify/memory/constitution.md`

**Tests**: obligatorios (constitución IV, regla 3 del proyecto): cada regla de negocio nace de un test que falla. Dentro de cada historia el orden es capa a capa: dominio, aplicación, adaptadores (MockMvc y Testcontainers), contrato/IT, cliente; en cada capa el test va antes que su implementación y debe verse fallar. Los escenarios siguen quickstart.md § 2; cada FR-001 a FR-021 y SC-001 a SC-006 tiene al menos una tarea de test o de comprobación manual.

**Organization**: tareas agrupadas por historia de usuario (US1-US6). Cero comentarios en código y configuración. Migraciones `V11` y `V12` compatibles con el backend anterior (regla 11), contrato que rompe y se acompaña de `MINIMUM_APP_VERSION` 1.1.0 (regla 12, R13), supresiones y restauración (regla 13). `agenda → spaces` solo por la raíz exportada (`SpacesApi`); `spaces` no conoce `agenda`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede ejecutar en paralelo (ficheros distintos, sin dependencias con tareas sin cerrar)
- **[Story]**: US1 a US6
- **Manual**: tarea que no puede cerrar el asistente en local (persona, dispositivo o lectura humana); se deja sin marcar hasta hacerla
- Las citas `data-model.md Entidad.campo` indican el campo restringido que la tarea implementa o valida

## Path Conventions

- `B/` = `backend/src/main/java/io/github/escumartin/neocatecumenal/` (módulos `B/agenda/` y `B/spaces/`)
- `BT/` = `backend/src/test/java/io/github/escumartin/neocatecumenal/`
- `BR/` = `backend/src/main/resources/`
- `A/` = `app/src/`
- `D/` = `deploy/`
- Contrato: `api/openapi.yaml` (fuente de verdad; borrador en `specs/007-agenda-eventos/contracts/agenda-events.openapi.yaml`)

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: contrato primero y esqueleto de los paquetes nuevos; sin cambios en `backend/pom.xml`

- [X] T001 Fusionar `specs/007-agenda-eventos/contracts/agenda-events.openapi.yaml` en `api/openapi.yaml` según «Regla de fusión del contrato» de plan.md: `servers`, `security` y `securitySchemes` del contrato real; referencias `../../../api/openapi.yaml#/...` a locales; sustituir `paths./api/events.post`, `paths./api/events/{eventId}.get` y los esquemas `EventType`, `CreateEvent` y `Event` (`x-merge.replaces`; único cambio que rompe); añadir `GET /api/events`, `PUT` y `DELETE /api/events/{eventId}`, los paths de `/api/venues`, la etiqueta `venues`, parámetros, respuestas `EventPlaceConflict` y `VenueStateConflict` y esquemas nuevos; añadir `x-merge.problemCodes` y `validationCodes` a `Problem.code` y `ValidationProblem.errors[].code`; eliminar `x-merge`; `info.version` 0.6.0 a 0.7.0; conservar el borrador como referencia; validar con Redocly (`npx --yes @redocly/cli@2.76.0 lint api/openapi.yaml --config api/redocly.yaml`) (Principio V; R13)
- [X] T002 [P] Generar las interfaces del backend con `cd backend && ./mvnw -B generate-sources` sin editar nada generado, y comprobar en `backend/target/generated-sources/openapi` que `EventsApi` contiene `listUpcomingEvents`, `createEvent`, `getEvent`, `updateEvent` y `deleteEvent`, que aparece `VenuesApi` con `listVenues`, `createVenue`, `renameVenue` y `deactivateVenue`, y que los campos obligatorios del contrato llevan `@NotNull`; si falta algo se corrige el contrato de T001, no lo generado
- [X] T003 [P] Regenerar los tipos del cliente en `A/api/schema.d.ts` (`cd app && npm run api:generate` y `npm run api:check`)
- [X] T004 [P] Crear los paquetes nuevos con su `package-info.java` donde el módulo lo use: `B/agenda/infrastructure/out/lock`, `B/spaces/infrastructure/out/persistence` (venues) y los subpaquetes `port` nuevos; `B/agenda/package-info.java` conserva sus `allowedDependencies` (`identity`, `spaces`, `generated`)
- [X] T005 Comprobar, sin cambiar `BT/ModularityTest.java`, que `ApplicationModules.verify()` sigue verde con el esqueleto (`agenda → spaces` solo por la raíz; `spaces` no depende de `agenda`; principio III)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: migraciones `V11` y `V12`, lugares (hoteles y restaurantes) y su reserva por días completos en `spaces`, API pública ampliada de `spaces`, y el agregado `Event` rediseñado con reglas por tipo, política, persistencia y errores en `agenda`. Bloquea todas las historias.

**CRITICAL**: ninguna historia empieza hasta cerrar esta fase.

### Tests (escribir primero, ver fallar)

- [X] T006 [P] Test Testcontainers de `V11` en `BT/spaces/infrastructure/VenueSchemaMigrationIT.java`: `venue.kind` fuera de HOTEL/RESTAURANT rechazado, índice único parcial `(kind, lower(name)) WHERE active`, `venue_booking.last_date < first_date` rechazado, `period` generado, exclusión GiST rechaza dos `CONFIRMED` solapados del mismo lugar y admite una `CANCELLED`, índice único parcial `(event_id) WHERE status='CONFIRMED'`, `booking.event_id` nula por defecto con su índice único parcial, `booking_request_event_id_key` sustituida por índice parcial (varias solicitudes canceladas del mismo evento, una activa), y la lectura y escritura del modelo anterior sigue funcionando (regla 11; data-model.md `venue.kind`, `venue.name`, `venue_booking.first_date`, `venue_booking.last_date`, `venue_booking.status`, `venue_booking.period`, `booking.event_id`)
- [X] T007 [P] Test Testcontainers de `V12` en `BT/agenda/infrastructure/EventTypeMigrationIT.java`: `type` admite los cuatro valores, `room_id`, `booking_request_id`, `start_time` y `end_time` admiten nulos, `(start_time is null) = (end_time is null)`, `end_date > event_date`, `not (room_id and venue_id)`, `venue_kind` y `price >= 0` con sus checks, `version` con `DEFAULT 0`, `event_participant` con PK `(event_id, community_id)` y `ON DELETE CASCADE`, filas heredadas (Convivencia sin cuerpo ni precio, Palabra en sábado) insertables y legibles, sin `CHECK` de reglas por tipo, e inserción con el esquema anterior sigue funcionando (regla 11, R12, R16; data-model.md `event.end_date`, `event.venue_kind`, `event.price`, `event.version`, `event.readings`, `event.body`, `event_participant.event_id`, `event_participant.community_id`)
- [X] T008 [P] Tests de dominio de `Venue` en `BT/spaces/domain/VenueTest.java` y `VenueNameTest.java`: `create` solo administrador (`RoomPolicy.requireAdministrator`), nombre 1..80 recortado y único entre activos del mismo tipo sin distinguir mayúsculas (`VenueNameTaken`), `rename`, `deactivate` bloqueada con reservas activas futuras (`VenueHasActiveBookings(count)`), baja definitiva, tipo inmutable (FR-013, FR-021; data-model.md `Venue.kind`, `Venue.name`, `Venue.active`)
- [X] T009 [P] Tests de dominio de `VenueBooking` en `BT/spaces/domain/VenueBookingTest.java`: `confirm` exige lugar activo y `first 00:00 > now`, nace `CONFIRMED`, `cancel` solo si no ha empezado (`BookingAlreadyStarted`), `transferTo` en `CONFIRMED` y `CANCELLED` sin cambiar el estado, `overlaps` por días compartidos (dentro, fin dentro, envolvente, contiguas sábado-domingo frente a domingo-lunes, mismo día), `lastDate >= firstDate` (FR-013; data-model.md `VenueBooking.firstDate`, `VenueBooking.lastDate`, `VenueBooking.status`)
- [X] T010 [P] Tests de dominio de las ampliaciones de `BookingRequest` y `Booking` en `BT/spaces/domain/BookingRequestEventSeriesTest.java`: `forEventSeries` con ocurrencias `(eventId, date)` y `Booking.eventId`, `transferTo` en `PENDING`, `APPROVED`, `REJECTED` y `CANCELLED` sin añadir `StatusChange`, `cancelOnBehalfOfEvent` sin política de actor y solo lo no empezado (FR-009, FR-010, FR-014; R6; data-model.md `Booking.eventId`)
- [X] T011 [P] Tests de servicios de `spaces` con puertos falsos en `BT/spaces/application/VenueServicesTest.java` y `EventBookingServicesTest.java`: `CreateVenue`, `RenameVenue`, `DeactivateVenue` (recuento de reservas activas futuras), `ListVenues`, `BookVenueForEvent` (`VenueBooked`, `VenueOccupied(dates)`, `VenueUnavailable` `NOT_FOUND`, `INACTIVE` y `KIND_NOT_ALLOWED`), `ReplaceEventBooking` (cancela `current`, crea `next`, alta, cambio de lugar, cambio de tipo de lugar, quitar lugar; conflicto no cambia nada), `TransferEventBooking` en cualquier estado y lugar, `CancelEventBooking` (`CANCELLED`, `ALREADY_STARTED`, `NOT_ACTIVE`), `GetEventBookings` en lote con nombre vigente y motivo de rechazo, `requestSeriesForEvents` todo o nada con todas las fechas en conflicto; logs solo con ids y códigos (FR-008 a FR-010, FR-013, FR-015, FR-021; contracts/spaces-api.md)
- [X] T012 [P] Tests Testcontainers de persistencia y consultas de venues en `BT/spaces/infrastructure/VenuePersistenceIT.java` y `VenueBookingOverlapIT.java`: adaptadores de `VenueRepository` y `VenueBookingRepository` (`findConflicts` con `excludedEventId`, traducción de `23P01` a `VenueOccupied`, `findActiveByEventId`, `existsByCommunity`, `deleteWithLastDateBefore`), `VenueBookingCounter.activeFutureBookings`, y exclusión de días concurrente: dos transacciones sobre el mismo lugar y días solapados dejan una sola reserva (SC-003; FR-013)
- [X] T013 [P] Tests del contexto REST de venues en `BT/spaces/infrastructure/VenuesControllerTest.java` con la cadena real: `GET/POST /api/venues`, `PUT /api/venues/{venueId}`, `POST /api/venues/{venueId}/deactivation` solo administrador (`403` al resto), `409 VENUE_NAME_TAKEN`, `409 VENUE_HAS_ACTIVE_BOOKINGS` con recuento, `404` de lugar inexistente, `422` de nombre vacío o largo, y logs sin nombres de lugar libres de datos personales (FR-013, FR-021)
- [X] T014 [P] Tests de dominio de las reglas por tipo en `BT/agenda/domain/EventTypeRulesTest.java` y `EventScheduleTest.java` con rejilla de los 7 días de la semana × tipo × modalidad: `EUCHARIST` sábado, `WORD` lunes a viernes, `CONVIVENCE` domingo en `SingleDay` o sábado→domingo siguiente en `FullDays`, `PASSAGE` viernes o sábado→domingo siguiente; lugar permitido y exigido por tipo (`PLACE_REQUIRED`, `PLACE_NOT_ALLOWED`); `start()` y `end()` efectivos (días completos desde las 00:00 hasta el final del día de fin); `END_NOT_AFTER_START`; `FIELD_NOT_ALLOWED` para datos de otro tipo (SC-004; FR-002, FR-002b, FR-003 a FR-007; data-model.md `EventSchedule.startDate`, `EventSchedule.endDate`, `EventPlace`, `EventTypeRules`)
- [X] T015 [P] Tests de value objects de contenido en `BT/agenda/domain/EventContentTest.java`: `WordTitle` («palabra» o «penitencial», sin distinguir mayúsculas, `TITLE_NOT_ALLOWED`), `EventTitle` 1..120, `Readings` 1..1000, `ConvivenceBody` 1..2000 (`TOO_LONG`, `REQUIRED`), `Price` (`>= 0`, escala ≤ 2, ≤ 99 999,99; negativo, 3 decimales, 0, 15.00 y 100 000.00; `PRICE_INVALID`), `EucharistContent` con `holder` ∈ participantes, `restore` admite cuerpo y precio nulos solo de filas heredadas (FR-002, FR-004, FR-005, FR-020; data-model.md `Event.title`, `Readings.value`, `ConvivenceBody.value`, `Price.euros`)
- [X] T016 [P] Tests del agregado en `BT/agenda/domain/EventTest.java` (ampliar) y `EventEditTest.java`: `Event.create` con `EventPolicy.requireCanCreate`, inicio efectivo > `now` (`START_NOT_IN_FUTURE`), `edit` valida el estado final completo con las reglas vigentes (FR-020), `EVENT_ALREADY_STARTED`, devuelve `TextsOnly`, `Rescheduled` o `HolderChanged`, el tipo es inmutable, `editTexts`, `requireDeletableBy` permite borrar empezado, `isSeriesOccurrence` y `SERIES_SCHEDULE_LOCKED` al cambiar fecha, franja o salón, fila heredada solo editable cumpliendo todas las reglas (FR-007, FR-015, FR-020; data-model.md `Event.version`, `Event.type`)
- [X] T017 [P] Tests de dominio de la Eucaristía en `BT/agenda/domain/EucharistParticipantsTest.java`: moderador creador la incluye, `PARTICIPANTS_REQUIRED` con ninguna, moderador no quita la suya (`OWN_COMMUNITY_REQUIRED`) pero añade, administrador quita la que sea dejando al menos una, `holder` por defecto y elegido (`HOLDER_NOT_PARTICIPANT`), si `holder ∉ nuevoSet` pasa a la participante de menor número de comunidad (R7), sin salón se aplica la misma regla (FR-003, FR-009, FR-014; data-model.md `EucharistContent.participants`, `EucharistContent.holder`)
- [X] T018 [P] Tests de `EventPolicy` en `BT/agenda/domain/EventPolicyTest.java` (ampliar): matriz de listar, ver, crear, editar y borrar por rol y comunidad (registrado, moderador propietario, moderador participante de Eucaristía, moderador de otra comunidad, administrador); `404` para quien no puede verlo, `403` para quien lo ve y no gestiona, `COMMUNITY_REQUIRED` del administrador sin comunidad elegida, `canManage` calculado (FR-001, FR-011, FR-012, FR-014; R14)
- [X] T019 [P] Test Testcontainers de `EventPersistenceAdapter` en `BT/agenda/infrastructure/EventPersistenceIT.java`: guardado y lectura de los cuatro tipos con sus participantes en `event_participant`, `version` con bloqueo optimista (`CONCURRENT_MODIFICATION`), `findUpcoming` por comunidad titular o participante en orden de inicio efectivo y paginado, `findFutureInSeries`, `existsConvivenceInMonth` con `excludedId`, `existsByCommunityOrParticipant`, `delete`, `deleteAll`, `anonymize`, `deleteEndedBefore` con `coalesce(end_date, event_date)` y cascada de participantes (FR-011, FR-017; R7, R8, R11; data-model.md `event.end_date`, `event.series_id`, `event_participant.community_id`)
- [X] T020 [P] Reglas en `BT/ArchitectureTest.java` y `BT/ModularityTest.java`: dominio de `agenda` y `spaces` sin Spring, JPA, Jackson ni `javax.crypto`; `agenda.domain` no importa `spaces`; `agenda → spaces` solo por tipos de la raíz exportada; `spaces` no importa `agenda`; entidades JPA solo en `infrastructure.out.persistence` (principios I a III)
- [X] T021 [P] Tests de los manejadores de errores en `BT/agenda/infrastructure/AgendaProblemHandlerTest.java` (nuevo) y `BT/spaces/infrastructure/SpacesProblemHandlerTest.java` (ampliar): `EVENT_ALREADY_STARTED`, `CONVIVENCE_MONTH_TAKEN` con `existingEventId`, `SERIES_SCHEDULE_LOCKED`, `VENUE_OCCUPIED` con días, `VENUE_INACTIVE`, `VENUE_NAME_TAKEN`, `VENUE_HAS_ACTIVE_BOOKINGS`, `RoomOccupied` con franjas, `CONCURRENT_MODIFICATION`, códigos de validación `422` con campo y código; los logs solo llevan `code` y `status`, sin título, cuerpo ni lecturas (FR-016)

### Implementation

- [X] T022 [P] `BR/db/migration/V11__spaces_venues.sql` exactamente como en data-model.md (`venue`, `venue_booking` con `period` generado y exclusión GiST con `btree_gist` ya instalada en `V3`, `booking.event_id`, índices únicos parciales, cambio de `booking_request_event_id_key` por índice parcial; solo añade o relaja; regla 11; data-model.md `venue.kind`, `venue.name`, `venue.active`, `venue_booking.period`, `venue_booking.status`, `booking.event_id`)
- [X] T023 [P] `BR/db/migration/V12__agenda_event_types.sql` exactamente como en data-model.md (`CHECK` de `type` ampliado, `NOT NULL` relajado en `room_id`, `booking_request_id`, `start_time` y `end_time`, columnas nuevas `end_date`, `venue_id`, `venue_kind`, `venue_booking_id`, `booking_id`, `series_id`, `readings`, `body`, `price`, `version`, checks estructurales, índices, `event_participant`; sin `CHECK` de reglas por tipo ni FK entre módulos; regla 11, R12; data-model.md `event.end_date`, `event.venue_kind`, `event.price`, `event.readings`, `event.body`, `event.version`, `event_participant.event_id`, `event_participant.community_id`)
- [X] T024 [P] Dominio de `spaces` en `B/spaces/domain/`: `Venue`, `VenueId`, `VenueName`, `VenueKind`, `VenueBooking`, `VenueBookingId`, `VenueBookingStatus`, `VenueHasActiveBookings`, `VenueInactive`, `VenueNameTaken`, `VenueOccupied`, `VenueNotFound` en Java puro; `Booking.eventId`, `BookingRequest.forEventSeries`, `transferTo` y `cancelOnBehalfOfEvent`; `RoomPolicy` sin cambios (depende de T008, T009, T010)
- [X] T025 Puertos y servicios de `spaces`: `B/spaces/application/port/in/` (`CreateVenue`, `RenameVenue`, `DeactivateVenue`, `ListVenues`, `BookVenueForEvent`, `ReplaceEventBooking`, `CancelEventBooking`, `TransferEventBooking`, `GetEventBookings`, `PurgeExpiredVenueBookings`), `port/out/` (`VenueRepository`, `VenueBookingRepository`, `VenueBookingCounter`) y un servicio por puerto en `application/service/`; `RequestForEventService` y `SpacesApiAdapter` ampliados (depende de T024, T011)
- [X] T026 Persistencia de venues en `B/spaces/infrastructure/out/persistence/`: `VenueEntity`, `VenueBookingEntity`, repositorios Spring Data y adaptadores con traducción de `23P01` y `findByIdForShare` y `findByIdForUpdate`; `BookingEntity.eventId` y `BookingRequestPersistenceAdapter` actualizados para series de eventos (depende de T022, T025, T012)
- [X] T027 API pública de `spaces` en la raíz `B/spaces/`: `EventSeriesBookingCommand`, `VenueBookingCommand`, `ReplaceEventBookingCommand`, `EventPlacement`, `EventBookingRef`, `EventBookingView`, `EventBookingState`, `PlaceKind`, `VenueBookingResult`, `ReplaceResult`, `CancelOutcome`; `SpacesApi` con `requestSeriesForEvents`, `bookVenueForEvent`, `replaceEventBooking`, `transferEventBooking`, `cancelEventBooking`, `cancelEventSeriesBooking`, `eventBookings`; `hasBookingRequestsFor` cuenta también `venue_booking`; sin entidades de dominio ni JPA expuestas (contracts/spaces-api.md; depende de T025)
- [X] T028 REST y configuración de venues: `VenuesController`, `VenuesMapper` en `B/spaces/infrastructure/in/rest/`, `SpacesProblemHandler` con los códigos nuevos, `SpacesConfig` cableado y `BookingPurgeJob` purga también `venue_booking` con `last_date` anterior a hoy menos un año (FR-013, FR-017; depende de T026, T027, T013, T021)
- [X] T029 [P] Dominio de `agenda` en `B/agenda/domain/`: `EventSchedule` (`SingleDay`, `FullDays`), `EventPlace` (`NoPlace`, `RoomPlace`, `VenuePlace`), `EventContent` (`EucharistContent`, `WordContent`, `ConvivenceContent`, `PassageContent`), `EventTypeRules` (y variantes por tipo), `WordTitle`, `Readings`, `ConvivenceBody`, `Price`, `SeriesId`, `VenueId`, `VenueKind`, `BookingId`, `VenueBookingId`, `EventBookingRef`, `EditScope`, `EditOutcome` y las excepciones nuevas con los códigos de validación de data-model.md; sin Spring ni JPA (FR-002 a FR-006; depende de T014, T015)
- [X] T030 `Event` rediseñado y `EventPolicy` ampliada en `B/agenda/domain/Event.java` y `EventPolicy.java`: `create`, `edit`, `editTexts`, `requireDeletableBy`, `attach`, `detachBooking`, `isSeriesOccurrence`, `canManage`; `EventType` con los cuatro valores y `EventBookingStatus` con `CONFIRMED`; `TimeSlot` y `EventTitle` conservados (FR-001, FR-007, FR-012, FR-014, FR-020; depende de T029, T016, T017, T018)
- [X] T031 Puertos `out` de `agenda` en `B/agenda/application/port/out/`: `EventRepository` ampliado (firma de data-model.md), `CommunityDirectory` (sustituye a `CommunityLock`; `lockForShare` y `find → CommunityInfo(number, active)`) y `ConvivenceCalendarLock`; `B/agenda/infrastructure/out/identity/IdentityCommunityDirectoryAdapter.java` sobre `IdentityApi.community` y `lockCommunityForShare`; `B/agenda/infrastructure/out/lock/AdvisoryConvivenceCalendarLock.java` con `pg_advisory_xact_lock` (R7, R9; depende de T029)
- [X] T032 Persistencia de `agenda` en `B/agenda/infrastructure/out/persistence/`: `EventEntity` ampliada (los cuatro tipos, `version`), `EventParticipantEntity`, repositorios Spring Data y `EventPersistenceAdapter` con las consultas de T019 (R8, R11; depende de T023, T030, T031, T019)
- [X] T033 `AgendaProblemHandler` ampliado y `AgendaConfig` cableado con los puertos nuevos en `B/agenda/infrastructure/in/rest/` y `B/agenda/infrastructure/config/`; `ActorResolver` entrega la comunidad elegida del administrador (FR-016; depende de T021, T030)

**Checkpoint**: `./mvnw -B verify` en verde; `V11` y `V12` aplicadas; `SpacesApi` ampliada y probada; `Event` con las reglas de los cuatro tipos y persistencia con participantes.

---

## Phase 3: User Story 1 - Consultar la agenda de mi comunidad (Priority: P1) 🎯 MVP

**Goal**: el registrado ve la lista de próximos eventos de su comunidad y el detalle de cada uno, con el estado de su reserva y el lugar; no ve los de otras comunidades salvo Eucaristías donde participa la suya.

**Independent Test**: con eventos de dos comunidades, un registrado de A ve solo los de A y las Eucaristías que incluyen a A, ordenados por fecha (spec US1; quickstart § 3, paso 1).

### Tests de aplicación y adaptadores

- [X] T034 [P] [US1] Tests de `ListUpcomingEventsService` y `GetEventService` con puertos falsos en `BT/agenda/application/ListUpcomingEventsServiceTest.java` y `GetEventServiceTest.java` (ampliar): solo próximos (fin efectivo > ahora), orden por inicio efectivo, titular o participante, consulta en lote `eventBookings` (una sola llamada a `spaces` por página), reserva purgada deja el evento sin estado, administrador exige comunidad (`COMMUNITY_REQUIRED`), fuera de alcance `404` sin revelar existencia, `canManage` calculado (FR-011, FR-012, FR-019; R14)
- [X] T035 [P] [US1] Tests MockMvc en `BT/agenda/infrastructure/EventsQueryControllerTest.java`: `GET /api/events` y `GET /api/events/{eventId}` con la matriz de visibilidad por rol y comunidad (registrado de A no ve B; ve Eucaristía A+B; moderador; administrador con `communityId`), paginación, `bookingStatus` y motivo de rechazo (FR-019), lugar y estado de reserva incluyendo `CONFIRMED` de hotel o restaurante, eventos heredados sin precio ni cuerpo visibles tal cual (FR-020), registrado sin acceso de gestión (`canManage=false`), y log capturado sin título, cuerpo ni lecturas (SC-006, FR-011, FR-016)
- [X] T036 [P] [US1] Test Testcontainers de lectura en `BT/agenda/infrastructure/EventLegacyRowsIT.java`: fila heredada de la 001 (Convivencia sin cuerpo ni precio, Palabra en sábado) se lee y lista tal cual y no falla (FR-020; R12; data-model.md `event.body`, `event.price`)
- [X] T037 [P] [US1] Tests de `AgendaApi.hasEventsFor` en `BT/agenda/application/AgendaApiHistoryTest.java` (ampliar): cuenta eventos titulares y participaciones; la guardia de borrado de comunidad de la 003 sigue bloqueando (plan Dependencias 003)

### Tests de cliente

- [X] T038 [P] [US1] Tests del cliente en `A/hooks/events/__tests__/use-upcoming-events.test.tsx`, `A/lib/events/__tests__/format-moment.test.ts` y `A/screens/events/__tests__/AgendaListScreen.test.tsx`: lista ordenada con tipo, título, momento, lugar y estado; mensaje claro sin eventos (US1-4); sin acciones de gestión para el registrado; formato de momento (un día y días completos) y de precio; textos ≥ 18 px, objetivos ≥ 48 px, etiquetas, estado de reserva con texto y no solo color (FR-011, FR-018, FR-019; Principio VII)
- [X] T039 [P] [US1] Tests de navegación en `A/lib/auth/__tests__/navigation-permissions.test.ts` (ampliar) y de `A/screens/events/__tests__/EventScreen.test.tsx` (ampliar): el registrado ve la pestaña agenda; detalle por tipo con lecturas, cuerpo, precio, lugar, estado y motivo de rechazo (FR-011, FR-019; R17)

### Implementación

- [X] T040 [US1] Puertos `ListUpcomingEvents` y `GetEvent` ampliados en `B/agenda/application/port/in/` (con `EventDetails` por tipo y vista de reserva) y servicios `ListUpcomingEventsService`, `GetEventService` y `AgendaApiAdapter` en `application/service/` (R14; depende de T030, T031, T027, T034)
- [X] T041 [US1] `EventsController.listUpcomingEvents` y `getEvent` y `EventsMapper` por tipo en `B/agenda/infrastructure/in/rest/`, paginación como `listBookingRequests` y `canManage` (contrato `EventPage`, `Event`; depende de T040, T035)
- [X] T042 [US1] Cliente: `listUpcomingEvents` y `getEvent` en `A/lib/api/events-api.ts`, `A/hooks/events/use-upcoming-events.tsx`, `A/lib/events/format-moment.ts` y `format-price.ts`, `A/screens/events/agenda-list.tsx`, `event-details.tsx` ampliado, ruta `A/app/(app)/(tabs)/agenda/index.tsx` como lista con la ocupación de salones accesible desde la cabecera para moderador y administrador, `A/lib/auth/navigation-permissions.ts`, textos en `A/i18n/es/events.ts` y `navigation.ts`, solo con tokens de `design-system` y `components/ui` (R17)

**Checkpoint**: US1 funcional; la agenda es legible por el registrado.

---

## Phase 4: User Story 2 - Gestionar Palabras (Priority: P1)

**Goal**: moderador y administrador crean, editan y borran Palabras con reserva de salón integrada (pendiente, sustitución atómica, cancelación al borrar).

**Independent Test**: un moderador crea una Palabra un martes en un salón libre, edita sus lecturas y la borra tras confirmar; la franja queda libre (spec US2; quickstart § 3, pasos 2 y 3).

### Tests de aplicación

- [X] T043 [P] [US2] Tests de `CreateEventService` para Palabra en `BT/agenda/application/CreateWordServiceTest.java`: crea evento y solicitud de reserva en una sola operación, `RoomOccupied` con franjas y nada se guarda, `ROOM_INACTIVE`, sábado o título distinto rechazados, administrador exige comunidad, moderador de otra comunidad `403` (FR-001, FR-004, FR-007, FR-008; US2-1 a US2-3, US2-6)
- [X] T044 [P] [US2] Tests de `EditEventService` para Palabra en `BT/agenda/application/EditWordServiceTest.java`: solo textos no toca la reserva (US2-4), cambio de fecha, franja o salón llama a `replaceEventBooking` (anterior `CANCELLED`, nueva `PENDING`; US2-5), conflicto deja todo intacto, evento empezado `EVENT_ALREADY_STARTED`, `version` obsoleta `CONCURRENT_MODIFICATION`, fila heredada exige las reglas vigentes (FR-007, FR-009, FR-020; R11)
- [X] T045 [P] [US2] Tests de `DeleteEventService` en `BT/agenda/application/DeleteEventServiceTest.java`: borra el evento y llama a `cancelEventBooking`, evento empezado se borra y la reserva empezada se conserva (`ALREADY_STARTED`), moderador de otra comunidad `404` o `403` según visibilidad (FR-010; Edge Cases)

### Tests de adaptadores e IT

- [X] T046 [P] [US2] Tests Testcontainers de atomicidad en `BT/agenda/infrastructure/EventCreationAtomicityIT.java` (ampliar) y `EventReplacementIT.java`: alta con conflicto no deja evento ni solicitud, sustitución con conflicto deja la reserva anterior `PENDING` o `APPROVED` intacta, sin conflicto anterior `CANCELLED` y nueva `PENDING`, un `RoomOccupied` del `save` revierte todo (SC-003; FR-008, FR-009; R5)
- [X] T047 [P] [US2] Tests Testcontainers de borrado en `BT/agenda/infrastructure/EventDeletionIT.java`: borrar una Palabra cancela su solicitud y libera la franja; borrar una Palabra ya empezada devuelve `204`, borra el evento y deja la reserva como estaba (FR-010; quickstart § 2 «FR-010 (empezado)»)
- [X] T048 [P] [US2] Tests MockMvc en `BT/agenda/infrastructure/EventsWriteControllerTest.java`: `POST /api/events` y `PUT` y `DELETE /api/events/{eventId}` para Palabra con la matriz de permisos, `422` con campo y código (`DAY_NOT_ALLOWED`, `TITLE_NOT_ALLOWED`, `REQUIRED`, `TOO_LONG`, `FIELD_NOT_ALLOWED`, `START_NOT_IN_FUTURE`), `409` `ROOM_OCCUPIED`, dos `PUT` con la misma `version` y el segundo `409 CONCURRENT_MODIFICATION`, `scope` inválido `422 RECURRENCE_NOT_ALLOWED` en evento sin serie, y log sin lecturas ni título (FR-001, FR-004, FR-016; R11)

### Tests de cliente

- [X] T049 [P] [US2] Tests del cliente en `A/lib/events/__tests__/event-form-rules.test.ts`, `A/screens/events/__tests__/EventFormScreen.test.tsx` (Palabra), `A/hooks/events/__tests__/use-update-event.test.tsx`, `use-delete-event.test.tsx` y `A/screens/events/__tests__/DeleteEventDialog.test.tsx`: campos condicionales de Palabra, mensajes tempranos de día y título, aviso de no incluir datos personales en título y lecturas (FR-016), `AlertDialog` de confirmación de borrado, mensajes ante `ROOM_OCCUPIED` y `CONCURRENT_MODIFICATION`, etiquetas y botones de 48 px (FR-018, FR-004, FR-010; SC-001)

### Implementación

- [X] T050 [US2] Puertos `CreateEvent` ampliado, `EditEvent` y `DeleteEvent` en `B/agenda/application/port/in/` y servicios `CreateEventService`, `EditEventService` y `DeleteEventService` en `application/service/`, una sola transacción con `SpacesApi` abierta en `infrastructure.config` (R5, R11; depende de T030, T031, T027, T043, T044, T045)
- [X] T051 [US2] `createEvent`, `updateEvent` y `deleteEvent` en `EventsController` y `EventsMapper` de `B/agenda/infrastructure/in/rest/` con `AgendaProblemHandler` y `version` (contrato `CreateEvent`, `UpdateEvent`; depende de T050, T048)
- [X] T052 [US2] Cliente: `createEvent`, `updateEvent` y `deleteEvent` en `A/lib/api/events-api.ts`, `A/hooks/events/use-create-event.tsx`, `use-update-event.tsx`, `use-delete-event.tsx`, reglas de formulario en `A/lib/events/event-form-rules.ts`, `A/screens/events/event-form.tsx` (alta y edición por tipo, con Palabra), `delete-event-dialog.tsx`, rutas `A/app/(app)/(tabs)/agenda/nuevo.tsx` y `A/app/(app)/(tabs)/agenda/[eventId]/editar.tsx`, textos en `A/i18n/es/events.ts` (R17)

**Checkpoint**: US2 funcional; ciclo completo de Palabra con reserva de salón.

---

## Phase 5: User Story 3 - Gestionar Eucaristías (Priority: P2)

**Goal**: crear, editar y borrar Eucaristías de una o varias comunidades en sábado, con titular de reserva participante en todo momento.

**Independent Test**: un administrador crea una Eucaristía un sábado con tres comunidades; un registrado de cada una la ve (spec US3; quickstart § 3, paso 4).

### Tests

- [X] T053 [P] [US3] Tests de servicios de Eucaristía en `BT/agenda/application/EucharistServicesTest.java`: alta con `holder` del moderador, del elegido por el administrador y por defecto la comunidad con la que opera (`HOLDER_NOT_PARTICIPANT`); sin salón aplica R7; edición `HolderChanged` llama a `transferEventBooking` en cualquier estado; añadir comunidades; moderador participante de B edita y borra (US3-5); moderador de C `404` o `403`; hotel o restaurante opcional con `bookVenueForEvent` (FR-003, FR-008, FR-009, FR-014; US3-1 a US3-7)
- [X] T054 [P] [US3] Tests Testcontainers en `BT/agenda/infrastructure/EucharistHolderIT.java`: quitar la titular A de una Eucaristía A, C, B pasa la titularidad a B (n.º 2) en la misma transacción; Eucaristía A+B con solicitud de salón `REJECTED` de titular A: quitar A pasa la solicitud a titular B sin cambiar de estado; transferencia también para `venue_booking` `CANCELLED` (FR-003, FR-009; R7; data-model.md `EucharistContent.holder`, `event.community_id`)
- [X] T055 [P] [US3] Tests MockMvc en `BT/agenda/infrastructure/EucharistControllerTest.java`: moderador de A quita a A de A+B `422 OWN_COMMUNITY_REQUIRED`; quitar todas `422 PARTICIPANTS_REQUIRED`; administrador quita A y queda B `200`; moderador añade C `200`; moderador de B borra una Eucaristía A+B con salón de titular A y la reserva queda `CANCELLED`; moderador de C `404`; moderador de B por `/api/booking-requests/{id}/cancellation` `403` (FR-010, FR-014; Desviación 001 FR-007); registrados de las comunidades quitadas dejan de verla (US3-4)
- [X] T056 [P] [US3] Tests del cliente en `A/screens/events/__tests__/EventFormEucharist.test.tsx`: selector de comunidades participantes, la propia marcada y no desmarcable para el moderador, selector de titular visible al administrador con salón, mensajes de `OWN_COMMUNITY_REQUIRED` y `PARTICIPANTS_REQUIRED` (FR-003, FR-014)

### Implementación

- [X] T057 [US3] `EucharistContent.withParticipants`, `nextHolder` y `EditOutcome.HolderChanged` ampliados en el servicio de edición con `transferEventBooking`, y alta con hotel o restaurante por `bookVenueForEvent`, en `B/agenda/domain/` y `B/agenda/application/service/` (FR-009, FR-014; depende de T050, T053)
- [X] T058 [US3] Mapeo REST de participantes y titular en `EventsMapper`, tipo `EUCHARIST` en el controlador, y listado por participación en `EventPersistenceAdapter` (contrato `EucharistFields`; depende de T051, T055)
- [X] T059 [US3] Cliente: campos de Eucaristía en `A/screens/events/event-form.tsx`, `A/lib/events/event-form-rules.ts` y `A/i18n/es/events.ts`; selector de comunidades usando las comunidades existentes (depende de T052, T056)

**Checkpoint**: US3 funcional.

---

## Phase 6: User Story 4 - Gestionar Convivencias (Priority: P2)

**Goal**: crear, editar y borrar Convivencias (un día en domingo, o fin de semana en hotel o restaurante) con cuerpo y precio, una por comunidad y mes.

**Independent Test**: un moderador crea una Convivencia un domingo con 15 € y un registrado la ve con ese precio (spec US4; quickstart § 3, paso 5).

### Tests

- [X] T060 [P] [US4] Tests de servicios de Convivencia en `BT/agenda/application/ConvivenceServicesTest.java`: `CONVIVENCE_MONTH_TAKEN` con `existingEventId`, fin de semana 31-ene/1-feb cuenta en enero (US4-7), un día con salón usa el flujo de la 001 (US4-5), fin de semana con salón rechazado (`PLACE_NOT_ALLOWED`, US4-6), con hotel o restaurante `bookVenueForEvent`, precio inválido `PRICE_INVALID` (US4-4), edición excluye el propio evento al comprobar el mes (FR-005, FR-002b; data-model.md `Price.euros`, `ConvivenceBody.value`)
- [X] T061 [P] [US4] Tests Testcontainers en `BT/agenda/infrastructure/ConvivenceMonthIT.java`: dos altas concurrentes del mismo mes y comunidad dejan una sola (bloqueo consultivo), mes de inicio y no de fin, filas heredadas duplicadas no bloquean la migración (SC-003; FR-005; R9, R12)
- [X] T062 [P] [US4] Tests Testcontainers de hotel y restaurante en `BT/agenda/infrastructure/EventVenueBookingIT.java`: Convivencia de fin de semana o Eucaristía con restaurante crea `venue_booking` `CONFIRMED`; mover a días ocupados de otro lugar o del mismo `409 VENUE_OCCUPIED` con los días, la reserva anterior sigue `CONFIRMED` con sus fechas y el evento no cambia; cambio salón↔lugar y quitar lugar sustituyen la reserva; borrar evento empezado deja la `venue_booking` `CONFIRMED` (FR-009, FR-010, FR-013; quickstart § 2)
- [X] T063 [P] [US4] Tests MockMvc en `BT/agenda/infrastructure/ConvivenceControllerTest.java`: `price` negativo y con 3 decimales `422 PRICE_INVALID`, cuerpo vacío `422 REQUIRED`, `409 CONVIVENCE_MONTH_TAKEN` con la existente, fin de semana con `roomId` `422 PLACE_NOT_ALLOWED`, día `DAY_NOT_ALLOWED` (FR-005, SC-004)
- [X] T064 [P] [US4] Tests del cliente en `A/screens/events/__tests__/EventFormConvivence.test.tsx` y `A/lib/events/__tests__/price.test.ts`: cuerpo y precio con teclado decimal y etiqueta «euros», modalidad un día o fin de semana, selector de lugar por modalidad, mensaje del mes ocupado con acceso a la existente, precio mostrado en detalle (FR-005, FR-018)

### Implementación

- [X] T065 [US4] `ConvivenceContent`, `ConvivenceCalendarLock` usado en alta y edición con `existsConvivenceInMonth` en `B/agenda/application/service/CreateEventService.java` y `EditEventService.java`; mapeo REST de cuerpo y precio (FR-005; R9; depende de T050, T060, T061, T063)
- [X] T066 [US4] Reserva por días completos en el servicio de alta y edición para un día con lugar de otro tipo, fin de semana y restaurante, con `bookVenueForEvent` y `replaceEventBooking` (FR-002b, FR-009; depende de T065, T062)
- [X] T067 [US4] Cliente: campos de Convivencia en `A/screens/events/event-form.tsx`, `A/lib/events/event-form-rules.ts`, `format-price.ts` y `A/i18n/es/events.ts` (depende de T059, T064)

**Checkpoint**: US4 funcional.

---

## Phase 7: User Story 5 - Gestionar Pasos en un hotel (Priority: P3)

**Goal**: crear, editar y borrar Pasos de fin de semana en un hotel con reserva confirmada sin aprobación, y administrar hoteles y restaurantes desde el cliente.

**Independent Test**: un moderador crea un Paso de sábado a domingo en un hotel libre; otro Paso de otra comunidad en el mismo hotel y fechas se rechaza (spec US5; quickstart § 3, paso 6).

### Tests

- [X] T068 [P] [US5] Tests de servicios de Paso en `BT/agenda/application/PassageServicesTest.java`: alta con `bookVenueForEvent` (`VenueBooked`), `VENUE_OCCUPIED` con días y nada se guarda, `VENUE_INACTIVE`, inicio viernes o sábado y fin domingo siguiente (US5-4), sin lugar o con salón `PLACE_REQUIRED` o `PLACE_NOT_ALLOWED`, borrar libera el hotel (FR-006, FR-013; US5-1 a US5-3)
- [X] T069 [P] [US5] Tests Testcontainers en `BT/agenda/infrastructure/PassageVenueIT.java`: solape de días (dentro, envolvente, contiguo sábado-domingo frente a domingo-lunes, mismo día) entre comunidades distintas, creaciones concurrentes dejan una sola, baja de hotel con reservas confirmadas futuras `409 VENUE_HAS_ACTIVE_BOOKINGS` con recuento (SC-003; FR-013, FR-021)
- [X] T070 [P] [US5] Tests MockMvc en `BT/agenda/infrastructure/PassageControllerTest.java`: `409 VENUE_OCCUPIED` con `occupiedDays`, `409 VENUE_INACTIVE`, `422` de días no permitidos, `204` al borrar y hotel libre, estado `CONFIRMED` en el detalle (FR-019)
- [X] T071 [P] [US5] Tests del cliente en `A/hooks/venues/__tests__/use-venues.test.tsx`, `A/lib/api/__tests__/venues-api.test.ts`, `A/screens/venues/__tests__/VenuesAdminScreen.test.tsx` y `A/screens/events/__tests__/EventFormPassage.test.tsx`: lista, alta, renombrado y baja con `AlertDialog` y recuento de reservas, mensaje claro ante `VENUE_NAME_TAKEN` y `VENUE_HAS_ACTIVE_BOOKINGS`, selector de lugar en el formulario con hoteles activos, 48 px y etiquetas (FR-013, FR-021, FR-018)

### Implementación

- [X] T072 [US5] `PassageContent` y reglas de Paso en el servicio de alta, edición y borrado de `B/agenda/application/service/`, con `bookVenueForEvent` y `cancelEventBooking` (FR-006; depende de T066, T068, T070)
- [X] T073 [US5] Cliente de venues: `A/lib/api/venues-api.ts`, `A/hooks/venues/{use-venues,use-create-venue,use-rename-venue,use-deactivate-venue}.tsx`, `A/screens/venues/{venues-admin,venue-name-form,deactivate-confirmation}.tsx`, ruta `A/app/(app)/(tabs)/gestion/lugares.tsx` registrada en `gestion/_layout.tsx`, textos en `A/i18n/es/venues.ts` y `navigation.ts`, siguiendo `rooms` (R17; depende de T071)
- [X] T074 [US5] Cliente: campos de Paso y selector de hotel o restaurante en `A/screens/events/event-form.tsx` y `A/lib/events/event-form-rules.ts` (depende de T067, T073)

**Checkpoint**: US5 funcional; hoteles y restaurantes administrables.

---

## Phase 8: User Story 6 - Palabras semanales (Priority: P3)

**Goal**: crear una Palabra semanal con su serie de reservas, borrar una ocurrencia o toda la serie y editar título y lecturas de una ocurrencia o de las futuras.

**Independent Test**: una Palabra semanal de 8 semanas con una ocurrencia en conflicto se rechaza listando esa fecha; sin conflicto crea 8 eventos y se borra uno sin afectar al resto (spec US6; quickstart § 3, paso 7).

### Tests

- [X] T075 [P] [US6] Tests de `CreateWordSeriesService`, `EditSeriesTextsService` y `DeleteEventService` con `scope` en `BT/agenda/application/WordSeriesServicesTest.java`: 8 ocurrencias y una solicitud de serie (US6-1), un conflicto rechaza todo con todas las fechas (US6-2), sin fecha fin `RECURRENCE_UNTIL_BEFORE_DATE` o a más de un año `RECURRENCE_TOO_LONG` (US6-7), `RECURRENCE_NOT_ALLOWED` en tipos distintos de Palabra, borrar ocurrencia (US6-3), borrar serie conserva las empezadas (US6-4), editar lecturas en `OCCURRENCE` y `SERIES` (US6-5), cambiar fecha, franja o salón `SERIES_SCHEDULE_LOCKED` (US6-6; FR-015)
- [X] T076 [P] [US6] Tests Testcontainers en `BT/agenda/infrastructure/WordSeriesIT.java` y rendimiento en `WordSeriesPerformanceIT.java`: `booking.event_id` por ocurrencia, borrar una ocurrencia cancela solo su `booking`, borrar serie vía `cancelEventSeriesBooking`, serie de 53 ocurrencias en menos de 500 ms p95 y listado de próximos con unos 100 eventos en menos de 300 ms p95 con una consulta de eventos y una en lote a `spaces` (FR-015; R10; plan Performance Goals)
- [X] T077 [P] [US6] Tests MockMvc en `BT/agenda/infrastructure/WordSeriesControllerTest.java`: `POST /api/events` con `recurrence`, `DELETE ?scope=SERIES`, `PUT ?scope=SERIES` solo textos, `scope` en evento sin serie `422 RECURRENCE_NOT_ALLOWED`, `409 SERIES_SCHEDULE_LOCKED`, `409 ROOM_OCCUPIED` con todas las fechas (FR-015)
- [X] T078 [P] [US6] Tests del cliente en `A/screens/events/__tests__/EventFormSeries.test.tsx` y `DeleteEventDialog.test.tsx` (ampliar): repetición semanal con fecha fin obligatoria, selector de alcance «solo esta» o «todas las futuras» al borrar y editar textos, campos de fecha, franja y salón bloqueados en una serie con mensaje de borrar y volver a crear (FR-015, FR-018)

### Implementación

- [X] T079 [US6] `CreateWordSeries`, `EditSeriesTexts` y `scope` en `DeleteEvent` en `B/agenda/application/port/in/` y `application/service/`, con `requestSeriesForEvents`, `cancelEventSeriesBooking` y `findFutureInSeries` (FR-015; R10; depende de T050, T075, T076)
- [X] T080 [US6] `recurrence` y `scope` en `EventsController` y `EventsMapper` de `B/agenda/infrastructure/in/rest/` (depende de T079, T077)
- [X] T081 [US6] Cliente: repetición y alcance en `A/screens/events/event-form.tsx`, `delete-event-dialog.tsx`, `A/hooks/events/use-update-event.tsx` y `use-delete-event.tsx`, textos en `A/i18n/es/events.ts` (depende de T074, T078)

**Checkpoint**: US6 funcional.

---

## Phase 9: Polish & Cross-Cutting Concerns

**Purpose**: privacidad y retención, supresiones y restauración, vuelta atrás, versión mínima, runbook, documentación del dominio, pruebas manuales y gates.

- [X] T082 [P] Tests Testcontainers de privacidad y retención en `BT/agenda/infrastructure/EventPurgeIT.java` y `EventAnonymizationIT.java` (ampliar) y `BT/spaces/infrastructure/PurgeIT.java` (ampliar): purga de `event` a un año de `coalesce(end_date, event_date)` con cascada de `event_participant`, purga de `venue_booking` a un año de `last_date`, `created_by` anonimizado, ninguna columna nueva con usuarios (FR-017; R15; data-model.md `event.created_by`, `venue_booking.community_id`)
- [X] T083 [P] Test de logs de extremo a extremo en `BT/agenda/infrastructure/AgendaLogsTest.java`: alta, edición, borrado y errores solo escriben ids, tipo y códigos; ni título, ni cuerpo, ni lecturas, ni nombres de lugar (FR-016, SC-006)
- [X] T084 Ampliar `D/tests/test-restore.sh` según regla 13 (plan Constitution Check): sembrar una Eucaristía sin lugar creada por el usuario suprimido con participantes, un hotel y su `venue_booking`; tras restaurar y reaplicar `D/sql/apply-erasures.sql`, comprobar que `event`, `event_participant`, `venue` y `venue_booking` se restauran, que `event.created_by` queda anonimizado y que `apply-erasures.sql` no cambia (regla 13; FR-017)
- [ ] T085 Ampliar `D/tests/test-update.sh` según regla 11 (R16): sembrar una Eucaristía sin lugar y un hotel con su `venue_booking`, comprobar que el backend anterior arranca sobre `V11` y `V12` y sirve el resto, y comprobar que `GET /api/events/{id}` del backend anterior sobre los tipos nuevos es la única degradación (aceptada, R16); ejecutar ambos scripts con Docker en marcha (`NEOCAT_SMOKE_PORT` si el 8088 está ocupado)
- [X] T086 [P] Tests de versión mínima: actualizar las aserciones de `BT/identity/infrastructure/ServicePropertiesTest.java`, `ServiceInfoControllerTest.java`, `BT/ProductionConfigurationGuardTest.java` al valor por defecto `1.1.0`, verlos fallar y comprobar que una app 1.0.0 recibe la pantalla de actualización (regla 12, R13)
- [X] T087 Subir versiones en el mismo cambio que el contrato (regla 12, R13): `app/app.json` y `app/package.json` a `1.1.0`, `service.minimum-app-version` en `BR/application.yml` a `1.1.0`, y revisar `D/compose.yaml`, `D/env/neocatecumenal.env.example`, `D/env/smoke.env`, `D/tests/smoke.sh` y `D/tests/test-compose-isolation.sh` para que ningún valor fijado a `1.0.0` contradiga el mínimo; `info.version` del contrato ya en 0.7.0 (T001; depende de T086)
- [X] T088 Actualizar `docs/operacion.md`: nuevo paso en § 5 «Despliegue y vuelta atrás» y § 9 «Builds móviles y EAS Update» con el orden «publicar antes las builds 1.1.0 → desplegar con `MINIMUM_APP_VERSION=1.1.0` en el `.env` del servidor», el riesgo de bloquear a los usuarios móviles y la degradación del backend 0.6.0 sobre tipos nuevos (R13, R16; quickstart § 4)
- [X] T089 Actualizar `.agents/context/dominio.md`: «Implementados» incluye el contexto 4 (Agenda de eventos), glosario (Convivencia, Paso, Eucaristía con comunidades participantes, Lugar, reserva por días completos, estado «confirmada»), la regla «Agenda» con los cuatro tipos y sus reglas de día, lugar y contenido, y la excepción de FR-014 (moderador participante de Eucaristía), sin duplicar lo de la spec (plan Pendientes)
- [X] T090 Proponer, sin aplicar hasta el OK, anotar en la regla 13 de `AGENTS.md` que las tablas nuevas de `agenda` y `spaces` quedan cubiertas sin cambios (plan Pendientes fuera del ámbito), y dejarlo en el informe final
- [ ] T091 **Manual**: ejecutar quickstart.md § 3 con datos sintéticos y cronometrar a una persona que no conoce la pantalla: crear una Palabra con reserva en menos de 2 minutos desde el móvil (SC-001), encontrar el próximo evento en menos de 10 segundos (SC-002), primer evento de moderadores sin ayuda (SC-005), pasos 3 a 7 completos
- [ ] T092 **Manual**: revisión de accesibilidad (FR-018, principio VII) en la lista, el detalle, el formulario por tipo, el borrado y la gestión de lugares: VoiceOver y TalkBack con etiquetas, fuente al 200 %, movimiento reducido, contraste AA en claro y oscuro, objetivos ≥ 48 px, estado de reserva por texto (quickstart § 3, paso 8)
- [ ] T093 **Manual**: revisar los logs del backend tras T091 y que no constan títulos, cuerpos ni lecturas (FR-016), comprobar con una build 1.0.0 la pantalla de actualización tras fijar el mínimo (R13), y repasar uno a uno FR-001 a FR-021 y SC-001 a SC-006, diciendo cuáles se cumplen y cuáles no
- [ ] T094 Gates finales: `npx --yes @redocly/cli@2.76.0 lint api/openapi.yaml --config api/redocly.yaml`, `cd backend && ./mvnw -B verify` con `JAVA_HOME` en Java 25 (y `TESTCONTAINERS_RYUK_DISABLED=true` si hace falta; incluye `ModularityTest` y `ArchitectureTest`), `cd app && npm run lint && npm run typecheck && npm test && npx expo export -p web`, `npm run api:check`, y cada `D/tests/*.sh` con Docker en marcha (`smoke.sh` con el puerto 8088 libre)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: sin dependencias; la fusión del contrato va primero. T002 y T003 dependen de T001; T005 de T004.
- **Foundational (Phase 2)**: depende de Setup y bloquea todas las historias. T022 y T023 antes de T026 y T032; T024 antes de T025; T025 antes de T026, T027 y T028; T029 antes de T030, T031 y T032; T030 y T031 antes de T032 y T033.
- **User Stories (Phase 3+)**: dependen de Foundational. Orden de entrega: US1 y US2 (P1), US3 y US4 (P2), US5 y US6 (P3).
- **Polish (Phase 9)**: depende de las historias deseadas; T091 a T093 son manuales; T087 depende de T086; T094 es el último.

### User Story Dependencies

- **US1**: solo Foundational.
- **US2**: Foundational; usa el controlador y los servicios de US1 solo para leer tras crear (los tests de aplicación pueden empezar antes).
- **US3**: US2 (`CreateEventService`, `EditEventService`, `DeleteEventService`, formulario).
- **US4**: US2; la reserva por días completos de T066 depende de Foundational (venues), no de US5.
- **US5**: US4 (reserva por días completos y formulario) y Foundational (venues).
- **US6**: US2 (servicios y formulario) y su borrado y edición por `scope`.

### Within Each User Story

- Capa a capa: dominio, aplicación, adaptadores, contrato/IT, cliente; en cada capa el test va antes que la implementación y se ve fallar.
- Contrato fusionado y generado (T001 a T003) antes del backend y del cliente; nada generado se edita a mano.
- Ficheros compartidos entre historias, en serie: `CreateEventService`, `EditEventService` y `DeleteEventService` (T050, T057, T065, T066, T072, T079), `EventsController` y `EventsMapper` (T041, T051, T058, T080), `A/screens/events/event-form.tsx` (T052, T059, T067, T074, T081), `A/lib/events/event-form-rules.ts` y `A/i18n/es/events.ts`.

### Parallel Opportunities

- En Setup, T002, T003 y T004.
- En Foundational, todos los tests T006 a T021 (ficheros distintos); T022, T023 y T024 y T029 en paralelo; módulo `spaces` (T024 a T028) y módulo `agenda` (T029 a T033) en paralelo tras sus migraciones, salvo T030 y T032 que esperan a T027 para compilar el uso de `SpacesApi`.
- En cada historia, todos los tests marcados [P] a la vez (dominio, aplicación, adaptadores y cliente); backend y cliente en paralelo una vez fijado el contrato.
- US3 y US4 en paralelo tras US2 solo si se asigna un agente a cada una en worktrees distintos; comparten los ficheros de la lista anterior.
- No marcar [P] dos tareas del mismo módulo Maven que compilen a la vez sobre `target/` si se ejecutan con agentes en la misma rama: se solapan.

---

## Parallel Example: User Story 2

```bash
Task: "Tests de CreateEventService para Palabra en BT/agenda/application/CreateWordServiceTest.java"
Task: "Tests de EditEventService para Palabra en BT/agenda/application/EditWordServiceTest.java"
Task: "Tests de DeleteEventService en BT/agenda/application/DeleteEventServiceTest.java"
Task: "Tests MockMvc en BT/agenda/infrastructure/EventsWriteControllerTest.java"

Task: "Tests del cliente en A/screens/events/__tests__/EventFormScreen.test.tsx"
```

---

## Implementation Strategy

### MVP First (US1 + US2)

1. Phase 1 Setup y Phase 2 Foundational.
2. Phase 3 US1 (consultar la agenda) y Phase 4 US2 (Palabras con reserva de salón): son P1.
3. **STOP y validar**: quickstart § 2 y § 3 pasos 1 a 3, `./mvnw -B verify`.

### Incremental Delivery

1. Setup + Foundational (migraciones, venues, `SpacesApi`, `Event` y sus reglas).
2. US1: lista y detalle.
3. US2: Palabras (alta, edición con sustitución, borrado).
4. US3: Eucaristías con titular participante.
5. US4: Convivencias con mes único y reserva por días.
6. US5: Pasos y gestión de hoteles y restaurantes en el cliente.
7. US6: Palabras semanales.
8. Polish: retención, supresiones y restauración, vuelta atrás, versión mínima 1.1.0, runbook, `dominio.md`, pruebas manuales y gates.

### Parallel Team Strategy

1. Un equipo cierra Setup + Foundational; `spaces` y `agenda` por separado tras las migraciones.
2. US1 (backend de consulta y lista del cliente) en paralelo con los tests de dominio de US2 a US6 (rosters y calendarios sintéticos).
3. Despliegue: no publicar la 0.7.0 sin T087 y T088 en el mismo cambio.

---

## Notes

- [P] = ficheros distintos, sin dependencias.
- [Story] enlaza la tarea con su historia.
- Verificar que cada test falla antes de implementar.
- Nada generado se edita a mano; `backend/pom.xml` no cambia.
- Sin comentarios en código ni configuración; textos de interfaz en `A/i18n/es`; ni datos reales ni secretos en el repo.
- Migraciones compatibles con el backend anterior (regla 11); contrato 0.7.0 que rompe con `MINIMUM_APP_VERSION` 1.1.0 en el mismo cambio (regla 12); supresiones y restauración (regla 13).
