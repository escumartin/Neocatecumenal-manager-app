# Research: Agenda de eventos

**Feature**: `007-agenda-eventos` | **Fecha**: 2026-12-02 | **Plan**: [plan.md](./plan.md) | **Spec**: [spec.md](./spec.md)

Fuentes: `spec.md`, constitución 1.0.0, `dominio.md`, plan y modelo de datos de la 001, código actual de `agenda` y
`spaces`, migraciones `V3`, `V4` y `V10`, `api/openapi.yaml` 0.6.0, `deploy/sql/apply-erasures.sql` y
`deploy/tests/test-restore.sh`. No quedan `NEEDS CLARIFICATION`.

## R1. Modelado de los cuatro tipos de evento

**Contexto**: Eucaristía, Palabra, Convivencia y Paso comparten título, momento, lugar, reserva, creador, borrado y
retención, pero cada uno tiene reglas de día, de lugar y campos propios. Hay filas heredadas de la 001 que no cumplen
las reglas nuevas (FR-020).

**Opciones**:

1. **Herencia**: una clase de agregado por tipo (`Eucharist`, `Word`, `Convivence`, `Passage`). Pro: cada invariante en
   su clase. Contra: listar, autorizar, borrar, purgar y anonimizar se repiten o necesitan un `switch` por tipo en cada
   servicio; el repositorio devuelve una jerarquía y el mapeo JPA (herencia de tabla única) mete anotaciones de
   discriminador o un mapeo a mano por tipo.
2. **Un `Event` con tipo y atributos opcionales**: Pro: trivial de persistir. Contra: las reglas se convierten en `if`
   sobre nulos dispersos; nada impide en compilación un Paso con lecturas.
3. **Un agregado `Event` con tipo inmutable y partes selladas** (elegida): campos comunes en `Event`; lo variable en tres
   value objects sellados: `EventSchedule` (`SingleDay(date, slot)` | `FullDays(startDate, endDate)`), `EventPlace`
   (`NoPlace` | `RoomPlace(roomId)` | `VenuePlace(venueId, kind)`) y `EventContent` (`EucharistContent(participants,
   holder)` | `WordContent(readings, seriesId?)` | `ConvivenceContent(body, price)` | `PassageContent`). Las reglas de
   cada tipo viven en `EventTypeRules`, una implementación sellada por tipo, que valida la combinación al crear y al
   editar.

**Decisión**: opción 3. Un único ciclo de vida (crear, editar, borrar, purgar) y una sola consulta de listado, con las
reglas de cada tipo encapsuladas y probadas por separado. El tipo no cambia al editar: para cambiarlo se borra y se crea
otro (la spec no pide cambiar el tipo; editar un Paso a Palabra mezclaría dos flujos de reserva distintos).

**Consecuencias**: persistencia en una sola tabla `event` con columnas opcionales por tipo, sin `CHECK` de reglas de
negocio (las filas heredadas no las cumplen). `Event.restore` no valida reglas de tipo; `create` y `edit` sí (FR-020).
Riesgo: el mapeo fila → partes selladas debe tolerar filas heredadas incompletas (`ConvivenceContent` con cuerpo y precio
ausentes solo vía `restore`).

## R2. Momento del evento y «posterior al momento actual»

**Decisión**: `SingleDay(date, TimeSlot)` para Eucaristía, Palabra y Convivencia de un día; `FullDays(startDate,
endDate)` para Convivencia de fin de semana y Paso. Inicio efectivo: `date + slot.start` o `startDate 00:00`; fin
efectivo: `date + slot.end` o `endDate + 1 día 00:00` (FR-007). En `Europe/Madrid` con el `Clock` existente.

- Convivencia: sin `endDate` es de un día (domingo); con `endDate` es de fin de semana (sábado → domingo siguiente).
- Paso: `startDate` viernes o sábado y `endDate` el domingo siguiente (2 o 3 días).
- Consecuencia: un evento de días completos solo se crea o edita con `startDate` ≥ mañana.

**Alternativa descartada**: un `startDateTime`/`endDateTime` genérico; obliga a inventar horas para días completos y
complica las reglas de día.

## R3. Hoteles y restaurantes en Espacios

**Contexto**: FR-013 pide alta, edición y baja de hoteles y restaurantes, con reserva por días completos y estado
«confirmada». La 001 solo tiene `Room` y `BookingRequest` con franjas.

