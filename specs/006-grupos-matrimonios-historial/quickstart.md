# Quickstart: Grupos aleatorios con matrimonios, mezcla e historial

**Feature**: `006-grupos-matrimonios-historial` | **Plan**: [plan.md](./plan.md)

Guía de validación. El contrato está en [contracts/](./contracts/) y el modelo en [data-model.md](./data-model.md).

## 1. Requisitos

- Java 25, Docker o Rancher Desktop (con `TESTCONTAINERS_RYUK_DISABLED=true`), Node de `app/`.
- Contrato fusionado (0.6.0) y regenerado: `./mvnw -B generate-sources` en `backend/` y `npm run api:generate` en `app/`.

## 2. Pruebas automáticas

| Qué | Cómo | Esperado |
|---|---|---|
| Restricciones duras con opción activada (SC-001) | test de dominio de `UnitDeal` sobre la rejilla M 0..80, matrimonios 0..M÷2, N 2..20, semilla fija | 100 %: cobertura, unicidad, matrimonios enteros, matrimonios por grupo ≤ 1, tamaño mínimo y `unevenSizes` solo si la diferencia es 2 |
| Restricciones duras con opción desactivada (SC-011) | la misma rejilla con `SEPARATE_COUPLES` | 100 %: cónyuges separados, tamaño ≤ 1, casados por grupo ≤ 1 |
| Rotación sin repeticiones (SC-002) | simulación de dominio: 9 solteros, 3 grupos, 4 marcados con purga entre cada uno; 100 semillas; presupuesto solo por iteraciones | 0 repeticiones en las 100 |
| Rotación con 24 (SC-003) | 24 solteros, 6 grupos, 5 marcados; 100 semillas | ≤ 2 repeticiones en ≥ 95 |
| Matrimonios y rotación (SC-004) | 10 matrimonios y 10 solteros, 5 grupos, 4 marcados; 100 semillas | siempre 2 + 2 por grupo; ≤ 4 repeticiones sin cónyuges en ≥ 95 |
| Nunca peor que el uniforme (SC-012) | 1 000 historiales sintéticos; `SearchOutcome.bestCost ≤ baselineCost` y media frente a 1 000 construcciones | 100 % ≤; media menor |
| Equiprobabilidad sin matrimonios ni historial (SC-009) | el test de frecuencias de la 005 contra `CompanionSearch` con historial vacío | < 3 % relativo de 1/N |
| Ciclos (FR-016, US3 escenarios 5, 6 y 8) | tests de `CompanionHistory.replay`: reinicio, «el único que faltaba» borrado, alta posterior, cónyuge excluido, matrimonio deshecho (FR-018), empate de fecha por id | según spec |
| Purga y tope (FR-020) | tests de `HistoryRetention` | el 61.º borra el más antiguo; < 2 integrantes se borra; purgar no cambia las repetidas y un segundo `toPurge` sale vacío |
| Limpieza de vuelta atrás en `community` (R1) | Testcontainers: A casado con B; se simula el traslado del backend anterior (SQL directo: A a otra comunidad con `spouse_id` intacto); después se registra un matrimonio de B con C y otro de A en su nueva comunidad | sin violar `uk_community_member_spouse`; ningún `spouse_id` apunta ya a A ni a B salvo los nuevos vínculos |
| Conciliación horaria en `groups` (R5) | Testcontainers: filas de historial de un hermano borrado sin evento (SQL directo) y de un trasladado; `PurgeUsedDraws.purgeAll` | filas quitadas; repartos con < 2 integrantes borrados; resto intacto |
| Re-marcado (R7) | marcar, borrar el reparto y volver a marcar con la misma ficha | `409 DRAW_EXPIRED`; nada se guarda |
| Movimiento «casado por soltero» (R6) | test de `CompanionSearch` con `SEPARATE_COUPLES` sobre muchas semillas | nunca deja a un cónyuge con el otro |
| Rendimiento de los tests (R6) | las iteraciones fijadas en los tests de SC-002 a SC-004 ejecutadas con 80 hermanos, 20 grupos y 60 repartos | caben en < 1 s en la máquina de CI |
| Ficha (R7) | `AesGcmDrawTickets`: ida y vuelta, alterada, caducada, otra clave, otro usuario, reparto revocado | solo la buena vuelve; las demás → `DRAW_EXPIRED` |
| Tiempo (SC-005) | test de integración con 80 hermanos, 20 grupos y 60 repartos y el presupuesto de producción | respuesta del endpoint < 1,5 s en servidor |
| Persistencia | Testcontainers: `V9`, `V10`, `UsedDrawJpaAdapter`, FK `on delete set null` del cónyuge, bloqueo consultivo | migraciones aplicadas; borrar a un casado deja al otro soltero |
| Borrado y traslado (FR-005, FR-022, FR-023) | `@SpringBootTest` borrando y trasladando a un casado que figura en repartos | otro cónyuge soltero; 0 filas del hermano en `groups_used_draw_member`; resto intacto; en traslado, sin historial en destino |
| Permisos y aislamiento (FR-002, FR-013, FR-019, FR-021, SC-008) | MockMvc con la cadena real: registrado, moderador propio y ajeno, administrador; comunidad desactivada | matriz de 200/201/204/403/404/409 del contrato; sin revelar otra comunidad; en desactivada, el historial lo consultan moderador y administrador, y el matrimonio (`Member.spouse`) solo el administrador (el moderador recibe 409 en `getMember` y `listMembers`, como hoy) |
| Privacidad en logs (FR-025) | log capturado en matrimonio, marcado, borrado de reparto y generación | sin nombres ni pares de ids de cónyuge |
| Arquitectura | `ModularityTest`, `ArchitectureTest` | `groups → community` solo por la raíz; `community` no importa `groups`; dominio puro |
| Restauración (SC-006, regla 13) | `deploy/tests/test-restore.sh` con un casado que figura en dos repartos en las dos ramas (borrado y anonimizado), y con una copia anterior a `V9` cargada con la variante de `load_schema` hasta V8 en orden numérico | tras restaurar: sin filas del hermano, cónyuge con `spouse_id` nulo, resto intacto; con la copia anterior a `V9`, termina sin error y reaplica las supresiones de siempre |
| Cliente | `jest-expo`: `groups-text` con parejas, hook de marcado (estados y descarte de ficha), historial, ficha de gestión | verde |

