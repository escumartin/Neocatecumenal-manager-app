# Tasks: Grupos aleatorios con matrimonios, mezcla e historial

**Input**: Design documents from `/specs/006-grupos-matrimonios-historial/`

**Prerequisites**: plan.md, spec.md, research.md (R1-R12), data-model.md, contracts/random-groups-history.openapi.yaml, contracts/community-api.md, quickstart.md, `.specify/memory/constitution.md`

**Tests**: obligatorios (constitución IV, regla 3 del proyecto): cada regla de negocio nace de un test que falla. Dentro de cada historia el orden es capa a capa: dominio, aplicación, adaptadores (MockMvc y Testcontainers), cliente; en cada capa el test va antes que su implementación y debe verse fallar. Los escenarios siguen quickstart.md § 2; cada FR-001 a FR-028 y SC-001 a SC-012 tiene al menos una tarea de test o de comprobación manual.

**Organization**: tareas agrupadas por historia de usuario (US1-US6). Cero comentarios en código y configuración. Migraciones `V9` y `V10` aditivas (regla 11), contrato solo aditivo (regla 12), supresiones y restauración (regla 13). `community` no importa `groups`; `groups → community` solo por la raíz.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede ejecutar en paralelo (ficheros distintos, sin dependencias con tareas sin cerrar)
- **[Story]**: US1 a US6
- **Manual**: tarea que no puede cerrar el asistente en local (persona, dispositivo o lectura humana de logs); se deja sin marcar hasta hacerla
- Las citas `data-model.md Entidad.campo` indican el campo restringido que la tarea implementa o valida

## Path Conventions

- `B/` = `backend/src/main/java/io/github/escumartin/neocatecumenal/` (módulos `B/groups/` y `B/community/`)
- `BT/` = `backend/src/test/java/io/github/escumartin/neocatecumenal/`
- `BR/` = `backend/src/main/resources/`
- `A/` = `app/src/`
- `D/` = `deploy/`
- Contrato: `api/openapi.yaml` (fuente de verdad; borrador en `specs/006-grupos-matrimonios-historial/contracts/random-groups-history.openapi.yaml`)

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: contrato primero y esqueleto de los paquetes nuevos; sin cambios en `backend/pom.xml`

- [x] T001 Fusionar `specs/006-grupos-matrimonios-historial/contracts/random-groups-history.openapi.yaml` en `api/openapi.yaml` según «Regla de fusión del contrato» de plan.md (aditiva: `servers`, `security` y `securitySchemes` del contrato real; referencias `../../../api/openapi.yaml#/...` a locales; sustituir `summary` y descripción del `200` de `drawRandomGroups` y los esquemas `RandomGroupsRequest`, `RandomGroups`, `RandomGroupMember` y `Member` solo añadiendo propiedades opcionales o texto; añadir al final de la descripción de `CommunityStateConflict` la frase de `x-merge.appendToDescription` conservando literal su texto vigente; paths `/api/random-groups/used`, `/api/random-groups/used/{usedDrawId}`, `/api/members/{memberId}/spouse` y `/api/members/{memberId}/used-random-groups`; respuestas `UsedRandomGroupsConflict` y `UsedRandomGroupsNotFound`; esquemas `MarkRandomGroupsUsedRequest`, `UsedRandomGroups`, `MemberUsedRandomGroups` y `MarriageInput`; códigos `MEMBER_ALREADY_MARRIED`, `MEMBER_NOT_MARRIED`, `DRAW_EXPIRED` y `SPOUSE_IS_SAME_MEMBER` en las enumeraciones de `Problem.code` y `ValidationProblem.errors[].code`; eliminar `x-merge`; `info.version` 0.5.0 a 0.6.0), conservar el borrador de `contracts/` como referencia, validar con Redocly (`npx --yes @redocly/cli@2.76.0 lint api/openapi.yaml --config api/redocly.yaml`) y no subir `MINIMUM_APP_VERSION` (regla 12; R8)
- [x] T002 [P] Generar las interfaces del backend con `cd backend && ./mvnw -B generate-sources` sin editar nada generado, y comprobar en `backend/target/generated-sources/openapi` que `RandomGroupsApi` contiene `drawRandomGroups`, `markRandomGroupsUsed`, `listUsedRandomGroups`, `deleteUsedRandomGroups` y `exportMemberUsedRandomGroups`, que `MembersApi` contiene `registerMarriage` y `dissolveMarriage`, que `RandomGroupsRequest.groupCount` lleva `@NotNull` y el cuerpo de `drawRandomGroups` `@Valid`, y que `MarriageInput.spouseId` y `MarkRandomGroupsUsedRequest.drawToken` llevan `@NotNull`; si falta algo, se corrige el contrato de T001 y no lo generado
- [x] T003 [P] Regenerar los tipos del cliente en `A/api/schema.d.ts` (`cd app && npm run api:generate` y `npm run api:check`)
- [x] T004 [P] Crear los paquetes nuevos con su `package-info.java` donde el módulo lo use: `B/groups/infrastructure/in/events`, `B/groups/infrastructure/out/persistence`, `B/groups/infrastructure/out/tickets`; `B/groups/package-info.java` conserva `allowedDependencies = {"identity", "community", "generated"}`
- [x] T005 Comprobar, sin cambiar `BT/ModularityTest.java`, que `ApplicationModules.verify()` sigue verde con el esqueleto (`groups` solo depende de `identity`, `community` y `generated`; `community` no depende de `groups`; principio III)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: migraciones `V9` y `V10`, matrimonio persistido y leído por el roster, tipos base de `groups`, persistencia del historial, política de acceso de gestión y errores. Bloquea todas las historias.

**CRITICAL**: ninguna historia empieza hasta cerrar esta fase.

### Tests (escribir primero, ver fallar)