**Opciones**:

1. **`room.kind`** (`ROOM`, `HOTEL`, `RESTAURANT`) y reservas de días en `booking_request`/`booking` con horas nulas y
   estado `CONFIRMED`. Pro: una sola tabla de lugares y una sola restricción de exclusión. Contra: rompe la vuelta atrás
   (regla 11): el backend anterior listaría hoteles como salones en `/api/rooms`, leería `start_time` nulos (`TimeSlot`
   no admite nulos) y `CONFIRMED` (`valueOf` falla) en el listado de solicitudes; además mezcla dos ciclos de vida (con y
   sin aprobación) en el mismo agregado.
2. **Agregados nuevos `Venue` y `VenueBooking`** en `spaces`, tablas `venue` y `venue_booking` (elegida). Pro: el backend
   anterior no las ve; cada agregado con su ciclo de vida (`VenueBooking`: `CONFIRMED` → `CANCELLED`); `BookingRequest`
   no cambia. Contra: dos listados de lugares y dos restricciones de exclusión.

**Decisión**: opción 2. El «Lugar» del glosario es la unión `Room | Venue`; el contrato lo expone como `place` con
`kind` (`ROOM`, `HOTEL`, `RESTAURANT`).

**Consecuencias**: el solape mixto de FR-013 («una por días completos y una por franja en el mismo lugar») no puede darse
por construcción: un salón solo admite franjas y un hotel o restaurante solo días completos (FR-002b). Se prueba que un
`Venue` no acepta franja y un `Room` no acepta días. Si un día un salón admitiera días completos, habría que unificar en
una sola tabla con `tsrange`; queda anotado como riesgo.

## R4. Estado «confirmada» y reservas por días completos

**Decisión**:

- `VenueBooking(id, venueId, communityId, eventId, startsAt, lastDate, status)` con `VenueBookingStatus` `CONFIRMED` |
  `CANCELLED`. Nace `CONFIRMED` (sin aprobación) y solo se cancela si no ha empezado (`startsAt > now`).
- Garantía de no solape: restricción de exclusión GiST `venue_id WITH =, period WITH &&` con `period daterange
  [first_date, last_date]` generado, parcial sobre `CONFIRMED`; consulta previa que devuelve los días en conflicto
  (US5-2). `23P01` → `VenueOccupied(dates = [])`, como `ROOM_OCCUPIED` en la 001.
- «Reserva activa» (FR-013): `PENDING`, `APPROVED` (salones) o `CONFIRMED` (hoteles y restaurantes). La baja de un
  `Venue` cuenta las `CONFIRMED` con `lastDate >= hoy` (FR-021) con el mismo bloqueo de fila que `Room` (R10 de la 001).
- El evento expone `bookingStatus` con un enum nuevo `EventBookingStatus` (`PENDING`, `APPROVED`, `REJECTED`,
  `CANCELLED`, `CONFIRMED`). `BookingRequestStatus` y `BookingStatus` del contrato no cambian: ninguna solicitud de salón
  llega a `CONFIRMED`.

**Alternativa descartada**: añadir `CONFIRMED` a `BookingRequestStatus`; ensancharía un enum que leen pantallas de la 001
que nunca lo verán.

## R5. Atomicidad de alta, sustitución y borrado entre Agenda y Espacios

**Contexto**: FR-008, FR-009 y FR-010 exigen que evento y reserva cambien juntos o nada; la sustitución debe excluir la
reserva propia del solape y la titularidad debe cambiar en la misma operación.

**Opciones**:

1. **Llamada síncrona a `SpacesApi` dentro de la transacción del caso de uso de `agenda`** (elegida): misma base de datos,
   propagación `REQUIRED`; es el patrón vigente de `CreateEventService`.
2. **Eventos de dominio y saga** (`EventRescheduled` → `spaces` reacciona, compensación si falla): desacopla, pero deja
   ventanas en que el evento ha cambiado y la reserva no, contradice «no cambia nada» y obliga a un registro de
   publicaciones que el proyecto no tiene.
3. **Outbox con reintentos**: consistencia eventual garantizada, pero el usuario no sabría en la respuesta si el lugar
   estaba libre (US2-3, US5-2 piden informar en el acto).

