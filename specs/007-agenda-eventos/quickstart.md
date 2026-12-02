# Quickstart: Agenda de eventos

**Feature**: `007-agenda-eventos` | **Plan**: [plan.md](./plan.md) | **Contrato**: [contracts/agenda-events.openapi.yaml](./contracts/agenda-events.openapi.yaml)

Guía de validación de extremo a extremo. El detalle de campos y reglas está en [data-model.md](./data-model.md); aquí solo
qué se ejecuta y qué se espera.

## 1. Requisitos

- Java 25 (`JAVA_HOME`), Docker (Rancher Desktop: `export TESTCONTAINERS_RYUK_DISABLED=true`), Node y `npm ci` en `app/`.
- Contrato fusionado en `api/openapi.yaml` (0.7.0) y código generado: `cd backend && ./mvnw -B generate-sources`,
  `cd app && npm run api:generate`.
- Datos sintéticos: comunidades A (n.º 1), B (n.º 2) y C (n.º 3); un moderador de cada una, un registrado de A y de B, un
  administrador; un salón «Salón 1», un hotel «Hotel ficticio» y un restaurante «Restaurante ficticio».

## 2. Pruebas automáticas (gates)

```bash
cd backend && ./mvnw -B verify
cd app && npm run lint && npm run typecheck && npm test && npx expo export -p web
for t in ../deploy/tests/test-restore.sh ../deploy/tests/test-update.sh; do bash "$t"; done
```

Cobertura mínima esperada:

| Requisito | Nivel | Qué se prueba |
|---|---|---|
| FR-002, FR-002b, FR-003 a FR-006, SC-004 | dominio | rejilla de los 7 días × tipo × modalidad; lugar permitido por tipo; título de Palabra; precio (negativo, 3 decimales, 0, 15.00) |
| FR-007 | dominio | inicio igual o anterior a ahora rechazado; días completos empiezan a las 00:00 |
| FR-005, US4-3, US4-7 | aplicación + Testcontainers | segunda Convivencia del mes rechazada con `existingEventId`; fin de semana 31-ene/1-feb cuenta en enero; dos altas concurrentes del mismo mes → una sola |
| FR-008, FR-009, US2-5 | Testcontainers | sustitución con conflicto deja la reserva anterior intacta; sin conflicto, anterior `CANCELLED` y nueva `PENDING` |
| FR-009 (titular), R7 | dominio + Testcontainers | quitar la titular A de una Eucaristía A, C, B pasa la titularidad a B (n.º 2) en la misma transacción |
| FR-014 (editar) | dominio + MockMvc | moderador de A quita a A de una Eucaristía A+B → `422 OWN_COMMUNITY_REQUIRED`; quitar todas → `422 PARTICIPANTS_REQUIRED`; administrador quita A y queda B → `200`; moderador añade C → `200` |
| FR-003, FR-009 (titular inactiva) | Testcontainers | Eucaristía A+B con solicitud de salón `REJECTED` de titular A; quitar A → la solicitud pasa a titular B sin cambiar de estado |
| FR-009 (hotel o restaurante) | Testcontainers | mover un Paso o una Convivencia de fin de semana a días ocupados de otro hotel o del mismo → `409 VENUE_OCCUPIED` con los días; la `venue_booking` anterior sigue `CONFIRMED` con sus fechas y el evento no cambia |
| FR-010 (empezado) | Testcontainers + MockMvc | borrar un Paso ya empezado → `204`, evento borrado, `cancelEventBooking` devuelve `ALREADY_STARTED` y la `venue_booking` sigue `CONFIRMED`; igual con una Palabra empezada y su solicitud |
| FR-015 (`scope`) | MockMvc | `DELETE` o `PUT` con `scope=SERIES` en un evento sin serie → `422 RECURRENCE_NOT_ALLOWED` |
| FR-010, FR-014 | MockMvc | moderador de B borra una Eucaristía A+B con salón de titular A: reserva `CANCELLED`; moderador de C → `404`; moderador de B por `/api/booking-requests/{id}/cancellation` → `403` |
| FR-011, FR-012, SC-006 | MockMvc | matriz de permisos y visibilidad por rol (registrado, moderador, administrador) y por comunidad |
| FR-013, FR-021, SC-003 | Testcontainers | solapes de días (dentro, envolvente, contiguo sábado-domingo frente a domingo-lunes, mismo día); exclusión concurrente; baja de hotel con reservas confirmadas futuras → `409` con recuento |
| FR-015, US6 | aplicación + Testcontainers | serie de 8 con un conflicto → nada guardado y fecha listada; borrar ocurrencia; borrar serie conserva empezadas; editar lecturas en `OCCURRENCE` y `SERIES`; cambio de fecha → `409 SERIES_SCHEDULE_LOCKED` |
| FR-017 | Testcontainers | purga a un año del fin; anonimización de `created_by` |
| FR-019 | MockMvc | `bookingStatus` y motivo de rechazo en el detalle |
| FR-020 | Testcontainers | fila heredada (Convivencia sin cuerpo ni precio, Palabra en sábado) se lee tal cual; editarla exige las reglas |
| R11 | MockMvc | dos `PUT` con la misma `version` → el segundo `409 CONCURRENT_MODIFICATION` |
| FR-016 | MockMvc con log capturado | ni título, ni cuerpo, ni lecturas en logs |
| Principios I a III | `ArchitectureTest`, `ModularityTest` | dominio puro; `agenda → spaces` solo por la raíz |
| FR-018 | componente (Jest) | etiquetas, roles, objetivos de 48 px y aviso de datos personales en el formulario |
| Regla 11 | `test-update.sh` | backend anterior arranca sobre `V12` con una Eucaristía sin lugar y sirve el resto |
| Regla 13 | `test-restore.sh` | Eucaristía con participantes y reserva de hotel restauradas; `created_by` anonimizado tras supresión |

## 3. Prueba manual (cliente web o Expo Go)

1. Registrado de A abre «Agenda»: ve solo los eventos de A y las Eucaristías con A, por fecha; sin eventos, mensaje
   claro (US1). Cronometrar SC-002 (< 10 s).
2. Moderador de A crea una Palabra un martes en «Salón 1» con lecturas: queda con reserva pendiente. Repetir en sábado o
   con título «misa»: mensaje claro (US2). Cronometrar SC-001 (< 2 min desde el móvil).
3. Editar solo las lecturas: la reserva no cambia. Cambiar la franja a una ocupada: error con la franja en conflicto y
   nada cambia (US2-5).
4. Administrador crea una Eucaristía el sábado con A, B y C y salón (titular A). Moderador de B quita a A: la titular
   pasa a B; los registrados de A dejan de verla (US3, FR-009).
5. Moderador de A crea una Convivencia de fin de semana en el restaurante, 15 €; intentar otra en el mismo mes: error que
   indica la existente (US4).
6. Moderador de B crea un Paso viernes-domingo en el hotel: reserva confirmada. Moderador de C intenta el mismo hotel y
   fechas: error con los días en conflicto (US5). El administrador intenta dar de baja el hotel: bloqueado con recuento.
7. Palabra semanal de 8 semanas; borrar una ocurrencia y luego la serie (US6).
8. Accesibilidad: fuente del sistema al 200 %, tema claro y oscuro, lector de pantalla en lista, detalle y formulario.

## 4. Despliegue

- Publicar antes las builds móviles 1.1.0; después desplegar con `MINIMUM_APP_VERSION=1.1.0` en el `.env` del servidor
  ([docs/operacion.md](../../docs/operacion.md) § cambio de contrato incompatible). Una app 1.0.0 debe mostrar la
  pantalla de actualización.