- [x] T006 [P] Test Testcontainers de `V9` en `BT/community/infrastructure/out/persistence/CommunitySpouseMigrationIT.java`: columna `spouse_id` nula por defecto, `uk_community_member_spouse` rechaza dos hermanos con el mismo cónyuge, `ck_community_member_spouse_not_self` rechaza el autovínculo, `fk_community_member_spouse` con `on delete set null` deja soltero al otro al borrar a uno, y la lectura y escritura de hermanos del modelo anterior (sin tocar la columna) sigue funcionando (regla 11; data-model.md `community_member.spouse_id`)
- [x] T007 [P] Test Testcontainers de `V10` en `BT/groups/infrastructure/out/persistence/UsedDrawMigrationIT.java`: `group_count` fuera de 2 a 20 rechazado, `group_number` fuera de 1 a 20 rechazado, `marked_at` y `community_id` no nulos, clave primaria `(used_draw_id, member_id)`, `on delete cascade` de los integrantes al borrar el reparto, índices creados, sin FK hacia `community` (regla 11; data-model.md `groups_used_draw.group_count`, `groups_used_draw.marked_at`, `groups_used_draw.community_id`, `groups_used_draw_member.group_number`, `groups_used_draw_member.member_id`, `groups_used_draw_member.used_draw_id`)
- [x] T008 [P] Tests de `Member.spouse` y del roster en `BT/community/domain/MemberSpouseTest.java` y `BT/community/application/service/CommunityApiServiceIT.java` (ampliar): `Member.restore` conserva el cónyuge solo si el adaptador lo da validado; `RosterMember` lleva `id` y `spouseId` solo si el vínculo es recíproco y de la misma comunidad, y un vínculo cruzado entre comunidades o no recíproco se lee como soltero; `communityOfMember` devuelve la comunidad o vacío si el hermano no existe y es de solo lectura; sin contacto, consentimiento ni usuario en el roster (FR-001; data-model.md `RosterMember.spouseId`, `RosterMember.id`, `community_member.spouse_id`; contracts/community-api.md)
- [x] T009 [P] Tests de `GroupingPolicy.resolveManagedCommunity` en `BT/groups/domain/GroupingPolicyTest.java` (ampliar): registrado `FORBIDDEN`; moderador de otra comunidad `FORBIDDEN` con `communityId` y `NOT_FOUND` por id de reparto o de hermano; administrador sin comunidad `GroupsFieldInvalid("communityId", "REQUIRED")`; desactivada `COMMUNITY_DEACTIVATED` solo en escrituras y consulta permitida; `resolveCommunity` de la 005 sin cambios (FR-013, FR-019, FR-021; data-model.md `Requester.role`, `Requester.communityId`)
- [x] T010 [P] Reglas en `BT/ArchitectureTest.java`: retirar `groupsHasNoPersistence`; la persistencia JPA de `groups` solo en `groups.infrastructure.out.persistence`; `groups.domain` y `groups.application` sin Spring, JPA, Jackson ni `javax.crypto`; `community` no importa `groups`; los eventos de `community` solo llevan ids (principios I a III)
- [x] T011 [P] Test Testcontainers de `UsedDrawJpaAdapter` en `BT/groups/infrastructure/out/persistence/UsedDrawJpaAdapterIT.java`: `findByCommunity` en orden `(marked_at, id)`, `findById`, `insertIfAbsent` devuelve `false` en la segunda inserción del mismo id, `deleteAll`, `removeMember`, `removeMembersNotIn` devuelve cuántas filas quitó, `communitiesWithHistory`, y `lockCommunity` serializa dos transacciones concurrentes de la misma comunidad sin bloquear otras (FR-014, FR-016, FR-022; data-model.md `UsedDraw.groupOf`, `groups_used_draw.marked_at`, `groups_used_draw_member.member_id`)
- [x] T012 [P] Test del manejador en `BT/groups/infrastructure/GroupsProblemHandlerTest.java` (ampliar): `DRAW_EXPIRED` a `409`, `NOT_FOUND` de reparto usado a `404` con el mismo cuerpo exista o no, `COMMUNITY_DEACTIVATED` a `409`, `FORBIDDEN` a `403`; el log capturado solo lleva `code` y `status`, sin nombres, ids ni fichas (FR-021, FR-025)

### Implementation

- [x] T013 [P] `BR/db/migration/V9__community_spouse.sql` exactamente como en data-model.md (columna nula con FK simple `on delete set null`, `unique` y `check (spouse_id <> id)`; sin FK compuesta, regla 11; data-model.md `community_member.spouse_id`)
- [x] T014 [P] `BR/db/migration/V10__groups_used_draw.sql` exactamente como en data-model.md (`groups_used_draw`, `groups_used_draw_member` e índices; sin FK hacia `community`; data-model.md `groups_used_draw.id`, `groups_used_draw.community_id`, `groups_used_draw.group_count`, `groups_used_draw.marked_at`, `groups_used_draw_member.used_draw_id`, `groups_used_draw_member.member_id`, `groups_used_draw_member.group_number`)
- [x] T015 `Member.spouse()` y `restore(...)` con el cónyuge validado en `B/community/domain/Member.java`; mapeo de `spouse_id` en la entidad y el adaptador de `B/community/infrastructure/out/persistence/` que valida la reciprocidad y la misma comunidad al leer y persiste el cónyuge validado en cualquier guardado; `MemberRepository.clearSpouseReferencesTo` (puerto y adaptador) (R1; data-model.md `community_member.spouse_id`; depende de T013)
- [x] T016 `RosterMember(UUID id, String givenName, Optional<String> surnames, Optional<UUID> spouseId)` y `CommunityApi.communityOfMember(UUID)` en la raíz `B/community/`, con `CommunityApiService` actualizado (solo lectura, sin contacto) (R2; data-model.md `RosterMember.id`, `RosterMember.spouseId`; contracts/community-api.md; depende de T015)
- [x] T017 Tipos base de `B/groups/domain/`: `MemberRef`, `GroupMember` con `spouse`, `SplitMode` (`KEEP_COUPLES` por defecto, `SEPARATE_COUPLES`), `Unit` (`Couple` y `Single`, construidas desde el roster con matrimonios recíprocos), `UsedDraw` (al menos 2 integrantes) y `DrawCost` (`Comparable` lexicográfico), sin Spring, JPA ni Jackson (data-model.md `GroupMember.givenName`, `GroupMember.spouse`, `UsedDraw.groupOf`, `DrawCost.repeats`, `DrawCost.recency`, `SplitMode`)
- [x] T018 [P] `GroupingPolicy.resolveManagedCommunity` en `B/groups/domain/GroupingPolicy.java`; puerto `CommunityRosters` con `Optional<UUID> communityOfMember(UUID)` y `Roster` con `GroupMember` que lleva cónyuge; `B/groups/infrastructure/out/community/CommunityRostersAdapter.java` actualizado sobre `CommunityApi` (data-model.md `Requester.role`, `Requester.communityId`, `GroupMember.spouse`; depende de T016 y T017)
- [x] T019 [P] Puerto `UsedDrawRepository` en `B/groups/application/port/out/` y, en `B/groups/infrastructure/out/persistence/`, las entidades JPA de las dos tablas, los repositorios Spring Data y `UsedDrawJpaAdapter` con `pg_advisory_xact_lock` en `lockCommunity` (R3; data-model.md `groups_used_draw.id`, `groups_used_draw.group_count`, `groups_used_draw.marked_at`, `groups_used_draw_member.group_number`; depende de T014 y T017)
- [x] T020 [P] `GroupsProblemHandler` ampliado con `DRAW_EXPIRED` y `NOT_FOUND` de reparto usado en `B/groups/infrastructure/in/rest/GroupsProblemHandler.java`, logs solo con `code` y `status` (FR-025; depende de T012)

**Checkpoint**: `./mvnw -B verify` en verde; `V9` y `V10` aplicadas; roster con `id` y `spouseId`; `UsedDrawRepository` operativo.

---

## Phase 3: User Story 1 - Registrar qué hermanos forman matrimonio (Priority: P1) 🎯 MVP

**Goal**: el moderador y el administrador registran y deshacen matrimonios entre hermanos de la misma comunidad; borrar o trasladar a uno de ellos deshace el vínculo.

**Independent Test**: el moderador de A vincula a dos hermanos de A, ambos lo muestran en su ficha, intentar vincular a uno con un tercero se rechaza y, tras deshacerlo, ambos quedan solteros (spec US1; quickstart § 3, paso 1).

### Tests de dominio y aplicación

