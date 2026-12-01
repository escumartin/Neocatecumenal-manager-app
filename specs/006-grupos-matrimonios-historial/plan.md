# Implementation Plan: Grupos aleatorios con matrimonios, mezcla e historial

**Branch**: `feat/006-grupos-matrimonios-historial` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `specs/006-grupos-matrimonios-historial/spec.md`

## Summary

Evoluciona la 005: el moderador y el administrador registran qué hermanos forman matrimonio; al generar, los matrimonios
no se separan (o se separan a propósito), los grupos mezclan matrimonios y solteros con tamaños mínimos, y el reparto
evita repetir compañeros según el historial de repartos marcados como usados, que el moderador y el administrador
consultan y corrigen.

Enfoque técnico:

- Matrimonio en `community`, columna `spouse_id` simétrica en `community_member` con FK `on delete set null`, única y
  sin autovínculo; llega a `groups` por `RosterMember.spouseId` (R1, R2).
- Historial en `groups`, tablas propias `groups_used_draw` y `groups_used_draw_member` (solo ids de hermano y número de
  grupo; nombres resueltos al leer). Borrado y traslado llegan por eventos síncronos `MemberDeleted` y
  `MemberTransferred` de la raíz de `community`, más una tarea horaria de conciliación y purga (R3, R4, R5).
- Algoritmo en dominio puro: construcción aleatoria que cumple las restricciones duras (y es el «sorteo uniforme» de
  referencia), búsqueda local con reinicios sobre el coste lexicográfico `(repeticiones, recencia)` y presupuesto de
  1 s; `RandomGenerator` y reloj inyectados; sin historial se devuelve la construcción, que conserva la
  equiprobabilidad de la 005 (R5, R6).
- Marcar como usado con una ficha opaca AES-GCM emitida al generar, solo a quien puede marcar; nada del reparto no
  marcado se guarda en el servidor (R7).
- Contrato aditivo 0.5.0 → 0.6.0, sin subir `MINIMUM_APP_VERSION` (R8); copia de datos compuesta en el cliente (R9);
  supresiones reaplicadas en la restauración (R10); aviso de datos ampliado en el cliente (R11).

## Technical Context

**Language/Version**: Java 25 (backend); TypeScript strict (cliente)

**Primary Dependencies**:

- Backend: Spring Boot 4, Spring Modulith 2.2, Spring Data JPA, Flyway (existentes). Sin dependencias nuevas:
  `javax.crypto` (AES-GCM), `SecureRandom`, `RandomGenerator`.
- Generación: `openapi-generator-maven-plugin` existente; `RandomGroupsApi` (implementada por `groups`) gana marcar,
  listar, borrar y `exportMemberUsedRandomGroups`, con la etiqueta `random-groups` aunque su ruta cuelgue de
  `/api/members`; `MembersApi` (implementada por `community`) gana `registerMarriage` y `dissolveMarriage`.
- Cliente: Expo, Expo Router, NativeWind, React Native Reusables (`SwitchRow`, `AlertDialog`, `ListRow` existentes),
  `openapi-fetch`. Sin dependencias nuevas.

**Storage**: PostgreSQL 18. `V9__community_spouse.sql` (columna) y `V10__groups_used_draw.sql` (dos tablas), ambas
aditivas ([data-model.md](./data-model.md)).

**Testing**:

- JUnit 5 y AssertJ sin Spring: `UnitDeal` (rejillas SC-001 y SC-011), `CompanionHistory`, `HistoryRetention`,
  `CompanionSearch` (SC-002, SC-003, SC-004, SC-012 con semillas y presupuesto por iteraciones; SC-009), `Marriage`,
  servicios con puertos falsos.
- Testcontainers: migraciones, adaptadores JPA, FK del cónyuge, eventos de borrado y traslado de extremo a extremo,
  tiempo de SC-005.
- MockMvc con la cadena real: matriz de permisos, aislamiento, desactivada, `no-store`, logs capturados.
- `ModularityTest` y `ArchitectureTest` (se retira `groupsHasNoPersistence`).
- Rendimiento: las iteraciones fijadas en los tests caben en < 1 s con 80 hermanos, 20 grupos y 60 repartos.
- `deploy/tests/test-restore.sh` ampliado.
- Cliente: `jest-expo` y Testing Library.

**Target Platform**: servidor Linux (JVM) y cliente Expo web, iOS y Android

**Project Type**: web-service + cliente móvil/web

**Performance Goals**: generación con 80 hermanos, 20 grupos y 60 repartos en < 1,5 s en servidor (presupuesto de
búsqueda 1 s) para cumplir SC-005 (< 3 s desde pulsar); listados de historial < 300 ms.

