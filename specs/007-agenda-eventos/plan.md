# Implementation Plan: Agenda de eventos

**Branch**: `feat/007-agenda-eventos` | **Date**: 2026-12-02 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `specs/007-agenda-eventos/spec.md`

## Summary

Completa el contexto Agenda: los cuatro tipos de evento (Eucaristía, Palabra, Convivencia y Paso) con sus reglas de día,
lugar y contenido; alta, edición y borrado por moderador y administrador; consulta por el registrado de los eventos de
su comunidad y de las Eucaristías en que participa; Palabras semanales; y hoteles y restaurantes en Espacios, reservados
por días completos y confirmados sin aprobación.

Enfoque técnico:

- `agenda`: un agregado `Event` con tipo inmutable y partes selladas (`EventSchedule`, `EventPlace`, `EventContent`);
  reglas por tipo en `EventTypeRules` (R1, R2). Participantes de Eucaristía en `event_participant`; `event.community_id`
  es la titular (R8).
- `spaces`: agregados nuevos `Venue` y `VenueBooking` (`CONFIRMED` → `CANCELLED`) con exclusión GiST sobre `daterange`;
  `BookingRequest` no cambia de estados (R3, R4).
- Atomicidad: `agenda` llama a `SpacesApi` dentro de su transacción; `spaces` ofrece sustituir, transferir y cancelar la
  reserva de un evento como operaciones de alto nivel; un conflicto revierte todo (R5).
- Titular tras quitar la comunidad titular de una Eucaristía: la participante restante de menor número de comunidad (R7).
- Eventos heredados de la 001: sin migración de datos; columnas relajadas a nulas; las reglas se exigen al editar (R12).
- Contrato 0.6.0 → 0.7.0 con cambios que rompen la app 1.0.0: `MINIMUM_APP_VERSION` y versión de la app a 1.1.0 en el
  mismo cambio (R13, regla 12).

## Technical Context

**Language/Version**: Java 25 (backend); TypeScript strict (cliente)

**Primary Dependencies**: Spring Boot 4, Spring Modulith 2.x, Spring Data JPA, Flyway, Bean Validation (existentes);
Expo, Expo Router, NativeWind, React Native Reusables, `openapi-fetch` (existentes). Sin dependencias nuevas.
Generación: `openapi-generator-maven-plugin` existente; `EventsApi` gana operaciones y aparece `VenuesApi` (etiqueta
`venues`).

**Storage**: PostgreSQL 18 con `btree_gist` (ya instalada en `V3`). Migraciones nuevas `V11__spaces_venues.sql` y
`V12__agenda_event_types.sql`, compatibles con el backend anterior (R16).

**Testing**: JUnit 5 y AssertJ sin Spring (reglas por tipo, rejilla de días, titular, series, precio); Testcontainers
(sustitución atómica en salón y en hotel o restaurante, transferencia de titular con reserva inactiva, borrado de evento empezado sin cancelar su reserva, exclusión de días concurrente, mes de Convivencia concurrente, purga, filas heredadas); MockMvc
(matriz de permisos y visibilidad, `OWN_COMMUNITY_REQUIRED` y `PARTICIPANTS_REQUIRED` al editar, `scope` inválido, `version`, logs); `ArchitectureTest` y `ModularityTest`; `deploy/tests/test-update.sh`
y `test-restore.sh`; cliente con `jest-expo` y Testing Library ([quickstart.md](./quickstart.md) § 2).

**Target Platform**: servidor Linux (JVM) y cliente Expo web, iOS y Android

**Project Type**: web-service + cliente móvil/web

**Performance Goals**: escala de parroquia (decenas de comunidades, ≈ 100 eventos próximos por comunidad); listado de
próximos < 300 ms p95 con una consulta de eventos y una en lote a `spaces`; serie de 53 ocurrencias < 500 ms p95.

**Constraints**:

- Cero solapes activos en el mismo lugar, también con concurrencia (SC-003).
- Evento y reserva cambian juntos o nada (FR-008, FR-009, FR-010).
- `Europe/Madrid`; inicio posterior a ahora; días completos desde las 00:00.
- Sin datos personales nuevos ni textos libres en logs (FR-016).
- Reglas 11, 12 y 13 de `AGENTS.md`.