- [x] T021 [P] [US1] Tests de `Marriage` en `BT/community/domain/MarriageTest.java`: `register` exige misma comunidad, hermanos distintos y sin vínculo, comunidad activa y actor moderador de esa comunidad o administrador; `SPOUSE_IS_SAME_MEMBER`, `MEMBER_ALREADY_MARRIED`, `MEMBER_NOT_IN_COMMUNITY` sin revelar si el cónyuge existe, `COMMUNITY_DEACTIVATED` para todos los roles, `FORBIDDEN` para el registrado incluso sobre sí mismo; `dissolve` exige vínculo (`MEMBER_NOT_MARRIED`) y deshace los dos lados; `divorce()` simétrico; el modelo no guarda sexo, estado civil ni fecha (FR-001, FR-002, FR-003; data-model.md `community_member.spouse_id`)
- [x] T022 [P] [US1] Tests de `RegisterMarriageService` y `DissolveMarriageService` con puertos falsos en `BT/community/application/service/MarriageServicesTest.java`: bloqueo de ambos hermanos en orden de id, anulación previa de todo `spouse_id` que apunte a los implicados, una sola transacción, el log solo lleva `actorId` sin ids de cónyuge ni nombres (FR-025; R1; data-model.md `community_member.spouse_id`)
- [x] T023 [P] [US1] Tests de `DeleteMemberService` y `TransferMemberService` en `BT/community/application/service/MemberDivorceTest.java`: borrar o trasladar a un casado deshace el vínculo en los dos agregados y deja al otro soltero; el borrado funciona en comunidad desactivada (supresión, US7 de la 003); el traslado a la misma comunidad no deshace nada (FR-005; US1 escenario 7)

### Tests de adaptadores

- [x] T024 [P] [US1] Tests MockMvc con la cadena real en `BT/community/infrastructure/in/rest/MarriageControllerTest.java`: `PUT` y `DELETE /api/members/{memberId}/spouse` con moderador propio `200` y `204`, administrador, registrado `403` incluso sobre sí mismo, moderador de otra comunidad `404` sin revelar si existe, `409` `MEMBER_ALREADY_MARRIED`, `MEMBER_NOT_MARRIED` y `COMMUNITY_DEACTIVATED` (administrador incluido), `422` `SPOUSE_IS_SAME_MEMBER` y `MEMBER_NOT_IN_COMMUNITY` en `spouseId`; `Member.spouse` presente solo para moderador de la comunidad y administrador, ausente en el directorio y para el registrado, y en comunidad desactivada solo legible por el administrador (FR-002, FR-004, FR-021; SC-008)
- [x] T025 [P] [US1] Test Testcontainers de limpieza de vuelta atrás en `BT/community/infrastructure/out/persistence/MarriageRollbackCleanupIT.java`: A casado con B, traslado simulado del backend anterior por SQL directo con `spouse_id` intacto, después matrimonio de B con C y otro de A en su nueva comunidad sin violar `uk_community_member_spouse` y sin que quede ningún `spouse_id` apuntando a A ni a B salvo los nuevos (R1; quickstart § 2; data-model.md `community_member.spouse_id`)

### Tests de cliente

- [x] T026 [P] [US1] Tests del cliente en `A/hooks/members/__tests__/use-marriage.test.tsx`, `A/screens/members/__tests__/marriage.test.tsx`, `A/screens/members/__tests__/marriage-picker.test.tsx` y la ficha de gestión: fila «Matrimonio» con el cónyuge o «Soltero», acción «Registrar matrimonio» con selector de hermanos de la comunidad sin matrimonio, «Deshacer matrimonio» con `AlertDialog`, mensajes claros ante `MEMBER_ALREADY_MARRIED` y `COMMUNITY_DEACTIVATED`, botones de 48 px y etiquetas, el directorio no muestra el matrimonio (FR-002, FR-004, FR-026)

### Implementación

- [x] T027 [US1] `Marriage` en `B/community/domain/Marriage.java` y `Member.divorce()` en `B/community/domain/Member.java`, con los errores de T021 sin datos personales en mensajes (FR-001 a FR-003; data-model.md `community_member.spouse_id`)
- [x] T028 [US1] Puertos `RegisterMarriage` y `DissolveMarriage` en `B/community/application/port/in/`, servicios `RegisterMarriageService` y `DissolveMarriageService` en `B/community/application/service/` con `MemberLocks`, anulación previa vía `MemberRepository.clearSpouseReferencesTo` y logs solo con `actorId` (R1; data-model.md `community_member.spouse_id`)
- [x] T029 [US1] `DeleteMemberService` y `TransferMemberService` deshacen el matrimonio bloqueando al cónyuge en orden de id (FR-005; depende de T028)
- [x] T030 [US1] `registerMarriage` y `dissolveMarriage` de `MembersApi` en el controlador REST de `B/community/infrastructure/in/rest/`, `Member.spouse` en el mapper y en `CommunityViews` solo para moderador de la comunidad y administrador, y cableado en `B/community/infrastructure/config/CommunityConfig.java` (contrato `MarriageInput`, `Member.spouse`)
- [x] T031 [US1] Cliente: `registerMarriage` y `dissolveMarriage` en `A/lib/api/members-api.ts`, `A/hooks/members/use-marriage.tsx`, `A/screens/members/{marriage,marriage-picker}.tsx`, ruta `A/app/(app)/(tabs)/gestion/hermanos/conyuge.tsx` registrada en `A/app/(app)/(tabs)/gestion/_layout.tsx` con `formSheetOptions`, fila y acciones en `A/app/(app)/(tabs)/gestion/hermanos/[memberId].tsx`, textos en `A/i18n/es/members.ts` y títulos en `A/i18n/es/navigation.ts`, solo con tokens de `design-system` y `components/ui` (R12)

**Checkpoint**: US1 funcional; los matrimonios llegan al roster de `groups`.

---

## Phase 4: User Story 2 - Generar grupos sin separar matrimonios, mixtos y uniformes (Priority: P1)

**Goal**: con «No separar matrimonios» activada, los matrimonios caen enteros, se reparten parejos y los solteros igualan tamaños.

**Independent Test**: 8 matrimonios y 8 solteros en 4 grupos dan 2 matrimonios y 2 solteros por grupo, sin separar ni repetir a nadie (spec US2; quickstart § 3, paso 2).

### Tests de dominio

- [x] T032 [P] [US2] Tests de `UnitDeal` con `KEEP_COUPLES` en `BT/groups/domain/UnitDealKeepCouplesTest.java` con semilla fija: rejilla M 0..80 × matrimonios 0..M÷2 × N 2..20 con cobertura y unicidad, matrimonios enteros, matrimonios por grupo con diferencia de 1 como mucho, diferencia de tamaño mínima (1, o 2 cuando faltan solteros), menos matrimonios que grupos, menos unidades que grupos con grupos sobrantes vacíos, comunidad solo de matrimonios, un único matrimonio en 2 grupos y el caso 3 matrimonios sin solteros en 2 grupos (FR-007 a FR-010; SC-001; data-model.md `Draw.groups`, `Draw.unevenSizes`, `Group.number`)
- [x] T033 [P] [US2] Tests de `Draw` en `BT/groups/domain/DrawTest.java` (ampliar): invariantes por modo, `unevenSizes` solo con diferencia 2, orden de directorio con los cónyuges seguidos en la posición del que va antes (FR-012), solo nombre y apellidos y sin contacto (FR-007, FR-009, FR-012; data-model.md `Draw.groups`, `Draw.mode`, `Draw.unevenSizes`, `GroupMember.givenName`)
- [x] T034 [P] [US2] Tests de distribución en `BT/groups/domain/DrawDistributionTest.java` (ampliar): sin matrimonios y con `KEEP_COUPLES`, `UnitDeal` reproduce el algoritmo de la 005 y mantiene la frecuencia de cada hermano en cada grupo a menos de un 3 % relativo de 1/N en 100 000 sorteos con semilla fija (SC-009)