**Decisión**: opción 1. `spaces` ofrece operaciones de alto nivel para que `agenda` no orqueste pasos internos:

- `replaceEventBooking(current, next)`: dentro de `spaces`, cancela la reserva actual, hace *flush* y crea la nueva; la
  comprobación previa de conflictos ignora la reserva de ese evento y la restricción de exclusión es la garantía final.
  Si hay conflicto devuelve `Occupied`/`VenueOccupied` y `agenda` lanza su excepción de dominio: el *rollback* de la
  transacción común restaura la reserva anterior.
- `transferEventBooking(ref, newCommunity)`: cambia la comunidad titular sin cambiar estado (no pasa a pendiente), en cualquier estado de la reserva (también rechazada o cancelada) y para salón, hotel o restaurante, de modo que la titular es siempre participante (FR-003). Se descarta guardar un `bookingCommunityId` propio en el evento: duplicaría la titularidad en dos módulos.
- `cancelEventBooking(ref, cancelledBy)` y `cancelEventSeriesBooking(ref, cancelledBy)`: cancelan solo lo no empezado.

`spaces` confía en la autorización hecha por `agenda` (como `requestForEvent` hoy). Así se implementa la excepción de
FR-010 a 001 FR-007 sin abrir otra vía: el endpoint REST de cancelación de `spaces` sigue exigiendo la comunidad de la
solicitud.

**Consecuencias**: `agenda` y `spaces` comparten transacción y base; si un día se separan bases, habría que pasar a la
opción 2. El adaptador `SpacesApiAdapter` ya captura la carrera (`RoomOccupied` del `save`) y la convierte en resultado;
tras ella la transacción queda solo para *rollback*, y `agenda` siempre aborta en ese caso.

## R6. Unicidad del vínculo evento ↔ reserva

**Contexto**: `booking_request.event_id` es `UNIQUE` (V3) y `event.booking_request_id` es `UNIQUE` (V4). La sustitución
deja dos solicitudes del mismo evento (la cancelada y la nueva) y una serie tiene una solicitud para varios eventos.

**Decisión**:

- `booking_request.event_id`: se sustituye la restricción única por un índice único parcial `WHERE status IN ('PENDING',
  'APPROVED')`. La solicitud cancelada conserva su `event_id` para el historial.
- Series: la solicitud de serie lleva `event_id` nulo; cada ocurrencia `booking` gana `event_id` (nulo en reservas sin
  evento), con índice único parcial sobre las activas. El evento guarda `booking_request_id` (la serie) y `spaces`
  resuelve la ocurrencia por `booking.event_id`.
- `event.booking_request_id` deja de ser único (varias ocurrencias apuntan a la misma serie) y pasa a admitir nulos.

**Alternativa descartada**: una solicitud por ocurrencia; rompería la aprobación por serie entera de la 001.

## R7. «Primera participante restante» (FR-009)

**Contexto**: al quitar de una Eucaristía a la comunidad titular de su reserva, la titularidad pasa a «la primera
participante restante». El critic pidió un orden determinista.

**Opciones**:

1. **Número de comunidad ascendente** (elegida). Pro: determinista, único (`CommunityRef.number` es único en
   `identity`), con sentido para los usuarios (la 1.ª comunidad es la más antigua) y coincide con el orden de
   `listCommunities`, así que la pantalla puede anunciarlo. Contra: requiere leer el número vía `IdentityApi.community`
   en la edición.
2. **Orden de incorporación a la Eucaristía**: determinista pero opaco para el usuario y obliga a guardar una posición.
3. **Orden de UUID**: determinista pero arbitrario.

**Decisión**: opción 1. Regla de dominio `EucharistContent.nextHolder(numbersById)`: entre las participantes restantes,
la de menor número de comunidad, leído en el momento de la edición (también si está desactivada). La misma regla fija la
titular de una Eucaristía sin salón (columna `event.community_id` no nula).

**Consecuencias**: si el administrador renumera comunidades, la siguiente transferencia usa el número vigente; no se
recalcula la titularidad de eventos ya guardados.

## R8. Participantes de la Eucaristía

**Decisión**: tabla `event_participant(event_id, community_id)` solo para Eucaristías; `event.community_id` pasa a
significar la comunidad titular (la propietaria en los demás tipos) y siempre está entre las participantes. Visibilidad y
autorización: `community_id = :c OR EXISTS participante :c`. Comunidades nuevas añadidas: deben existir y estar activas
(`COMMUNITY_NOT_FOUND`, `COMMUNITY_DEACTIVATED`, códigos ya existentes).