**Scale/Scope**:

- Backend: `agenda` (agregado rediseñado, 9 casos de uso, 2 puertos de salida nuevos), `spaces` (2 agregados, 10 casos
  de uso, API pública ampliada); 2 migraciones.
- Contrato: 7 operaciones nuevas (`listUpcomingEvents`, `updateEvent`, `deleteEvent`, `listVenues`, `createVenue`,
  `renameVenue`, `deactivateVenue`), 2 sustituidas (`createEvent`, `getEvent`).
- Cliente: lista de agenda, detalle, formulario de alta y edición por tipo, borrado, gestión de hoteles y restaurantes.

## Dependencies

- **001 Reservas de salones** (implementada): `spaces`, `agenda` mínima, flujo de solicitud y aprobación, series. Se
  amplía.
- **002 Identidad y acceso** (implementada): `IdentityApi.currentUser`, `community` (número y estado),
  `lockCommunityForShare`, `UserDeleted`. Sin cambios.
- **003 Comunidades y hermanos** (implementada): guardia de borrado de comunidad que consulta `AgendaApi.hasEventsFor` y
  `SpacesApi.hasBookingRequestsFor`; ambas pasan a contar participaciones y reservas de hotel o restaurante.
- **004 Despliegue** (implementada): `MINIMUM_APP_VERSION`, `test-update.sh`, `test-restore.sh`.

## Reutilización

| Pieza | Acción | Justificación |
|---|---|---|
| `api/openapi.yaml` | UPDATE | fusión del borrador 0.7.0 con la regla de abajo |
| `agenda.domain.Event`, `EventPolicy`, `EventType`, `TimeSlot`, `EventTitle` | UPDATE | rediseño del agregado (R1) y política ampliada (R14) |
| `agenda` `CreateEventService`, `GetEventService`, `PurgeExpiredEventsService`, `AgendaApiAdapter` | UPDATE | tipos, lote de reservas, purga por fin efectivo, participaciones |
| `agenda` `CommunityLock` | REPLACE por `CommunityDirectory` | además del bloqueo, número y estado de la comunidad (R7, R8) |
| `spaces` `BookingRequest`, `Booking`, `RequestForEventService`, `SpacesApiAdapter`, `SpacesApi` | UPDATE | series de eventos, transferencia, cancelación por evento, operaciones nuevas ([contracts/spaces-api.md](./contracts/spaces-api.md)) |
| `spaces` `RoomPolicy` | REUSE tal cual | `Venue` usa `requireAdministrator`; sin renombrar a `PlacePolicy` |
| `spaces` `Room`, `BookingCounter`, `BookingPurgeJob` | REUSE como patrón | `Venue`, `VenueBookingCounter` y purga de `venue_booking` los replican |
| `identity` `ProblemDetailsHandler`, `AgendaProblemHandler`, `SpacesProblemHandler` | UPDATE | códigos nuevos |
| `deploy/sql/apply-erasures.sql` | REUSE sin cambios | ninguna columna nueva con usuarios (regla 13) |
| `deploy/tests/test-restore.sh`, `test-update.sh` | UPDATE | datos de Eucaristía, participantes y reserva de hotel |
| `app/src/lib/api/events-api.ts`, `hooks/events/`, `screens/events/` | UPDATE | lista, detalle, alta y edición por tipo, borrado |
| `app/src/lib/api/venues-api.ts`, `hooks/venues/`, `screens/venues/` | CREATE | gestión de hoteles y restaurantes, siguiendo `rooms` |
| `app/app.json`, `app/package.json`, `backend/src/main/resources/application.yml` | UPDATE | versión 1.1.0 y mínimo por defecto 1.1.0 (R13) |
| `docs/operacion.md` | UPDATE | orden de despliegue: builds 1.1.0 publicadas → `MINIMUM_APP_VERSION=1.1.0` |

## Regla de fusión del contrato

El borrador [contracts/agenda-events.openapi.yaml](./contracts/agenda-events.openapi.yaml) se fusiona en
`api/openapi.yaml` como primera tarea:

1. `servers`, `security` y `securitySchemes` del contrato real; las referencias `../../../api/openapi.yaml#/...` pasan a
   locales.
2. `x-merge.replaces`: se sustituyen `paths./api/events.post`, `paths./api/events/{eventId}.get` y los esquemas
   `EventType`, `CreateEvent` y `Event`. Es el único cambio que rompe (`x-merge.breaking`).
3. Se añaden `GET /api/events`, `PUT` y `DELETE /api/events/{eventId}`, los paths de `/api/venues`, la etiqueta `venues`,
   los parámetros, las respuestas `EventPlaceConflict` y `VenueStateConflict` y los esquemas nuevos. Ningún nombre choca.
   `BookingRequestStatus`, `BookingStatus` y `RoomOccupiedProblem` no cambian.
4. `x-merge.problemCodes` y `validationCodes` se añaden a `Problem.code` y `ValidationProblem.errors[].code`. Se elimina
   `x-merge`.
5. `info.version` 0.6.0 → 0.7.0. Después: Redocly con `api/redocly.yaml`, `./mvnw -B generate-sources` y
   `npm run api:generate`.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principio | Cómo lo cumple el plan | Pre | Post |
|---|---|---|---|
| I. Dominio puro | `Event`, `EventSchedule`, `EventPlace`, `EventContent`, `EventTypeRules`, `EucharistContent`, `Price`, `Venue`, `VenueBooking` en Java puro; `now` y números de comunidad entran como argumentos | PASS | PASS |
| II. Puertos y adaptadores | puertos nuevos en `application.port` (`ListUpcomingEvents`, `EditEvent`, `DeleteEvent`, `CommunityDirectory`, `ConvivenceCalendarLock`, `VenueRepository`, `VenueBookingRepository`…); bloqueo consultivo, JPA, REST y traducción de `23P01` en `infrastructure` | PASS | PASS |
| III. Un módulo por contexto | `agenda → spaces` solo por `SpacesApi` y tipos de su raíz; `agenda → identity` y `spaces → identity` solo por `IdentityApi`; `spaces` no conoce `agenda`; hoteles y restaurantes son de `spaces`; sin tablas compartidas ni FK entre módulos; `ApplicationModules.verify()` | PASS | PASS |
| IV. Tests primero | cada regla de tipo, de titular, de serie y de mes nace de un test de dominio sin Spring; sustitución, exclusión y concurrencia con Testcontainers ([quickstart.md](./quickstart.md) § 2) | PASS | PASS |
| V. Contrato primero | borrador en `contracts/`; primera tarea: fusión y generación; nada generado se edita a mano; el cambio que rompe se declara y se acompaña de `MINIMUM_APP_VERSION` (regla 12, R13) | PASS | PASS |
| VI. Separación en cliente y tokens | llamadas en `lib/api/{events,venues}-api.ts`; reglas de formulario y textos en `lib/events/` y hooks; pantallas solo con tokens de `design-system` y `components/ui` | PASS | PASS |
| VII. Accesible para todas las edades | FR-018: texto ≥ 18 px, objetivos ≥ 48 px, AA, etiquetas, escalado al 200 %, movimiento reducido, claro y oscuro; estado de reserva con texto, no solo color; confirmación de borrado con `AlertDialog` | PASS | PASS |
| VIII. Privacidad por diseño | sin datos personales nuevos ([data-model.md](./data-model.md) § Justificación); `venue_booking` y `event_participant` sin usuarios; aviso en título, cuerpo y lecturas; logs solo con ids, tipo y códigos; purga a un año del fin; anonimización existente (R15) | PASS | PASS |
| IX. Higiene de código | sin comentarios; identificadores en inglés; códigos de error estables → textos en `app/src/i18n/es` | PASS | PASS |

Restricciones adicionales: stack conforme, sin dependencias nuevas, sin secretos, datos de prueba sintéticos.

Reglas de `AGENTS.md`:

- **11 (migraciones compatibles)**: `V11` solo crea tablas, añade `booking.event_id` nula y cambia una restricción única
  por un índice parcial; `V12` relaja `NOT NULL`, amplía el `CHECK` de `type`, añade columnas nulas o con `DEFAULT` y una
  tabla. El backend 0.6.0 arranca (`ddl-auto: validate`) y sigue insertando. Degradación aceptada: su `GET
  /api/events/{id}` responde `500` sobre eventos de tipos nuevos o sin salón; la app 1.0.0 no lista eventos (R16).
- **12 (contrato aditivo)**: no es aditivo. Se sube `MINIMUM_APP_VERSION` a 1.1.0 en el mismo cambio, con la versión de
  la app y el runbook (R13).
- **13 (supresiones y copias)**: cambian columnas de `agenda` y `spaces`. Revisado `apply-erasures.sql`: la única
  referencia a usuarios en estas tablas sigue siendo `event.created_by`, `booking_request.requested_by` y
  `booking_status_change.changed_by`; las tablas nuevas no guardan usuarios, así que no cambia. `test-restore.sh` se
  amplía: Eucaristía sin lugar creada por el usuario suprimido (con participantes), un hotel y su `venue_booking`, y
  comprobación de que se restauran y de que `created_by` queda anonimizado. Su `seed` actual sigue siendo válido
  (columnas nuevas opcionales).

Coherencia con `dominio.md`: «Reserva» pasa a ser ocupación por franja (salón) o por días completos (hotel o
restaurante); la regla de solape se mantiene; el administrador elige comunidad; el moderador opera sobre su comunidad con
la excepción expresa de las Eucaristías en que participa (FR-014). Se actualiza al cerrar.

Desviaciones registradas (no son violaciones):

- Excepción a 001 FR-007 (FR-010): `spaces` cancela por cuenta de `agenda` sin `BookingPolicy`; el endpoint REST de
  cancelación conserva la regla de la 001.
- El tipo del evento no se edita (R1); la spec no lo pide.
- Precio con tope técnico de 99 999,99 € (`numeric(7,2)`), no fijado en la spec.

**Resultado**: sin violaciones. No hace falta *Complexity Tracking*.

## Project Structure

### Documentation (this feature)

```text
specs/007-agenda-eventos/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── agenda-events.openapi.yaml
│   └── spaces-api.md
├── checklists/
│   └── requirements.md
└── tasks.md                # lo genera /speckit.tasks
```

### Source Code (repository root)