### Tests de aplicación y adaptadores

- [x] T035 [P] [US2] Tests de `GenerateRandomGroupsService` en `BT/groups/application/GenerateRandomGroupsServiceTest.java` (ampliar): recibe `SplitMode`, usa la comunidad que resuelve `GroupingPolicy`, devuelve `GeneratedDraw` con el reparto, y con `FORBIDDEN` el puerto de roster no se llama (FR-006; data-model.md `Draw.mode`)
- [x] T036 [P] [US2] Tests MockMvc en `BT/groups/infrastructure/RandomGroupsControllerTest.java` (ampliar): `keepCouplesTogether` ausente equivale a `true` (compatibilidad con apps publicadas, R8), `unevenSizes` en la respuesta solo si aplica, `marriedWithNext` en el primer cónyuge de cada pareja que comparte grupo, cabecera `Cache-Control: no-store`, miembros solo con `givenName`, `surnames` y `marriedWithNext`, `422` con `body` `INVALID_FORMAT` si `keepCouplesTogether` no es booleano, y el log capturado sin nombres (FR-006, FR-012, FR-025; R8)

### Tests de cliente

- [x] T037 [P] [US2] Tests del cliente en `A/lib/groups/__tests__/groups-text.test.ts`, `A/screens/groups/__tests__/GroupsScreen.test.tsx` y `A/screens/groups/__tests__/group-card.test.tsx`: `SwitchRow` «No separar matrimonios» activado al montar con etiqueta y estado, aviso de tamaños en texto cuando `unevenSizes`, pareja mostrada y copiada como «Ana Pérez y Luis Gómez (matrimonio)» sin depender del color, resto de reglas de la 005 intactas (orden, solo nombre y apellidos, grupos vacíos indicados) (FR-006, FR-012, FR-026)

### Implementación

- [x] T038 [US2] `UnitDeal.deal` con `KEEP_COUPLES` en `B/groups/domain/UnitDeal.java` (permutación de grupos, matrimonios barajados por turnos, solteros al grupo con menos personas; sin matrimonios delega en `Draw.of` de la 005) y `Draw` ampliado con modo, `unevenSizes` e invariantes relajados a tamaño ≤ 2 solo con la opción activada (R6; data-model.md `Draw.groups`, `Draw.mode`, `Draw.unevenSizes`, `Group.number`)
- [x] T039 [US2] Puerto `GenerateRandomGroups` (`GeneratedDraw generate(Requester, Optional<UUID>, GroupCount, SplitMode)`, `GeneratedDraw(Draw, Optional<String> drawToken)` con ficha siempre vacía por ahora) y `GenerateRandomGroupsService` sobre `UnitDeal` en `B/groups/application/` (data-model.md `Draw.mode`; depende de T038)
- [x] T040 [US2] `RandomGroupsController.drawRandomGroups` y `RandomGroupsMapper` en `B/groups/infrastructure/in/rest/`: `keepCouplesTogether` por defecto `true`, `unevenSizes` y `marriedWithNext`, cabecera `no-store` (R8; depende de T039)
- [x] T041 [US2] Cliente: `SwitchRow`, aviso de tamaños y pareja en `A/screens/groups/{index,group-card}.tsx`, `A/lib/groups/groups-text.ts`, `A/hooks/groups/use-random-groups.tsx` y `A/lib/api/random-groups-api.ts` (resultado con `unevenSizes` y `marriedWithNext`), textos en `A/i18n/es/groups.ts`, con 48 px, etiquetas y tokens (R12)

**Checkpoint**: US2 funcional; SC-001 y SC-009 comprobables.

---

## Phase 5: User Story 3 - Marcar un reparto como usado y no repetir compañeros (Priority: P1)

**Goal**: el moderador y el administrador marcan un reparto como usado; los siguientes repartos evitan repetir compañeros según el historial.

**Independent Test**: con 9 hermanos sin matrimonios y 3 grupos, 4 repartos usados seguidos hacen coincidir a cada pareja exactamente una vez (spec US3; SC-002; quickstart § 3, paso 4).

### Tests de dominio

- [x] T042 [P] [US3] Tests de `CompanionHistory.replay` en `BT/groups/domain/CompanionHistoryTest.java`: reinicio del ciclo al coincidir con todos salvo el cónyuge, ese reparto no cuenta en el ciclo nuevo, borrar o trasladar al único que faltaba completa el ciclo, hermano dado de alta después, cónyuge actual excluido, matrimonio deshecho recupera coincidencias pasadas y matrimonio nuevo las deja de contar (FR-018), empate de fecha desempatado por id, ids fuera del roster ignorados, `repeated(i, j)` por ciclo vigente de cualquiera de los dos y `lastPosition(i, j)` (FR-016, FR-017, FR-018; data-model.md `UsedDraw.groupOf`, `groups_used_draw.marked_at`)
- [x] T043 [P] [US3] Tests de `HistoryRetention.toPurge` en `BT/groups/domain/HistoryRetentionTest.java`: sin purga por ciclo (replay idéntico tras purgar y segundo `toPurge` vacío), el 61.º retiene como mucho 60 y borra el más antiguo, repartos con menos de 2 integrantes actuales, sin caducidad por tiempo, caso de tantos o menos matrimonios que grupos limitado por el tope (FR-020; data-model.md `UsedDraw.groupOf`)
- [x] T044 [P] [US3] Tests de `CompanionSearch` en `BT/groups/domain/CompanionSearchTest.java` con `SplittableRandom` con semilla y presupuesto solo por iteraciones: SC-002 (9 solteros, 3 grupos, 4 marcados con purga entre cada uno, 100 semillas, 0 repeticiones), SC-003 (24 solteros, 6 grupos, 5 marcados, como mucho 2 en el 95 %), SC-004 (10 matrimonios y 10 solteros en 5 grupos, 4 marcados, siempre 2 más 2 por grupo y como mucho 4 sin cónyuges en el 95 %), SC-012 (1 000 historiales sintéticos con `bestCost ≤ baselineCost` y media menor que la de 1 000 construcciones), sin pesos devuelve la construcción (SC-009), salida anticipada con coste `(0, 0)`, elección aleatoria entre iguales y restricciones duras conservadas por cada movimiento (FR-017; data-model.md `DrawCost.repeats`, `DrawCost.recency`, `SearchBudget.limit`, `SearchBudget.maxIterations`)
- [x] T045 [P] [US3] Tests de `AesGcmDrawTickets` en `BT/groups/infrastructure/out/tickets/AesGcmDrawTicketsTest.java`: ida y vuelta, ficha alterada, caducada (12 h con `Instant` inyectado), otra clave, mayor de 8 KB y vacía devuelven vacío; el reparto no se puede leer de la ficha; la ficha de 80 hermanos cabe en 8 KB (R7; data-model.md `PendingDraw.issuedAt`, `PendingDraw.groupOf`)