**Constraints**:

- Restricciones duras antes que coste (FR-007 a FR-011); coste nunca peor que la construcción de esa generación (FR-017).
- Nada de repartos no marcados en el servidor (FR-015, SC-007); ficha solo en memoria del cliente.
- Sin nombres ni pares de cónyuges en logs ni mensajes de error (FR-025).
- Borrado de un hermano atómico con su rastro en `groups` (FR-022).
- Migraciones compatibles con el backend anterior (regla 11); contrato aditivo (regla 12); supresiones en la
  restauración (regla 13).

**Scale/Scope**:

- Backend: `community` (columna, servicio de dominio, 2 casos de uso, 2 eventos, API raíz ampliada); `groups`
  (persistencia, 6 casos de uso nuevos, ficha, tarea programada, algoritmo nuevo); 2 migraciones.
- Contrato: 5 operaciones nuevas y 3 esquemas ampliados.
- Cliente: 2 rutas nuevas (`gestion/hermanos/conyuge`, `comunidad/historial`), cambios en grupos, ficha de gestión y
  copia de datos; textos en `i18n/es`.

## Dependencies

- **`005-grupos-aleatorios`** (implementada): `groups`, `POST /api/random-groups`, pantalla de grupos. Se amplía.
- **`003-comunidades-hermanos`** (implementada): `Member`, borrado, traslado, copia de datos, aviso de contacto.
  Gana el matrimonio y los eventos.
- **`002-identity-access`** (implementada): sesión y roles. Sin cambios.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principio | Cómo lo cumple el plan | Pre | Post |
|---|---|---|---|
| I. Dominio puro | `Marriage`, `UnitDeal`, `CompanionHistory`, `CompanionSearch`, `HistoryRetention`, `DrawCost`, `SearchBudget` y `PendingDraw` en Java puro; aleatoriedad y tiempo por `RandomGenerator` y `LongSupplier`; el cifrado de la ficha queda fuera, tras el puerto `DrawTickets` | PASS | PASS |
| II. Puertos y adaptadores | puertos nuevos en `application.port` (`MarkDrawUsed`, `ListUsedDraws`, `DeleteUsedDraw`, `ListMemberUsedDraws`, `ForgetMember`, `PurgeUsedDraws`, `UsedDrawRepository`, `DrawTickets`, `RegisterMarriage`, `DissolveMarriage`, `CommunityEvents`); JPA, AES-GCM, REST, eventos y tarea programada en `infrastructure` | PASS | PASS |
| III. Un módulo por contexto | el matrimonio es de `community` (gestión de hermanos); el historial, de `groups`; `groups → community` solo por la raíz (`CommunityApi`, `RosterMember`, eventos); `community` no importa `groups`; sin tablas compartidas ni FK entre módulos; `ApplicationModules.verify()` | PASS | PASS |
| IV. Tests primero | cada regla (restricciones duras, ciclos, coste, purga, tope, ficha, permisos) nace de un test de dominio sin Spring; los SC de calidad se prueban con semillas y presupuesto por iteraciones, sin depender del reloj; [quickstart.md](./quickstart.md) § 2 | PASS | PASS |
| V. Contrato primero | borrador [contracts/random-groups-history.openapi.yaml](./contracts/random-groups-history.openapi.yaml); primera tarea: fusión 0.6.0 y generación; nada generado se edita a mano; solo aditivo (R8) | PASS | PASS |
| VI. Separación en cliente y tokens | llamadas en `lib/api/{random-groups-api,members-api}.ts`; lógica en `lib/groups/` y `hooks/groups/` (marcado, historial) y `hooks/members/` (matrimonio); pantallas solo con tokens de `design-system` y componentes de `components/ui` | PASS | PASS |
| VII. Accesible para todas las edades | interruptor con etiqueta y estado, botones de 48 px, matrimonio identificado por texto «(matrimonio)» y no por color, aviso de tamaños en texto, confirmaciones con `AlertDialog`, escalado al 200 %, claro y oscuro, estados con `StateView` (FR-026) | PASS | PASS |
| VIII. Privacidad por diseño | cada dato justificado en [data-model.md](./data-model.md) § Datos personales; solo ids en el historial, sin nombres copiados ni quién marcó; acceso solo moderador y administrador; borrado atómico por evento, conciliación horaria y reaplicación en la restauración; copia de datos completa (R9); aviso ampliado con base legal art. 9.2.d (R11); logs sin nombres ni vínculos; ficha cifrada y caducada, sin guardar repartos no marcados | PASS | PASS |
| IX. Higiene de código | sin comentarios; identificadores en inglés; textos en `app/src/i18n/es/{groups,members}.ts`; códigos de error estables | PASS | PASS |