Gates: `cd backend && ./mvnw -B verify`; `cd app && npm run lint && npm run typecheck && npx expo export -p web`;
`deploy/tests/*.sh`.

## 3. Pruebas manuales

1. Como moderador, registrar un matrimonio en la ficha de un hermano y comprobar que aparece en los dos y no en el
   directorio; intentar casar a uno de ellos con un tercero (mensaje claro); deshacerlo con confirmación (US1, SC-010,
   cronometrar < 1 min).
2. Con 8 matrimonios y 8 solteros y 4 grupos, generar: 2 + 2 por grupo, parejas seguidas con «(matrimonio)» en pantalla
   y en el texto copiado (US2).
3. Con 3 matrimonios y 0 solteros en 2 grupos: aviso de tamaños; desactivar la opción: 3 + 3 sin cónyuges juntos
   (US2 escenario 4, US4).
4. Marcar como usado, volver a pulsar (no se duplica), salir de la pantalla y volver: la opción vuelve activada y no
   hay resultado (US3, US4 escenario 5, SC-007, SC-010).
5. Como registrado: generar sí; no ve «Marcar como usado» ni «Historial».
6. Historial: ver y borrar un reparto con confirmación; el siguiente sorteo ya no lo tiene en cuenta (US5).
7. Copia de datos de un casado que figura en repartos: incluye cónyuge y repartos con compañeros (FR-024).
8. Comunidad desactivada: el administrador ve historial y matrimonios; el moderador ve el historial pero no la ficha
   de hermanos (reglas de la 003); generar, marcar, casar y borrar reparto rechazados con mensaje para todos (FR-021).
9. Accesibilidad: fuente al 200 %, lector de pantalla en el interruptor, el botón de marcado y el borrado del historial;
   modo oscuro (FR-026).