### Tests de aplicación y adaptadores

- [x] T046 [P] [US3] Tests de `MarkDrawUsedService` con puertos falsos en `BT/groups/application/MarkDrawUsedServiceTest.java`: marcar guarda fecha y grupos con integrantes vigentes y devuelve `created = true`, volver a marcar la misma ficha devuelve el reparto existente sin duplicar, re-marcado tras borrar o purgar `DRAW_EXPIRED`, ficha de otro usuario `DRAW_EXPIRED`, ficha vacía `drawToken` inválido, hermano borrado o trasladado entre generar y marcar queda fuera, dado de alta no figura, registrado `FORBIDDEN`, moderador de otra comunidad `FORBIDDEN`, desactivada `COMMUNITY_DEACTIVATED`, ficha inválida `DRAW_EXPIRED`, `lockCommunity` antes de operar y `HistoryRetention` aplicada en la misma transacción, 61.º marcado purga el más antiguo, y dos marcados concurrentes de distintos repartos se guardan ambos (FR-013, FR-014, FR-020; data-model.md `groups_used_draw.group_count`, `groups_used_draw.marked_at`, `groups_used_draw_member.group_number`)
- [x] T047 [P] [US3] Tests de `GenerateRandomGroupsService` con historial en `BT/groups/application/GenerateRandomGroupsServiceTest.java` (ampliar): usa `CompanionSearch` con el historial de la comunidad, el reparto devuelto no cuesta más que la construcción de esa generación, `drawToken` emitida solo a moderador de esa comunidad y administrador y ausente para el registrado, nada se guarda al generar y un reparto no marcado no influye en el siguiente (FR-015, FR-017; SC-007)
- [x] T048 [P] [US3] Tests MockMvc en `BT/groups/infrastructure/RandomGroupsUsedMarkIT.java`: `POST /api/random-groups/used` `201` la primera vez y `200` la segunda, `409` `DRAW_EXPIRED` y `COMMUNITY_DEACTIVATED`, `403` registrado y moderador de otra comunidad, `401` sin sesión, `422` sin `drawToken` o mayor de 8 192 caracteres, `Cache-Control` y `Location`; `drawToken` ausente en la respuesta de generar para el registrado; ninguna tabla, caché o log con repartos no marcados tras salir (FR-013, FR-015; SC-007, SC-008)
- [x] T049 [P] [US3] Test de integración de tiempo en `BT/groups/infrastructure/RandomGroupsPerformanceIT.java` (ampliar): 80 hermanos, 20 grupos y 60 repartos con el presupuesto de producción, respuesta del endpoint en menos de 1,5 s en servidor (SC-005), y las iteraciones fijadas en los tests de T044 ejecutadas con 80 hermanos, 20 grupos y 60 repartos caben en menos de 1 s; calibrar las iteraciones aquí (plan, Riesgos; data-model.md `SearchBudget.limit`, `SearchBudget.maxIterations`)

### Tests de cliente

- [x] T050 [P] [US3] Tests del cliente en `A/hooks/groups/__tests__/use-mark-draw-used.test.tsx` y `A/screens/groups/__tests__/GroupsMark.test.tsx`: estados `idle`, `marking`, `marked`, `expired` y `error`; «Marcar como usado» solo con `drawToken` y sin él para el registrado; `marked` deshabilita el botón; `error` deja el reparto para reintentar con la misma ficha; `expired` pide volver a sortear; la ficha se descarta al salir, al volver a sortear y al cambiar de comunidad y no se escribe en almacenamiento ni en parámetros de ruta (FR-013, FR-015; SC-007)

### Implementación

- [x] T051 [US3] `SearchBudget` y `CompanionHistory` en `B/groups/domain/`, con `DrawCost` ya creado en T017 (matrices `repeated` y `lastPosition`, `cycleStart`) (FR-016 a FR-018; data-model.md `SearchBudget.limit`, `SearchBudget.maxIterations`, `UsedDraw.groupOf`)
- [x] T052 [P] [US3] `HistoryRetention` en `B/groups/domain/HistoryRetention.java` como única responsabilidad de purga, sobre `CompanionHistory` (FR-020; data-model.md `UsedDraw.groupOf`; depende de T051)
- [x] T053 [US3] `CompanionSearch` con `SearchOutcome(best, bestCost, baselineCost)` en `B/groups/domain/CompanionSearch.java`: construcción de `UnitDeal` como referencia, búsqueda local con reinicios y movimientos de `KEEP_COUPLES` (intercambiar matrimonios, solteros, o un matrimonio por dos solteros con cuotas a diferencia ≤ 1), muestreo de depósito entre iguales y presupuesto por iteraciones o tiempo con `LongSupplier` (R6; data-model.md `DrawCost.repeats`, `DrawCost.recency`; depende de T051)
- [x] T054 [P] [US3] `PendingDraw` en `B/groups/domain/`, puerto `DrawTickets` en `B/groups/application/port/out/` y `B/groups/infrastructure/out/tickets/AesGcmDrawTickets.java` (AES-256-GCM, clave generada en memoria al arrancar, nonce de 96 bits, base64url, TTL 12 h, tamaño máximo 8 KB) (R7; data-model.md `PendingDraw.drawId`, `PendingDraw.communityId`, `PendingDraw.issuedAt`, `PendingDraw.groupCount`, `PendingDraw.groupOf`)
- [x] T055 [US3] Puerto `MarkDrawUsed` y `MarkDrawUsedService` en `B/groups/application/` (`@Transactional`, `lockCommunity`, cruce con el roster, `insertIfAbsent`, `HistoryRetention.toPurge`, `deleteAll`) y `GenerateRandomGroupsService` integrando `CompanionSearch`, `UsedDrawRepository` y `DrawTickets` (FR-013 a FR-017, FR-020; data-model.md `groups_used_draw.group_count`, `groups_used_draw.marked_at`, `groups_used_draw_member.group_number`; depende de T052, T053 y T054)
- [x] T056 [US3] `markRandomGroupsUsed` en `B/groups/infrastructure/in/rest/RandomGroupsController.java` y el mapper, `drawToken` en la respuesta de generar, y `B/groups/infrastructure/config/GroupsConfig.java` con `SearchBudget` desde `neocat.groups.search.limit` (`PT1S`) y `neocat.groups.search.max-iterations` (`5000000`) en `BR/application.yaml`, `AesGcmDrawTickets` y los servicios (data-model.md `SearchBudget.limit`, `SearchBudget.maxIterations`; depende de T055)
- [x] T057 [US3] Cliente: `markRandomGroupsUsed` en `A/lib/api/random-groups-api.ts`, `A/hooks/groups/use-mark-draw-used.tsx`, botón «Marcar como usado» en `A/screens/groups/result-actions.tsx` solo con ficha, descarte de la ficha en `A/hooks/groups/use-random-groups.tsx`, textos en `A/i18n/es/groups.ts`, con 48 px, etiquetas y mensaje de confirmación (R7, R12)