```text
api/openapi.yaml                                        # fusión 0.7.0 (rompe: R13)

backend/src/main/resources/
├── application.yml                                     # minimum-app-version 1.1.0
└── db/migration/
    ├── V11__spaces_venues.sql                          # CREATE
    └── V12__agenda_event_types.sql                     # CREATE

backend/src/main/java/io/github/escumartin/neocatecumenal/
├── spaces/
│   ├── SpacesApi.java                                  # + requestSeriesForEvents, bookVenueForEvent, replaceEventBooking,
│   │                                                   #   transferEventBooking, cancelEventBooking, cancelEventSeriesBooking,
│   │                                                   #   eventBookings
│   ├── EventSeriesBookingCommand, VenueBookingCommand, ReplaceEventBookingCommand, EventPlacement,
│   │   EventBookingRef, EventBookingView, EventBookingState, PlaceKind, VenueBookingResult,
│   │   ReplaceResult, CancelOutcome                    # CREATE (raíz exportada)
│   ├── domain/                                         # + Venue, VenueId, VenueName, VenueKind, VenueBooking,
│   │                                                   #   VenueBookingId, VenueBookingStatus, VenueHasActiveBookings,
│   │                                                   #   VenueInactive, VenueNameTaken, VenueOccupied;
│   │                                                   #   MODIFY BookingRequest (series de eventos, transferTo,
│   │                                                   #   cancelOnBehalfOfEvent), Booking (eventId)
│   ├── application/port/in/                            # + CreateVenue, RenameVenue, DeactivateVenue, ListVenues,
│   │                                                   #   BookVenueForEvent, ReplaceEventBooking, CancelEventBooking,
│   │                                                   #   TransferEventBooking, GetEventBookings, PurgeExpiredVenueBookings
│   ├── application/port/out/                           # + VenueRepository, VenueBookingRepository, VenueBookingCounter
│   ├── application/service/                            # un servicio por puerto nuevo; MODIFY SpacesApiAdapter,
│   │                                                   #   RequestForEventService
│   └── infrastructure/
│       ├── in/rest/                                    # + VenuesController, VenuesMapper; MODIFY SpacesProblemHandler
│       ├── out/persistence/                            # + VenueEntity, VenueBookingEntity, repos y adaptadores;
│       │                                               #   MODIFY BookingEntity, BookingRequestPersistenceAdapter
│       └── config/                                     # MODIFY SpacesConfig, BookingPurgeJob (venue_booking)
└── agenda/
    ├── AgendaApi.java                                  # hasEventsFor cuenta participaciones
    ├── domain/                                         # + EventSchedule, EventPlace, EventContent (y variantes),
    │                                                   #   EventTypeRules (y variantes), Readings, ConvivenceBody, Price,
    │                                                   #   SeriesId, VenueId, VenueKind, BookingId, VenueBookingId,
    │                                                   #   EventBookingRef, EditScope, EditOutcome, excepciones nuevas;
    │                                                   #   MODIFY Event, EventPolicy, EventType, EventBookingStatus
    ├── application/port/in/                            # + CreateWordSeries, ListUpcomingEvents, EditEvent,
    │                                                   #   EditSeriesTexts, DeleteEvent; MODIFY CreateEvent, GetEvent,
    │                                                   #   EventDetails, PurgeExpiredEvents
    ├── application/port/out/                           # + CommunityDirectory (sustituye a CommunityLock),
    │                                                   #   ConvivenceCalendarLock; MODIFY EventRepository
    ├── application/service/                            # un servicio por puerto; MODIFY los existentes
    └── infrastructure/
        ├── in/rest/                                    # MODIFY EventsController, EventsMapper, AgendaProblemHandler
        ├── out/identity/                               # MODIFY → IdentityCommunityDirectoryAdapter
        ├── out/persistence/                            # MODIFY EventEntity; + EventParticipantEntity,
        │                                               #   AdvisoryConvivenceCalendarLock
        └── config/                                     # MODIFY AgendaConfig, EventPurgeJob

backend/src/test/java/io/github/escumartin/neocatecumenal/{agenda,spaces}/{domain,application,infrastructure}/

deploy/tests/test-restore.sh, deploy/tests/test-update.sh   # MODIFY (reglas 11 y 13)
docs/operacion.md                                           # MODIFY: orden de despliegue con MINIMUM_APP_VERSION

app/
├── app.json, package.json                              # version 1.1.0
└── src/
    ├── api/schema.d.ts                                 # generado
    ├── lib/api/{events-api,venues-api}.ts              # MODIFY / CREATE
    ├── lib/events/                                     # CREATE: reglas de formulario por tipo, formato de momento y precio
    ├── hooks/events/                                   # + use-upcoming-events, use-update-event, use-delete-event
    ├── hooks/venues/                                   # CREATE
    ├── screens/events/                                 # + agenda-list, event-form (alta y edición por tipo),
    │                                                   #   delete-event-dialog; MODIFY event-details, create-event
    ├── screens/venues/                                 # CREATE: lista y alta/edición/baja
    ├── app/(app)/(tabs)/agenda/                        # index → lista; + [eventId]/editar; ocupación desde la cabecera
    ├── app/(app)/(tabs)/gestion/lugares.tsx            # CREATE
    ├── lib/auth/navigation-permissions.ts              # MODIFY: el registrado ve la agenda
    └── i18n/es/{events,venues,navigation}.ts           # MODIFY / CREATE
```

**Structure Decision**: web-service en `backend/` con `agenda` y `spaces` ampliados y cliente Expo en `app/`. Convención
de `hexagonal-ddd`.

## Decisiones principales

Detalle, alternativas y consecuencias en [research.md](./research.md).

1. **Agregado único `Event` con partes selladas** (R1): un ciclo de vida y un listado; reglas por tipo aisladas. Coste:
   tabla con columnas opcionales por tipo.