**Alternativa descartada**: array `uuid[]` en `event`; no indexa bien la consulta por comunidad ni se mapea limpio en JPA.

**Consecuencia**: `AgendaApi.hasEventsFor(communityId)` (guardia de borrado de comunidad) cuenta también participaciones.

## R9. Una Convivencia por comunidad y mes natural (FR-005)

**Opciones**:

1. Índice único `(community_id, mes)` parcial para `CONVIVENCE`: la migración fallaría si producción ya tiene dos
   Convivencias heredadas en el mismo mes (la 001 no lo impedía) y no podría contar el mes de inicio sin columna
   derivada.
2. **Comprobación en el servicio con bloqueo consultivo de transacción** (elegida): puerto
   `ConvivenceCalendarLock.lock(communityId, YearMonth)` implementado con `pg_advisory_xact_lock` sobre una clave
   derivada; después, consulta de existencia excluyendo el propio evento.
3. Aislamiento `SERIALIZABLE` en ese caso de uso: correcto pero con reintentos y más superficie de error.

**Decisión**: opción 2. Mes = mes de `startDate`/`date` (US4-7). Al editar se bloquea el mes nuevo. Filas heredadas
duplicadas se respetan; editar una de ellas exige la regla (FR-020) y falla con `CONVIVENCE_MONTH_TAKEN`.

## R10. Series de Palabras (FR-015, US6)

**Decisión**:

- Alta: `agenda` genera un `seriesId` y un `EventId` por fecha (`WeeklyRecurrence` de la 001: fecha fin obligatoria,
  ≤ 1 año, ≤ 53 ocurrencias) y llama a `SpacesApi.requestSeriesForEvents` con la lista `(eventId, date)`. Todo o nada: si
  alguna ocurrencia choca, `Occupied` con todas las fechas en conflicto y no se guarda nada (US6-2).
- Borrar ocurrencia: borra ese evento y cancela su ocurrencia (`cancelBooking` de la 001). Borrar serie: borra los
  eventos de la serie con inicio posterior a ahora y cancela la serie (`cancel` de la 001, que conserva lo empezado).
- Editar textos: `scope=OCCURRENCE` (solo ese evento) o `scope=SERIES` (ese y todos los futuros de la serie). Cambiar
  fecha, franja o salón en un evento con serie → `409 SERIES_SCHEDULE_LOCKED`.

## R11. Edición concurrente

**Decisión**: columna `event.version` con bloqueo optimista; el cliente envía la `version` leída en `UpdateEvent` y el
servidor responde `409 CONCURRENT_MODIFICATION` (código existente) si no coincide. Gana el primero (Edge Cases).
**Alternativa descartada**: `If-Match`/`ETag`; el contrato no los usa en ningún otro sitio.

## R12. Eventos heredados de la 001 (FR-020)

**Decisión**: sin migración de datos. Las columnas nuevas o relajadas admiten nulos y las filas existentes se leen tal
cual (Palabra sin lecturas, Convivencia sin cuerpo ni precio o en día no válido). `Event.edit` valida el estado final
completo con las reglas vigentes, no solo los campos cambiados: una Palabra heredada en sábado no se guarda hasta moverla
a un día laborable (lo que sustituye su reserva, R5). No hay `CHECK` de reglas de negocio en la tabla.

**Alternativa descartada**: migrar y corregir filas (inventar lecturas o precio); falsea datos y la spec pide mostrarlas
tal cual.

## R13. Contrato: evolución en el sitio y versión mínima de la app

**Contexto**: el `Event` actual exige `roomId`, `startTime`, `endTime`, `bookingRequestId` y `bookingStatus`; una
Eucaristía sin lugar o un Paso no los tienen. Además FR-004 exige lecturas, que la app 1.0.0 no envía al crear.

**Opciones**:

1. **Recurso nuevo** (`/api/agenda-events`) dejando `/api/events` como está. Contra: el `POST /api/events` heredado
   tendría que aceptar Palabras sin lecturas (viola FR-004) o rechazarlas (rompe igualmente la app 1.0.0); dos recursos
   para la misma entidad.