**Checkpoint**: US3 funcional; SC-002 a SC-005, SC-007 y SC-012 verificados.

---

## Phase 6: User Story 6 - Privacidad del vínculo y del historial (Priority: P1)

**Goal**: el matrimonio y la presencia en repartos usados se borran con el hermano, entran en la copia de sus datos, se reaplican en la restauración y no aparecen en registros.

**Independent Test**: borrar a un hermano casado que figura en varios repartos usados deja al cónyuge soltero, al hermano fuera de todo reparto y el resto de cada reparto intacto (spec US6; SC-006).

### Tests

- [x] T058 [P] [US6] Tests de eventos en `BT/community/application/service/CommunityEventsTest.java`: `DeleteMemberService` publica `MemberDeleted(memberId, communityId)` tras deshacer el matrimonio y antes del `commit`; `TransferMemberService` publica `MemberTransferred` solo si cambia de comunidad; los eventos solo llevan ids, nunca nombres; si el consumidor falla, falla el borrado o traslado entero (FR-022, FR-023; contracts/community-api.md)
- [x] T059 [P] [US6] Tests de `ForgetMemberService` y `CommunityMemberListener` en `BT/groups/application/ForgetMemberServiceTest.java` y `BT/groups/infrastructure/in/events/CommunityMemberListenerTest.java`: quitar al hermano de todos los repartos de su comunidad, borrar los que quedan con menos de 2 integrantes, aplicar `HistoryRetention`, y en el traslado quitarlo solo de la comunidad de origen; `@EventListener` síncrono (FR-022, FR-023; R4; data-model.md `groups_used_draw_member.member_id`)
- [x] T060 [P] [US6] `@SpringBootTest` en `BT/groups/infrastructure/MemberErasureIT.java`: borrar y trasladar a un casado que figura en varios repartos deja al cónyuge soltero, 0 filas del hermano en `groups_used_draw_member`, resto de cada reparto intacto y, en el traslado, sin historial en la comunidad de destino (FR-005, FR-022, FR-023; SC-006; data-model.md `groups_used_draw_member.member_id`, `community_member.spouse_id`)
- [x] T061 [P] [US6] Test Testcontainers de conciliación en `BT/groups/infrastructure/PurgeUsedDrawsIT.java`: filas de un hermano borrado sin evento y de uno trasladado (SQL directo), `PurgeUsedDraws.purgeAll` las quita, borra repartos con menos de 2 integrantes y deja el resto intacto; `UsedDrawPurgeJob` programado cada hora (R4, R5; quickstart § 2; data-model.md `groups_used_draw_member.member_id`)
- [x] T062 [P] [US6] Tests de `ListMemberUsedDraws` y `exportMemberUsedRandomGroups` en `BT/groups/application/ListMemberUsedDrawsServiceTest.java` y `BT/groups/infrastructure/MemberUsedDrawsExportIT.java`: repartos del hermano del más reciente al más antiguo con fecha, número de grupo y compañeros con nombres vigentes sin ids, misma autorización que `/data-export` (moderador de la comunidad o administrador; moderador `409` en desactivada, administrador exento), registrado `403`, moderador de otra comunidad `404` sin revelar si existe, `Cache-Control: no-store` (FR-024; R9; SC-008; data-model.md `groups_used_draw_member.group_number`)
- [x] T063 [P] [US6] Test de logs en `BT/groups/infrastructure/NoPersonalDataInLogsIT.java` (ampliar) y `BT/community/infrastructure/in/rest/MarriageLogsIT.java`: log capturado de registrar y deshacer matrimonio, generar, marcar, borrar reparto, exportar y borrado de hermano sin nombres, sin pares de ids de cónyuge, sin fichas y sin ids de hermano (FR-025)
- [x] T064 [US6] Ampliar `D/tests/backup-lib.sh` con `load_schema` hasta una versión dada y en orden numérico de versión (el glob ordena `V10` antes de `V2`), y `D/tests/test-restore.sh` con un casado que figura en dos repartos en las ramas borrado y anonimizado (siendo responsable): tras restaurar, 0 filas del hermano en `groups_used_draw_member`, cónyuge con `spouse_id` nulo, resto de integrantes intacto, y un caso con copia anterior a `V9` cargada con la variante hasta V8 que termina sin error y reaplica las supresiones de siempre; ver fallar antes de T068 (R10; regla 13; SC-006; data-model.md `community_member.spouse_id`, `groups_used_draw_member.member_id`)
- [x] T065 [P] [US6] Tests del cliente en `A/screens/members/__tests__/data-export.test.tsx`, `A/hooks/members/__tests__/use-member-data-export.test.tsx` y `A/screens/members/__tests__/contact-notice.test.tsx`: la copia une `/data-export` y `/used-random-groups` e incluye con quién forma matrimonio y los repartos con fecha y compañeros; si falla una de las dos llamadas no ofrece copia parcial; el aviso informa de matrimonio y repartos usados (qué se guarda, para qué, quién lo ve, cuánto se conserva y base legal art. 9.2.d) con el título «Aviso sobre tus datos en la comunidad» (FR-024, FR-028; R9, R11)

### Implementación

- [x] T066 [US6] `MemberDeleted` y `MemberTransferred` en la raíz `B/community/`, puerto `CommunityEvents` en `B/community/application/port/out/`, adaptador sobre `ApplicationEventPublisher` en `B/community/infrastructure/` y publicación desde `DeleteMemberService` y `TransferMemberService` (FR-022, FR-023; contracts/community-api.md; depende de T029)
- [x] T067 [US6] Puertos `ForgetMember`, `PurgeUsedDraws` y `ListMemberUsedDraws` con sus servicios en `B/groups/application/`, `CommunityMemberListener` con `@EventListener` en `B/groups/infrastructure/in/events/`, `UsedDrawPurgeJob` (`@Scheduled` cada hora) en `B/groups/infrastructure/config/`, y `exportMemberUsedRandomGroups` en `RandomGroupsController` y el mapper con `no-store` (R4, R5, R9; data-model.md `groups_used_draw_member.member_id`, `groups_used_draw_member.group_number`; depende de T066)
- [x] T068 [US6] `D/sql/apply-erasures.sql`: en el bucle de supresiones completas y antes del subbloque `begin … exception when foreign_key_violation`, dentro del bloque `DO`, el paso 1 solo si `information_schema.columns` tiene `community_member.spouse_id` (`update community_member set spouse_id = null where spouse_id = <hermano> or id = <hermano>`) y los pasos 2 y 3 solo si `to_regclass('groups_used_draw_member')` no es nulo (borrar las filas del hermano y los `groups_used_draw` con menos de 2 integrantes), todos con `execute` y compatibles con `ON_ERROR_STOP` (regla 13; R10; depende de T064; data-model.md `community_member.spouse_id`, `groups_used_draw_member.member_id`)
- [x] T069 [US6] Cliente: copia de datos en `A/screens/members/data-export.tsx`, `A/app/(app)/(tabs)/gestion/hermanos/copia.tsx` y `A/hooks/members/use-member-data-export.tsx` (matrimonio y repartos usados, sin copia parcial), `exportMemberUsedRandomGroups` en `A/lib/api/random-groups-api.ts` y aviso ampliado en `A/i18n/es/members.ts` (`members.contact.notice` con el título «Aviso sobre tus datos en la comunidad») (FR-024, FR-028; R9, R11)