Restricciones adicionales: stack conforme, sin dependencias nuevas, sin secretos nuevos (la clave de la ficha se genera
en memoria al arrancar), datos de prueba sintéticos.

Reglas de `AGENTS.md`:

- **11**: `V9` añade una columna nula con FK simple (no compuesta, para no romper el traslado del backend anterior) y
  `V10` añade tablas que el backend anterior no toca. La vuelta atrás funciona; los restos se neutralizan al leer y se
  limpian así: el vínculo cruzado, en `community` al escribir (al registrar o deshacer un matrimonio se anulan antes
  todos los `spouse_id` que apuntan a los implicados); las filas de historial de hermanos borrados o trasladados sin
  evento, en la tarea horaria de `groups` (`removeMembersNotIn` y purga).
- **12**: solo se añaden operaciones, propiedades opcionales y valores de enumeración que solo devuelven operaciones
  nuevas. No se sube `MINIMUM_APP_VERSION`. Cambio de comportamiento aceptado para apps publicadas: sus repartos no
  separan matrimonios y miran el historial, sin la etiqueta «(matrimonio)» (R8).
- **13**: cambia `community_member` → se actualizan `deploy/sql/apply-erasures.sql` (pasos nuevos protegidos con
  `to_regclass` e `information_schema` dentro del bloque `DO`, para copias anteriores a `V9`/`V10`) y
  `deploy/tests/test-restore.sh` (casado en las ramas borrado y anonimizado; copia anterior a `V9`) y
  `deploy/tests/backup-lib.sh` (`load_schema` hasta una versión y en orden numérico) (R10). Se propone añadir `groups` a la lista de la regla al cerrar.

Coherencia con `dominio.md`: la regla «Son efímeros: no se persisten» cambia; se actualiza al cerrar la feature, como
pide la spec.

Desviaciones registradas (no son violaciones):

- FR-021 ajustado en la spec: en comunidad desactivada el historial se consulta (moderador y administrador) y los
  matrimonios según las reglas vigentes de lectura de hermanos de la 003 (solo el administrador), porque el cónyuge
  viaja en `Member`.
- Registrar y deshacer matrimonios en comunidad desactivada se rechaza también al administrador (FR-021), a diferencia
  de otras ediciones de hermano de la 003, que lo eximen.
- La copia del historial de un hermano sigue la regla de `/data-export` (moderador `409` en desactivada, administrador
  exento) aunque FR-021 permita consultar el historial: así la copia nunca sale a medias (R9).
- La purga es solo por tope de 60 repartos y por < 2 integrantes; registrar o deshacer un matrimonio no la cambia (R5).
- `@EventListener` síncrono en lugar de `@ApplicationModuleListener`: el borrado de datos personales tiene que ser
  atómico y el proyecto no tiene registro de publicaciones (R4).

**Resultado**: sin violaciones. No hace falta *Complexity Tracking*.

## Project Structure

### Documentation (this feature)

```text
specs/006-grupos-matrimonios-historial/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── random-groups-history.openapi.yaml
│   └── community-api.md
├── checklists/
│   └── requirements.md
└── tasks.md                # lo genera /speckit.tasks
```

### Source Code (repository root)