2. **Evolución de `/api/events`** con operaciones nuevas y propiedades opcionales, y subida de `MINIMUM_APP_VERSION`
   (elegida, regla 12).

**Decisión**: opción 2. Cambios que rompen a la app 1.0.0: `Event.roomId`, `startTime`, `endTime`, `bookingRequestId` y
`bookingStatus` dejan de ser obligatorios; `bookingStatus` pasa a `EventBookingStatus`; `EventType` gana `EUCHARIST` y
`PASSAGE`; el alta exige campos nuevos según el tipo. En el mismo cambio: `app.json`/`package.json` a `1.1.0`, valor por
defecto `service.minimum-app-version` a `1.1.0` y paso del runbook para fijar `MINIMUM_APP_VERSION=1.1.0` en el `.env`
del servidor al desplegar. `info.version` 0.6.0 → 0.7.0.

**Consecuencias**: las apps 1.0.0 muestran la pantalla de actualización tras el despliegue; la web se actualiza con el
propio despliegue. Riesgo: si las builds móviles 1.1.0 no están publicadas antes de subir el mínimo, los usuarios móviles
quedan bloqueados; el runbook ordena publicar primero.

## R14. Autorización y consulta del registrado

**Decisión**: `EventPolicy` se amplía:

- Leer: registrado y moderador, eventos con su comunidad como titular o participante; administrador, cualquiera (en el
  listado, los de la comunidad elegida, `communityId` obligatorio para él).
- Gestionar: moderador, eventos de su comunidad o Eucaristías en que participa (FR-012, FR-014); administrador, todos.
- Eucaristía: el moderador no puede quitar su propia comunidad (`OWN_COMMUNITY_REQUIRED`); siempre ≥ 1 participante.
- Fuera de alcance para quien no puede verlo: `404` (no filtra existencia), como `GetEventService` hoy.
- La respuesta lleva `canManage` calculado en el servidor para que el cliente no replique las reglas.

El listado devuelve los próximos (fin efectivo > ahora) ordenados por inicio efectivo, paginado como
`listBookingRequests`.

## R15. Privacidad y retención

**Decisión**: ningún dato personal nuevo. `venue_booking` y `event_participant` no guardan usuarios. Los textos libres
(título, cuerpo, lecturas) llevan aviso en pantalla (FR-016) y nunca se escriben en logs (solo ids, tipo y códigos).
Purga de eventos a un año del fin (`coalesce(end_date, event_date)`) y de `venue_booking` a un año de `last_date`.
Anonimización de `event.created_by` sin cambios. Base legal: interés legítimo (FR-017).

## R16. Regla 11: vuelta atrás al backend 0.6.0

| Cambio | Efecto con el backend anterior | Valoración |
|---|---|---|
| Columnas nuevas de `event` nulas o con `DEFAULT` | `ddl-auto: validate` no comprueba columnas extra; sus `INSERT` siguen valiendo | compatible |
| `event.room_id`, `booking_request_id`, `start_time`, `end_time` admiten nulos; `CHECK` de `type` ampliado | sus filas siguen cumpliendo | compatible |
| Filas `EUCHARIST`/`PASSAGE` o sin salón | su `GET /api/events/{id}` sobre esas filas da `500` (enum y `requireNonNull`) | degradación aceptada: la app 1.0.0 no lista eventos y solo llega por id a los suyos |
| `venue`, `venue_booking`, `event_participant`, `booking.event_id` | no las conoce | compatible |
| Índice único parcial en `booking_request.event_id` | no depende de la restricción | compatible |

`deploy/tests/test-update.sh` cubre la vuelta atrás; se añade a sus datos una Eucaristía sin lugar para comprobar que el
backend anterior arranca y sirve el resto.

## R17. Cliente

**Decisión**: la pestaña `agenda` pasa a ser el listado de próximos eventos (todos los roles); la ocupación de salones
queda accesible desde su cabecera para moderador y administrador. Formulario por tipo con campos condicionales en
`lib/events/` (reglas de día y lugar para mensajes tempranos; el servidor manda), detalle con estado de reserva y motivo,
edición con alcance de serie, borrado con `AlertDialog`, gestión de hoteles y restaurantes en `gestion/lugares`. Tokens
de `design-system` y componentes de `components/ui` existentes; textos en `i18n/es`.
