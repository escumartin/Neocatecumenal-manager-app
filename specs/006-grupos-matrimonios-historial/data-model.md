# Data Model: Grupos aleatorios con matrimonios, mezcla e historial

**Feature**: `006-grupos-matrimonios-historial` | **Plan**: [plan.md](./plan.md) | **Research**: [research.md](./research.md)

## Datos personales

| Dato | Módulo | Por qué hace falta | Quién lo ve | Conservación | Borrado |
|---|---|---|---|---|---|
| Matrimonio (`community_member.spouse_id`) | `community` | repartir sin separar o separando cónyuges, mezclar y no contar al cónyuge como compañero (FR-001, FR-007, FR-011, FR-018) | moderador de la comunidad y administradores; en los repartos, como agrupación | mientras ambos sean hermanos de la misma comunidad | a mano, al borrar o trasladar a cualquiera de los dos; en la restauración, por `apply-erasures.sql` |
| Presencia en un reparto usado (`groups_used_draw_member`) | `groups` | no repetir compañeros (FR-016, FR-017) | moderador de la comunidad y administradores | mientras esté entre los 60 más recientes de la comunidad y tenga al menos 2 integrantes actuales | a mano (reparto entero), al borrar o trasladar al hermano, en la restauración |
| Fecha del marcado (`groups_used_draw.marked_at`) | `groups` | ordenar la reproducción de ciclos y la recencia (FR-016, FR-017 b) | ídem | ídem | ídem |

No se guarda: sexo, estado civil, fecha de boda, quién marcó el reparto, la opción «No separar matrimonios», nombres
copiados, repartos no marcados.

## Migraciones Flyway (aditivas, regla 11)

### `V9__community_spouse.sql`

```text
alter table community_member
  add column spouse_id uuid
    constraint fk_community_member_spouse references community_member (id) on delete set null
    constraint uk_community_member_spouse unique,
  add constraint ck_community_member_spouse_not_self check (spouse_id <> id);
```

El backend anterior no mapea la columna: lee y escribe como hoy; al borrar a un casado, la FK deja al otro soltero. Si
el backend anterior traslada a un casado, el vínculo queda cruzado entre comunidades: el nuevo lo ignora al leer (solo
reconoce vínculos recíprocos de la misma comunidad) y `community` lo limpia en escritura: al registrar o deshacer un
matrimonio de cualquiera de los implicados (se anulan antes todos los `spouse_id` que apunten a ellos) y en cualquier
guardado del hermano, que persiste el cónyuge validado (R1).

### `V10__groups_used_draw.sql`

```text
create table groups_used_draw (
    id           uuid        primary key,
    community_id uuid        not null,
    group_count  smallint    not null check (group_count between 2 and 20),
    marked_at    timestamptz not null
);
create index idx_groups_used_draw_community_marked on groups_used_draw (community_id, marked_at, id);

create table groups_used_draw_member (
    used_draw_id uuid     not null references groups_used_draw (id) on delete cascade,
    member_id    uuid     not null,
    group_number smallint not null check (group_number between 1 and 20),
    primary key (used_draw_id, member_id)
);
create index idx_groups_used_draw_member_member on groups_used_draw_member (member_id);
```

Sin FK hacia `community` (un módulo no comparte esquema con otro). El backend anterior no toca estas tablas.

## `community`

### Dominio

- `Member` gana `Optional<MemberId> spouse()`; `restore(...)` recibe el cónyuge ya validado por el adaptador
  (recíproco y de la misma comunidad, si no, vacío).
- `Marriage` (servicio de dominio):
  - `register(Actor, Community, Member a, Member b)`: misma comunidad, distintos, ambos sin vínculo; la comunidad
    activa; actor moderador de esa comunidad o administrador. El servicio, en la misma transacción y antes de escribir,
    anula todo `spouse_id` que apunte a `a` o a `b` (`MemberRepository.clearSpouseReferencesTo`).
  - `dissolve(Actor, Community, Member a)`: `a` tiene vínculo; mismas reglas de actor y comunidad activa; deshace los
    dos lados, con la misma anulación previa.
  - Lectura del cónyuge: mismas reglas que leer al hermano (en comunidad desactivada, solo el administrador).
  - `Member.transferTo` y el borrado llaman a `Member.divorce()` en los dos agregados, sin comprobar estado de la
    comunidad (el borrado por supresión sigue en comunidad desactivada).
- Errores: `MEMBER_ALREADY_MARRIED` (409), `MEMBER_NOT_MARRIED` (409), `SPOUSE_IS_SAME_MEMBER` (422 en `spouseId`),
  cónyuge inexistente o de otra comunidad → `MEMBER_NOT_IN_COMMUNITY` (422 en `spouseId`, no revela si existe),
  `COMMUNITY_DEACTIVATED` (409), `FORBIDDEN` (403) para el registrado.

### Aplicación