```text
api/openapi.yaml                                   # fusión aditiva 0.6.0

backend/src/main/resources/db/migration/
├── V9__community_spouse.sql                       # CREATE
└── V10__groups_used_draw.sql                      # CREATE

backend/src/main/java/io/github/escumartin/neocatecumenal/
├── community/
│   ├── CommunityApi.java                          # + communityOfMember
│   ├── RosterMember.java                          # + id, spouseId
│   ├── MemberDeleted.java, MemberTransferred.java # CREATE: eventos
│   ├── domain/Member.java                         # + spouse, divorce()
│   ├── domain/Marriage.java                       # CREATE
│   ├── application/port/in/{RegisterMarriage,DissolveMarriage}.java          # CREATE
│   ├── application/port/out/CommunityEvents.java  # CREATE
│   ├── application/service/{RegisterMarriageService,DissolveMarriageService}.java   # CREATE
│   ├── application/service/{DeleteMemberService,TransferMemberService,CommunityApiService,CommunityViews}.java   # MODIFY
│   └── infrastructure/{in/rest,out/persistence,config}/…                   # MODIFY: endpoints, entidad, publicador
└── groups/
    ├── domain/                                    # + MemberRef, Unit, SplitMode, UnitDeal, UsedDraw, CompanionHistory,
    │                                              #   DrawCost, SearchBudget, CompanionSearch, PendingDraw,
    │                                              #   HistoryRetention; MODIFY Draw, GroupMember, GroupingPolicy
    ├── application/port/in/                       # + MarkDrawUsed, ListUsedDraws, DeleteUsedDraw, ListMemberUsedDraws,
    │                                              #   ForgetMember, PurgeUsedDraws; MODIFY GenerateRandomGroups
    ├── application/port/out/                      # + UsedDrawRepository, DrawTickets; MODIFY CommunityRosters
    ├── application/service/                       # + un servicio por puerto de entrada; MODIFY GenerateRandomGroupsService
    └── infrastructure/
        ├── in/rest/                               # MODIFY RandomGroupsController (todas las operaciones de RandomGroupsApi, export incluido) y mapper
        ├── in/events/CommunityMemberListener.java # CREATE
        ├── out/persistence/                       # CREATE: entidades, repositorios, UsedDrawJpaAdapter
        ├── out/tickets/AesGcmDrawTickets.java     # CREATE
        ├── out/community/CommunityRostersAdapter.java   # MODIFY
        └── config/{GroupsConfig,UsedDrawPurgeJob}.java  # MODIFY / CREATE

backend/src/test/java/io/github/escumartin/neocatecumenal/
├── groups/{domain,application,infrastructure}/    # nuevos y ampliados
├── community/…                                    # matrimonio, eventos, borrado y traslado
└── ArchitectureTest.java                          # se retira groupsHasNoPersistence

deploy/sql/apply-erasures.sql                      # MODIFY (R10)
deploy/tests/test-restore.sh                       # MODIFY (R10)
deploy/tests/backup-lib.sh                         # MODIFY: load_schema hasta una versión, orden numérico (R10)

app/src/
├── app/(app)/(tabs)/gestion/hermanos/conyuge.tsx  # CREATE
├── app/(app)/(tabs)/gestion/_layout.tsx           # MODIFY: Stack.Screen hermanos/conyuge con formSheetOptions
├── app/(app)/(tabs)/comunidad/historial.tsx       # CREATE
├── app/(app)/(tabs)/comunidad/_layout.tsx         # MODIFY: Stack.Screen historial
├── app/(app)/(tabs)/gestion/hermanos/[memberId].tsx, copia.tsx   # MODIFY
├── screens/members/{marriage,marriage-picker}.tsx # CREATE
├── screens/members/data-export.tsx                # MODIFY: matrimonio y repartos usados
├── screens/groups/{index,group-card,result-actions}.tsx   # MODIFY: interruptor, pareja, aviso, marcar
├── screens/groups/history.tsx                     # CREATE
├── hooks/groups/{use-random-groups,use-mark-draw-used,use-used-draws}.tsx   # MODIFY / CREATE
├── hooks/members/use-marriage.tsx                 # CREATE
├── lib/api/{random-groups-api,members-api}.ts     # MODIFY
├── lib/groups/groups-text.ts                      # MODIFY: parejas
└── i18n/es/{groups,members,navigation}.ts         # MODIFY: textos y aviso ampliado (R11)
```

**Structure Decision**: web-service en `backend/` con los módulos `community` y `groups` ampliados y cliente Expo en
`app/`. Convención de `hexagonal-ddd`. `groups` gana `out/persistence`, `out/tickets` e `in/events`.

## Regla de fusión del contrato

El borrador se fusiona en `api/openapi.yaml` como primera tarea:

1. `servers`, `security` y `securitySchemes` del contrato real; las referencias `../../../api/openapi.yaml#/...` pasan
   a locales.
2. `x-merge.replaces`: se sustituyen el `summary` y la descripción del `200` de `drawRandomGroups` y los esquemas
   `RandomGroupsRequest`, `RandomGroups`, `RandomGroupMember` y `Member`; en todos, solo se añaden propiedades opcionales
   o texto. `x-merge.appendToDescription`: la frase indicada se añade al final de la descripción de
   `CommunityStateConflict`, que conserva literal su texto vigente.
3. Se añaden los paths `/api/random-groups/used`, `/api/random-groups/used/{usedDrawId}`,
   `/api/members/{memberId}/spouse` y `/api/members/{memberId}/used-random-groups`, las respuestas
   `UsedRandomGroupsConflict` y `UsedRandomGroupsNotFound` y los esquemas `MarkRandomGroupsUsedRequest`,
   `UsedRandomGroups`, `MemberUsedRandomGroups` y `MarriageInput`.