**Checkpoint**: US6 funcional; SC-006 verificado por T060 y T064.

---

## Phase 7: User Story 4 - Separar a los matrimonios (Priority: P2)

**Goal**: con la opción desactivada, cada hermano se reparte por separado con tamaños de diferencia 1 y los cónyuges en grupos distintos.

**Independent Test**: con 3 matrimonios y ningún soltero en 2 grupos, desactivar la opción da 2 grupos de 3 personas sin ningún matrimonio junto (spec US4; quickstart § 3, paso 3).

### Tests

- [x] T070 [P] [US4] Tests de `UnitDeal` con `SEPARATE_COUPLES` en `BT/groups/domain/UnitDealSeparateCouplesTest.java` sobre la misma rejilla: ningún matrimonio comparte grupo con N ≥ 2, tamaños con diferencia de 1 como mucho y casados por grupo con diferencia de 1 como mucho (FR-011; SC-011; data-model.md `Draw.groups`, `Draw.mode`)
- [x] T071 [P] [US4] Tests de `CompanionSearch` con `SEPARATE_COUPLES` en `BT/groups/domain/CompanionSearchSeparateTest.java`: sobre muchas semillas el movimiento «casado por soltero» nunca deja a un cónyuge con el otro ni rompe la diferencia de casados por grupo, el historial se aplica después de separar a los cónyuges y el coste nunca supera al de la construcción (FR-011, FR-017; US4 escenario 4; data-model.md `DrawCost.repeats`)
- [x] T072 [P] [US4] Tests MockMvc en `BT/groups/infrastructure/RandomGroupsControllerTest.java` (ampliar): `keepCouplesTogether = false` da cónyuges separados y `unevenSizes` ausente (FR-011)
- [x] T073 [P] [US4] Tests del cliente en `A/screens/groups/__tests__/GroupsScreen.test.tsx` (ampliar): desactivar el interruptor envía `keepCouplesTogether = false`, y al volver a abrir «Grupos» el interruptor aparece activado sin persistencia (FR-006; US4 escenario 5)

### Implementación

- [x] T074 [US4] `UnitDeal` con `SEPARATE_COUPLES` en `B/groups/domain/UnitDeal.java`: matrimonios barajados con los cónyuges seguidos en la secuencia, reparto por turnos según la permutación y solteros al grupo con menos personas (R6; data-model.md `Draw.mode`; depende de T038)
- [x] T075 [US4] Movimientos de `SEPARATE_COUPLES` en `B/groups/domain/CompanionSearch.java` (intercambiar casados si los cónyuges siguen separados, solteros, o casado por soltero con casados por grupo a diferencia ≤ 1 y sin caer con el cónyuge) (R6; data-model.md `DrawCost.repeats`; depende de T053 y T074)
- [x] T076 [US4] Cliente: envío de `keepCouplesTogether` desde el estado local del interruptor en `A/hooks/groups/use-random-groups.tsx`, `A/lib/api/random-groups-api.ts` y `A/screens/groups/index.tsx`, sin persistir (FR-006)

**Checkpoint**: US4 funcional; SC-011 verificado.

---

## Phase 8: User Story 5 - Consultar y corregir el historial (Priority: P2)

**Goal**: el moderador y el administrador consultan los repartos usados y borran uno marcado por error.

**Independent Test**: marcar dos repartos, borrar el segundo tras confirmar y comprobar que el siguiente sorteo solo tiene en cuenta el primero (spec US5; quickstart § 3, paso 6).

### Tests

- [x] T077 [P] [US5] Tests de `ListUsedDraws` y `DeleteUsedDraw` en `BT/groups/application/UsedDrawsServicesTest.java`: lista del más reciente al más antiguo con fecha, grupos y nombres vigentes, hermanos ausentes del roster no se muestran, borrar es definitivo y aplica `lockCommunity` y `HistoryRetention`, el siguiente `generate` reproduce el historial sin el reparto borrado (FR-019; data-model.md `groups_used_draw.marked_at`, `groups_used_draw.id`)
- [x] T078 [P] [US5] Tests MockMvc en `BT/groups/infrastructure/UsedDrawsAccessIT.java`: `GET /api/random-groups/used` y `DELETE /api/random-groups/used/{usedDrawId}` con moderador propio y administrador (con `communityId`), registrado `403`, moderador de A sobre B `403` con `communityId` y `404` por id de reparto, mismo cuerpo exista B o no, desactivada: lista `200` y borrar `409 COMMUNITY_DEACTIVATED`, `401` sin sesión, `Cache-Control: no-store`, como mucho 60 repartos, y el listado con 60 repartos de 80 hermanos responde en menos de 300 ms (FR-019, FR-021; SC-008; plan, Performance Goals)
- [x] T079 [P] [US5] Tests del cliente en `A/hooks/groups/__tests__/use-used-draws.test.tsx` y `A/screens/groups/__tests__/History.test.tsx`: estados de carga, vacío, error y contenido con `StateView`, tarjetas por reparto con fecha, grupos y nombres, borrar con `AlertDialog` y recarga, «Historial» visible solo para moderador y administrador, comunidad desactivada permite consultar y rechaza borrar con mensaje, 48 px, etiquetas y escalado al 200 % (FR-019, FR-021, FR-026)

### Implementación

- [x] T080 [US5] Puertos `ListUsedDraws` y `DeleteUsedDraw` con sus servicios en `B/groups/application/` (`@Transactional` en el borrado con `lockCommunity` y purga) (FR-019; depende de T055)
- [x] T081 [US5] `listUsedRandomGroups` y `deleteUsedRandomGroups` en `B/groups/infrastructure/in/rest/RandomGroupsController.java` con mapper de `UsedDrawView` a `UsedRandomGroups` y cableado en `GroupsConfig` (FR-019; depende de T080)
- [x] T082 [US5] Cliente: `listUsedRandomGroups` y `deleteUsedRandomGroups` en `A/lib/api/random-groups-api.ts`, `A/hooks/groups/use-used-draws.tsx`, `A/screens/groups/history.tsx`, ruta `A/app/(app)/(tabs)/comunidad/historial.tsx` y `Stack.Screen` en `A/app/(app)/(tabs)/comunidad/_layout.tsx`, acceso «Historial» en `A/screens/groups/index.tsx`, textos en `A/i18n/es/groups.ts` y título en `A/i18n/es/navigation.ts` (R12)

**Checkpoint**: las seis historias completas.

---

## Phase 9: Polish & Cross-Cutting Concerns

**Purpose**: documentación, propuesta al padre del harness, accesibilidad manual, prueba manual y gates.