| Puerto | Tipo | Firma |
|---|---|---|
| `RegisterMarriage` | entrada | `MemberView register(Actor, MemberId, MemberId spouseId)` |
| `DissolveMarriage` | entrada | `void dissolve(Actor, MemberId)` |
| `CommunityEvents` | salida | `publish(MemberDeleted)`, `publish(MemberTransferred)` |

`DeleteMemberService` y `TransferMemberService` deshacen el matrimonio (bloqueando al cónyuge en orden de id) y publican
su evento antes de terminar la transacción. Logs sin ids de cónyuge (FR-025): solo `actorId`.

### API raíz (ver [contracts/community-api.md](./contracts/community-api.md))

- `RosterMember(UUID id, String givenName, Optional<String> surnames, Optional<UUID> spouseId)`.
- `Optional<UUID> communityOfMember(UUID memberId)`.
- Eventos `MemberDeleted(UUID memberId, UUID communityId)` y `MemberTransferred(UUID memberId, UUID fromCommunityId,
  UUID toCommunityId)`.

## `groups`

### Dominio (Java puro)

| Tipo | Forma | Reglas |
|---|---|---|
| `MemberRef` | `UUID value` | id de hermano de `community` |
| `GroupMember` | `MemberRef id, String givenName, Optional<String> surnames, Optional<MemberRef> spouse` | `givenName` no vacío; el id nunca sale por REST |
| `Unit` | `Couple(GroupMember, GroupMember)` o `Single(GroupMember)` | se construye desde el roster con matrimonios recíprocos |
| `SplitMode` | `KEEP_COUPLES`, `SEPARATE_COUPLES` | por defecto `KEEP_COUPLES` |
| `Group` | `int number, List<GroupMember> members` | orden de directorio; cónyuges juntos seguidos en la posición del primero (FR-012) |
| `Draw` | `List<Group> groups, SplitMode mode, boolean unevenSizes` | N grupos 1..N; cobertura y unicidad; `KEEP_COUPLES`: cónyuges juntos, matrimonios por grupo ≤ 1 de diferencia, tamaño ≤ 2 y `unevenSizes` si es 2; `SEPARATE_COUPLES`: cónyuges separados si N ≥ 2, tamaño y casados por grupo ≤ 1 |
| `UnitDeal` | `static Draw deal(Roster, GroupCount, SplitMode, RandomGenerator)` | construcción de R6; sin matrimonios y `KEEP_COUPLES` delega en el algoritmo de la 005 |
| `UsedDraw` | `UUID id, UUID communityId, int groupCount, Instant markedAt, Map<MemberRef, Integer> groupOf` | ≥ 2 integrantes |
| `CompanionHistory` | `static CompanionHistory replay(List<UsedDraw>, Roster)` | ciclos de FR-016; `repeated(i, j)`, `lastPosition(i, j)`, `cycleStart(member)`; ignora ids fuera del roster y al cónyuge actual; no decide purgas |
| `DrawCost` | `long repeats, long recency` | `Comparable`, lexicográfico (FR-017) |
| `SearchBudget` | `Duration limit, long maxIterations, LongSupplier nanoTime` | lo que llegue antes |
| `CompanionSearch` | `static SearchOutcome search(Roster, GroupCount, SplitMode, CompanionHistory, SearchBudget, RandomGenerator)` | `SearchOutcome(Draw best, DrawCost bestCost, DrawCost baselineCost)`; `bestCost ≤ baselineCost`; sin pesos devuelve la construcción |
| `PendingDraw` | `UUID drawId, UUID communityId, Instant issuedAt, int groupCount, Map<MemberRef, Integer> groupOf` | lo que viaja cifrado en la ficha |
| `HistoryRetention` | `static Set<UUID> toPurge(List<UsedDraw>, Roster)` | única responsabilidad de purga: más allá de los 60 repartos más recientes de la comunidad y con < 2 integrantes actuales; no purga por ciclo |
| Movimientos de búsqueda | dentro de `CompanionSearch` | con `SEPARATE_COUPLES`, «casado por soltero» solo si los casados por grupo siguen a diferencia ≤ 1 y el casado no cae con su cónyuge |
| `GroupingPolicy` | amplía la de la 005 | `resolveCommunity` (generar, igual); `resolveManagedCommunity` (marcar, ver y borrar historial, copia): registrado → `FORBIDDEN`; moderador de otra comunidad → `FORBIDDEN` (con `communityId`) o `NOT_FOUND` (por id de reparto o de hermano); desactivada → `COMMUNITY_DEACTIVATED` solo en escrituras |

### Aplicación