4. `x-merge.problemCodes` y `validationCodes` se añaden a las enumeraciones de `Problem.code` y
   `ValidationProblem.errors[].code`. Se elimina `x-merge`.
5. `info.version` 0.5.0 → 0.6.0. Después: Redocly con `api/redocly.yaml`, `./mvnw -B generate-sources` y
   `npm run api:generate`.

## Decisiones principales

Detalle, alternativas y consecuencias en [research.md](./research.md).

1. **Matrimonio como `spouse_id` en `community_member`** (R1): dato mínimo, la base garantiza unicidad, autovínculo y
   el «otro queda soltero» al borrar; FK simple por la regla 11.
2. **El roster lleva id y cónyuge** (R2): una sola lectura coherente para `groups`.
3. **Historial en tablas de `groups` con solo ids** (R3): módulo dueño de sus datos; nombres siempre actuales.
4. **Eventos síncronos de `community` + conciliación horaria** (R4): borrado atómico (FR-022) y red de seguridad para
   la vuelta atrás.
5. **Ciclos derivados, coste `(repeticiones, recencia)` con matrices por pareja, purga en cada escritura** con una sola
   responsabilidad (`HistoryRetention`) y conciliación horaria (R5).
6. **Construcción + búsqueda local con presupuesto** (R6): cumple las restricciones duras por construcción, nunca peor
   que el uniforme, determinista con semilla en tests.
7. **Ficha AES-GCM con clave en memoria** (R7): marcado sin confiar en el cliente y sin guardar repartos no marcados.
8. **Contrato aditivo 0.6.0** (R8) y **copia compuesta en el cliente** (R9).
9. **`apply-erasures.sql` borra vínculo e historial antes de suprimir** (R10).
10. **Aviso de datos del cliente ampliado** (R11) y **cambios mínimos de pantalla** (R12).

## Criterios de éxito

| Criterio | Cómo se mide | Dónde |
|---|---|---|
| SC-001, SC-011 | rejillas exhaustivas en dominio | quickstart § 2 |
| SC-002, SC-003, SC-004, SC-012 | simulaciones de dominio con 100 o 1 000 semillas y presupuesto por iteraciones | quickstart § 2 |
| SC-005 | test de integración 80/20/60 (< 1,5 s en servidor) y prueba manual | quickstart § 2 y § 3 |
| SC-006 | `@SpringBootTest` de borrado y `test-restore.sh` | quickstart § 2 |
| SC-007 | sin tabla ni caché de repartos no marcados (revisión del esquema), `no-store`, log capturado, ficha solo en estado de pantalla | quickstart § 2 y § 3, paso 4 |
| SC-008 | matriz de permisos con MockMvc | quickstart § 2 |
| SC-009 | test de frecuencias de la 005 con historial vacío | quickstart § 2 |
| SC-010 | prueba manual cronometrada | quickstart § 3, pasos 1 y 4 |

## Riesgos

- **Calidad heurística en CI**: los umbrales de SC-003 y SC-004 dependen del presupuesto por iteraciones; si un CI
  lento lo necesitara, el presupuesto por iteraciones lo hace independiente del reloj, pero el tiempo de ejecución de
  la suite crece. Mitigación: calibrar iteraciones en la primera tarea del algoritmo y medir la suite.
- **Fichas tras un despliegue**: un reparto en pantalla deja de poder marcarse si el servidor se reinicia; el cliente
  pide volver a sortear (`DRAW_EXPIRED`).
- **Re-marcado tras borrar o purgar**: el servidor recuerda en memoria el id borrado o purgado hasta que caduque la ficha
  (12 h) y responde `DRAW_EXPIRED`; un reinicio olvida la memoria y a la vez invalida las fichas.
- **Vuelta atrás**: con el backend anterior, un traslado de casado deja un vínculo cruzado y un borrado deja filas de
  historial; se neutralizan al leer y se limpian en la tarea horaria.
- **Apps publicadas**: muestran las parejas seguidas sin la etiqueta de texto hasta actualizarse.

## Pendientes fuera del ámbito de este plan

- Al cerrar: `dominio.md` (glosario y regla de grupos) y proponer `groups` en la regla 13 de `AGENTS.md`.
- Posible FK compuesta `(spouse_id, community_id)` en un despliegue posterior, cuando la versión anterior ya no sea
  destino de vuelta atrás.

## Complexity Tracking

Sin violaciones de la constitución.
