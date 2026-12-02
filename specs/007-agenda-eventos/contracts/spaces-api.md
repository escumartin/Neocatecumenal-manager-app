# Contrato interno: API pública del módulo `spaces` (007)

Tipos exportados en la raíz `io.github.escumartin.neocatecumenal.spaces`. `agenda` solo usa esto; nada de `domain`,
`application` ni `infrastructure` de `spaces` cruza la frontera. Todas las operaciones se ejecutan dentro de la
transacción del llamante (propagación `REQUIRED`, [research.md](../research.md) R5). `spaces` confía en la autorización
hecha por `agenda` y en la comunidad recibida; no publica eventos de dominio.

## Operaciones

| Operación | Entrada | Resultado | Notas |
|---|---|---|---|
| `requestForEvent` | `EventBookingCommand` (existente) | `EventBookingResult` (existente) | sin cambios |
| `requestSeriesForEvents` | `EventSeriesBookingCommand(roomId, communityId, requestedBy, List<SeriesOccurrence(eventId, date)>, startTime, endTime, recurrenceUntil, reason)` | `EventBookingResult`; `Booked` gana `Map<UUID, UUID> bookingIdsByEvent` (vacío en altas simples) | todo o nada; `Occupied` con todas las fechas |
| `bookVenueForEvent` | `VenueBookingCommand(eventId, venueId, Set<PlaceKind> allowedKinds, communityId, firstDate, lastDate)` | `VenueBookingResult`: `VenueBooked(venueBookingId)` \| `VenueOccupied(List<LocalDate> dates)` \| `VenueUnavailable(NOT_FOUND \| INACTIVE \| KIND_NOT_ALLOWED)` | nace `CONFIRMED` |
| `replaceEventBooking` | `ReplaceEventBookingCommand(eventId, Optional<EventBookingRef> current, Optional<EventPlacement> next, communityId, changedBy, reason)` | `ReplaceResult`: `Replaced(Optional<EventBookingRef>)` \| `Occupied(...)` \| `VenueOccupied(...)` \| `RoomUnavailable(...)` \| `VenueUnavailable(...)` | cancela `current` (si no ha empezado), *flush*, crea `next`; conflicto → el llamante aborta y el *rollback* lo deshace todo |
| `transferEventBooking` | `EventBookingRef`, `UUID newCommunityId` | `void` | en cualquier estado (también `REJECTED` y `CANCELLED`), salón, hotel o restaurante; no cambia el estado: la titular de la reserva de una Eucaristía es siempre participante (FR-003) |
| `cancelEventBooking` | `EventBookingRef`, `UUID changedBy` | `CancelOutcome`: `CANCELLED` \| `ALREADY_STARTED` \| `NOT_ACTIVE` | solo la ocurrencia del evento si es de serie |
| `cancelEventSeriesBooking` | `EventBookingRef` de la serie, `UUID changedBy` | `CancelOutcome` | conserva lo empezado (001 `cancel`) |
| `venueKind` | `UUID venueId` | `Optional<PlaceKind>` | `HOTEL` o `RESTAURANT`; vacío si no existe; agenda valida el tipo de lugar sin cargar la reserva |
| `eventBookings` | `Collection<EventBookingRef>` | `Map<EventBookingRef, EventBookingView>` | en lote para listados |
| `bookingRequestStatus` | `UUID` | `Optional<BookingRequestState>` | existente; queda para compatibilidad interna |
| `hasBookingRequestsFor` | `UUID communityId` | `boolean` | ahora también cuenta `venue_booking` |

## Tipos

```text
PlaceKind            ROOM | HOTEL | RESTAURANT
EventPlacement       sealed: RoomSlot(roomId, date, startTime, endTime)
                             | VenueDays(venueId, Set<PlaceKind> allowedKinds, firstDate, lastDate)
EventBookingRef      sealed: RoomBookingRef(bookingRequestId, Optional<bookingId>)
                             | VenueBookingRef(venueBookingId)
EventBookingView     (EventBookingState state, Optional<String> rejectionReason, PlaceKind placeKind,
                      UUID placeId, String placeName, UUID holderCommunityId)
EventBookingState    PENDING | APPROVED | REJECTED | CANCELLED | CONFIRMED
```

- El estado de una ocurrencia de serie es el de su `booking`; el motivo de rechazo, el de su solicitud.
- `placeName` es el nombre vigente del salón, hotel o restaurante, aunque esté dado de baja; no es dato personal.
- Ningún tipo expone entidades de dominio ni JPA de `spaces`.

## Invariantes que garantiza `spaces`

- Nunca dos reservas activas solapadas en el mismo lugar (SC-003): exclusión GiST por tabla y consulta previa para
  informar (fechas y franjas en salones, días en hoteles y restaurantes).
- Un salón solo admite franjas y un hotel o restaurante solo días completos (FR-002b, R3).
- Como mucho una reserva activa por evento (índices únicos parciales, R6).