| Puerto | Tipo | Firma |
|---|---|---|
| `GenerateRandomGroups` | entrada | `GeneratedDraw generate(Requester, Optional<UUID> communityId, GroupCount, SplitMode)`; `GeneratedDraw(Draw, Optional<String> drawToken)` |
| `MarkDrawUsed` | entrada | `MarkResult mark(Requester, String drawToken)`; `MarkResult(UsedDrawView, boolean created)`; si el reparto se borró o se purgó mientras la ficha seguía vigente, la ficha está revocada y responde 409 `DRAW_EXPIRED` (se comprueba otra vez tras `lockCommunity`) |
| `ListUsedDraws` | entrada | `List<UsedDrawView> list(Requester, Optional<UUID> communityId)` |
| `DeleteUsedDraw` | entrada | `void delete(Requester, UUID usedDrawId)` |
| `ListMemberUsedDraws` | entrada | `List<MemberUsedDrawView> list(Requester, UUID memberId)` |
| `ForgetMember` | entrada | `void forget(UUID memberId, UUID communityId)` (lo llama el oyente de eventos) |
| `PurgeUsedDraws` | entrada | `PurgeReport purgeAll()` (tarea horaria, una transacción por comunidad con `TransactionOperations`; un fallo en una no deshace las demás y cuenta en `PurgeReport.failed`): por comunidad con historial, `removeMembersNotIn` con el roster actual, borra repartos con < 2 integrantes y aplica `HistoryRetention` |
| `CommunityRosters` | salida | `Optional<Roster> rosterOf(UUID)`, `Optional<UUID> communityOfMember(UUID)`; `Roster(boolean active, List<GroupMember>)` |
| `UsedDrawRepository` | salida | `List<UsedDraw> findByCommunity(UUID)` (orden `marked_at, id`), `Optional<UsedDraw> findById(UUID)`, `boolean insertIfAbsent(UsedDraw)`, `void deleteAll(Set<UUID>)`, `void removeMember(UUID memberId)`, `int removeMembersNotIn(UUID communityId, Set<UUID> currentMembers)`, `int deleteUndersized(UUID communityId)`, `Set<UUID> communitiesWithHistory()`, `void lockCommunity(UUID)` |
| `DrawTickets` | salida | `String issue(PendingDraw)`, `Optional<PendingDraw> redeem(String, Instant now)`, `revoke(UUID drawId, Instant now)` (en memoria 12 h, registrada tras el commit) |

`UsedDrawView` y `MemberUsedDrawView` llevan nombres resueltos contra el roster actual, nunca ids hacia REST.

Escrituras (`mark`, `delete`, `forget` y cada comunidad de `purgeAll`, en su propia transacción): `@Transactional`, `lockCommunity` (bloqueo consultivo de
transacción por comunidad) → operación → `HistoryRetention.toPurge` → `deleteAll`. `generate` es de solo lectura.

### Infraestructura

- `in/rest`: `RandomGroupsController` implementa toda `RandomGroupsApi` generada (con `useTags=true` y
  `skipDefaultInterface=true` cada operación es abstracta): generar, marcar, listar, borrar y
  `exportMemberUsedRandomGroups`, delegando en sus casos de uso (`ListMemberUsedDraws` para la copia);
  `RandomGroupsMapper` (orden y `marriedWithNext`), `GroupsProblemHandler` ampliado.
- `in/events/CommunityMemberListener`: `@EventListener` de `MemberDeleted` y `MemberTransferred` → `ForgetMember`.
- `out/persistence`: entidades JPA de las dos tablas, `UsedDrawJpaAdapter`, `pg_advisory_xact_lock`.
- `out/tickets/AesGcmDrawTickets`: clave AES-256 generada al arrancar, nonce de 96 bits, base64url, TTL 12 h, tamaño
  máximo aceptado 8 KB.
- `config`: `GroupsConfig` (servicios, `SearchBudget` desde `neocat.groups.search.limit=PT1S` y
  `neocat.groups.search.max-iterations=5000000`), `UsedDrawPurgeJob` (`@Scheduled` cada hora, como `ErasurePurgeJob`).

## Cliente (`app/src`)

| Elemento | Forma | Reglas |
|---|---|---|
| Opción de reparto | `boolean` en `useState` de la pantalla | `true` al montar, no se persiste (FR-006) |
| `RandomGroupsResult` | gana `unevenSizes`, `drawToken?`, `marriedWithNext` | `drawToken` solo en memoria; se descarta al salir, al volver a sortear o al cambiar de comunidad (SC-007) |
| Ruta `gestion/hermanos/conyuge` | `Stack.Screen` en `gestion/_layout.tsx` con `formSheetOptions` | hoja de formulario, como `hermanos/nuevo` |
| Estado de marcado | `idle`, `marking`, `marked`, `expired`, `error` | `marked` deshabilita el botón; `error` deja el reparto para reintentar |
| `groups-text.ts` | texto para copiar o compartir | pareja como «Ana Pérez y Luis Gómez (matrimonio)» |
| Historial | `useUsedDraws(communityId)` | estados de carga, vacío, error y contenido; borrar con confirmación |

## Transiciones (marcado en la pantalla de grupos)

```text
ready(drawToken) ──Marcar como usado──▶ marking ──201/200──▶ marked
                                           │──409 DRAW_EXPIRED──▶ expired (pide volver a sortear)
                                           │──409 COMMUNITY_DEACTIVATED / 403──▶ mensaje, sin marcar
                                           └──red / 5xx──▶ error (reintentar con la misma ficha)
volver a sortear / salir / cambiar de comunidad ──▶ idle (ficha descartada)
```