2. **Hoteles y restaurantes como agregados propios de `spaces`** (R3, R4): `VenueBooking` `CONFIRMED`/`CANCELLED` con
   exclusión sobre `daterange`; vuelta atrás limpia. Coste: el solape mixto franja/días no existe por construcción y
   habría que unificar tablas si un salón admitiera días.
3. **Transacción local con `SpacesApi` síncrona** (R5): atomicidad real de alta, sustitución, transferencia y borrado.
   Coste: acoplamiento temporal y misma base de datos entre módulos.
4. **Unicidad evento ↔ reserva activa con índices parciales** (R6): permite sustituir y series.
5. **Titular por menor número de comunidad** (R7): determinista, único y visible para el usuario; `transferEventBooking`
   traspasa la reserva del evento en cualquier estado y lugar, así la titular es siempre participante (FR-003).
6. **Participantes en `event_participant`, titular en `event.community_id`** (R8).
7. **Mes de Convivencia con bloqueo consultivo** (R9): evita fallar la migración con duplicados heredados.
8. **Series con una solicitud y `booking.event_id`** (R10): conserva la aprobación por serie de la 001.
9. **`version` en el contrato para la edición concurrente** (R11).
10. **Eventos heredados sin migración de datos** (R12).
11. **Contrato 0.7.0 con `MINIMUM_APP_VERSION` 1.1.0** (R13).

## Criterios de éxito

| Criterio | Cómo se mide | Dónde |
|---|---|---|
| SC-001, SC-002, SC-005 | prueba manual cronometrada y observación | quickstart § 3 |
| SC-003 | Testcontainers: solapes de franja y de días (dentro, fin dentro, envolvente, contiguas) y concurrencia | quickstart § 2 |
| SC-004 | rejilla de días × tipo en dominio | quickstart § 2 |
| SC-006 | matriz de visibilidad con MockMvc | quickstart § 2 |

## Riesgos

- **Versión mínima**: subir `MINIMUM_APP_VERSION` antes de publicar las builds 1.1.0 bloquea a los usuarios móviles.
  Mitigación: orden en `docs/operacion.md` y en quickstart § 4.
- **Vuelta atrás**: el backend 0.6.0 da `500` al abrir por id un evento de tipo nuevo o sin salón (R16).
- **Transacción compartida**: si un día `spaces` tuviera base propia, la atomicidad de R5 pasaría a saga.
- **Renumeración de comunidades**: cambia la titular futura, no la ya fijada (R7).
- **Filas heredadas**: una Palabra o Convivencia heredada en día no válido no se puede editar sin moverla, lo que
  sustituye su reserva y la devuelve a pendiente.

## Desviaciones del diseño

- `SpacesApi.venueKind(UUID)`: operación añadida para validar el tipo de lugar (también en [spaces-api.md](./contracts/spaces-api.md)).
- `participantCommunityIds` sin `minItems` ni `uniqueItems`: el servidor valida `PARTICIPANTS_REQUIRED`, ignora duplicados y se añade `maxItems: 50`.
- `EditEvent` sin scope; la edición de textos de serie (`scope=SERIES`) es el caso de uso aparte `EditSeriesTexts`.
- `scope=SERIES` significa «esta ocurrencia y las posteriores no empezadas» (la API lo limita a título y lecturas de la Palabra semanal; en borrado, conserva las empezadas).
- `ValidationErrors` y `FreeText` viven en el paquete raíz del backend, compartidos entre módulos.
- La reserva de lugar (`VenueBooking`) guarda el inicio real del evento (`starts_at`, V13, nullable: sin valor equivale a las 00:00 de `first_date`); cancelar, reprogramar y traspasar se rechazan cuando ya ha empezado ese instante, no el día.
- Participantes como `@ElementCollection` de `EventEntity`.

## Pendientes fuera del ámbito de este plan

- Al cerrar: `dominio.md` (contexto 4 implementado, reserva por días, estado «confirmada», excepción de FR-014).
- Proponer en la regla 13 que las tablas nuevas de `agenda` y `spaces` quedan cubiertas sin cambios.

## Complexity Tracking

Sin violaciones de la constitución.