- [x] T083 Actualizar `.agents/context/dominio.md`: glosario (Matrimonio, Soltero, Unidad de reparto, Reparto usado, Ciclo), la regla de negocio de grupos (deja de decir que todos los repartos son efímeros y recoge matrimonios, historial y ficha) y el contexto `groups` con persistencia, sin duplicar lo de la spec (spec § Al cerrar la feature)
- [x] T084 Proponer, sin aplicar hasta el OK, ampliar la regla 13 de `AGENTS.md` con `groups` (plan § Pendientes), y dejar anotada la FK compuesta `(spouse_id, community_id)` como endurecimiento para un despliegue posterior (propuesto al usuario en el informe final)
- [ ] T085 **Manual**: ejecutar quickstart.md § 3 con datos sintéticos y cronometrar a una persona que no conoce la pantalla: registrar un matrimonio y marcar un reparto en menos de 1 minuto cada cosa y a la primera (SC-010, pasos 1 y 4), pasos 2, 3, 5, 6, 7 y 8, y SC-005 en servidor real con 80 hermanos, 20 grupos y 60 repartos
- [ ] T086 **Manual**: revisión de accesibilidad (FR-026, principio VII) en el interruptor, el botón de marcado, la ficha de matrimonio y el historial: VoiceOver y TalkBack con etiquetas, fuente al 200 % sin cortes, movimiento reducido, contraste AA en claro y oscuro, objetivos ≥ 48 px, matrimonio identificado por texto y no por color (quickstart § 3, paso 9)
- [ ] T087 **Manual**: revisar con `docker logs` del borde y del backend, tras T085, que no constan nombres, ids de hermano, vínculos ni fichas (FR-025, SC-007), y repasar uno a uno FR-001 a FR-028 y SC-001 a SC-012, diciendo cuáles se cumplen y cuáles no
- [ ] T088 Gates finales: `npx --yes @redocly/cli@2.76.0 lint api/openapi.yaml --config api/redocly.yaml`, `cd backend && ./mvnw -B verify` con `JAVA_HOME` en Java 25 (y `TESTCONTAINERS_RYUK_DISABLED=true` si hace falta; incluye `ModularityTest` y `ArchitectureTest`), `cd app && npm run lint && npm run typecheck && npm test && npx expo export -p web`, `npm run api:check`, y cada `D/tests/*.sh` con Docker en marcha (`smoke.sh` con el puerto 8088 libre); `MINIMUM_APP_VERSION` sin cambios

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: sin dependencias; la fusión del contrato va primero. T002 y T003 dependen de T001; T005 de T004.
- **Foundational (Phase 2)**: depende de Setup y bloquea todas las historias. T013 y T014 antes de T015 y T019; T015 antes de T016; T016 y T017 antes de T018.
- **User Stories (Phase 3+)**: dependen de Foundational. Orden de entrega: US1, US2, US3 y US6 (P1), US4 y US5 (P2).
- **Polish (Phase 9)**: depende de las historias deseadas; T085 a T087 son manuales y no se cierran en local.

### User Story Dependencies

- **US1**: solo Foundational.
- **US2**: Foundational y US1 para ver matrimonios reales (los tests de dominio usan rosters sintéticos y pueden empezar antes).
- **US3**: US2 (`UnitDeal`, `GenerateRandomGroupsService`, controlador y pantalla).
- **US6**: US1 (divorcio en borrado y traslado) y US3 (repartos usados que borrar y exportar).
- **US4**: US2 y US3 (`UnitDeal` y `CompanionSearch`).
- **US5**: US3 (servicio y repositorio del historial).

### Within Each User Story

- Capa a capa: dominio, aplicación, adaptadores, cliente; en cada capa el test va antes que la implementación y se ve fallar.
- Contrato fusionado y generado (T001 a T003) antes del backend y del cliente; nada generado se edita a mano.
- Ficheros compartidos entre historias, en serie: `DeleteMemberService` y `TransferMemberService` (T029 y T066), `UnitDeal` (T038 y T074), `CompanionSearch` (T053 y T075), `RandomGroupsController` (T040, T056, T067, T081), `A/screens/groups/index.tsx` (T041, T057, T076, T082) y `A/i18n/es/groups.ts`.

### Parallel Opportunities

- En Setup, T002, T003 y T004.
- En Foundational, T006 a T012 (tests, ficheros distintos), T013 y T014, y T018, T019 y T020 tras sus dependencias.
- En cada historia, todos los tests marcados [P] a la vez (dominio, aplicación, adaptadores y cliente); backend y cliente en paralelo una vez fijado el contrato.
- US1 y US2 en paralelo tras Foundational salvo T038 en adelante, que esperan a que el roster lleve matrimonios; US5 y US4 en paralelo tras US3 (tocan `UnitDeal` y `CompanionSearch` solo US4).
- No marcar [P] dos tareas del mismo módulo Maven que compilen a la vez sobre `target/` si se ejecutan con agentes en la misma rama: se solapan.

---

## Parallel Example: User Story 3

```bash
Task: "Tests de CompanionHistory.replay en BT/groups/domain/CompanionHistoryTest.java"
Task: "Tests de HistoryRetention.toPurge en BT/groups/domain/HistoryRetentionTest.java"
Task: "Tests de CompanionSearch en BT/groups/domain/CompanionSearchTest.java"
Task: "Tests de AesGcmDrawTickets en BT/groups/infrastructure/out/tickets/AesGcmDrawTicketsTest.java"

Task: "Tests del cliente en A/hooks/groups/__tests__/use-mark-draw-used.test.tsx"
```

---

## Implementation Strategy

### MVP First (US1 + US2 + US3 + US6)

1. Phase 1 Setup y Phase 2 Foundational.
2. Phase 3 US1 (matrimonios) y Phase 4 US2 (generar sin separar).
3. Phase 5 US3 (marcar y no repetir) y Phase 6 US6 (privacidad): son P1 y no se publica sin ellas.
4. **STOP y validar**: quickstart § 2 y § 3 pasos 1 a 4, `./mvnw -B verify`, `D/tests/test-restore.sh`.

### Incremental Delivery

1. Setup + Foundational (migraciones, roster con matrimonio, persistencia del historial).
2. US1: registrar matrimonios.
3. US2: grupos mixtos con matrimonios enteros.
4. US3: historial y rotación.
5. US6: borrado, copia de datos, restauración y aviso.
6. US4: separar a los matrimonios.
7. US5: consultar y corregir el historial.
8. Polish: docs, pruebas manuales y gates.

### Parallel Team Strategy

1. Un equipo cierra Setup + Foundational.
2. Con Foundational cerrada: US1 (módulo `community` y su cliente) en paralelo con los tests de dominio de US2 y US3 (`groups`, rosters sintéticos).
3. US6 y US5 al final, en backend y cliente separados.

---

## Notes

- [P] = ficheros distintos, sin dependencias.
- [Story] enlaza la tarea con su historia.
- Verificar que cada test falla antes de implementar.
- Nada generado se edita a mano; `backend/pom.xml` no cambia.
- Sin comentarios en código ni configuración; textos de interfaz en `A/i18n/es`; ni datos reales ni secretos en el repo.
- Migraciones compatibles con el backend anterior (regla 11); contrato aditivo (regla 12); supresiones y restauración (regla 13).
