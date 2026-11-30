# Data Model: Grupos aleatorios

**Feature**: `005-grupos-aleatorios` | **Plan**: [plan.md](./plan.md) | **Research**: [research.md](./research.md)

Sin persistencia: ni tablas, ni columnas, ni migraciones Flyway, ni eventos. Todo lo de abajo vive en memoria durante
una petición (backend) o mientras la pantalla está montada (cliente).

## Datos personales

| Dato | Origen | Por qué hace falta | Dónde aparece |
|---|---|---|---|
| Nombre del hermano | `community` (`Member.name.givenName`) | es lo que se reparte y se muestra (FR-009) | respuesta HTTP y pantalla |
| Apellidos del hermano (opcional) | `community` (`Member.name.surnames`) | distinguir y ordenar (FR-009) | respuesta HTTP y pantalla |

No se leen ni se transmiten ids de hermano, contacto, consentimiento, vínculo con usuario ni responsable. No se guarda
quién pidió el reparto, ni cuándo, ni con cuántos grupos (FR-007).

## Dominio (`groups.domain`, Java puro)

### `GroupCount` (value object)

- `int value`, 2 ≤ value ≤ 20; fuera de rango lanza `GroupsFieldInvalid("groupCount", "INVALID_FORMAT")`.
- Las constantes `MIN = 2` y `MAX = 20` son la única fuente del rango en el backend.

### `GroupMember` (value object)

- `String givenName` (no vacío), `Optional<String> surnames`.
- Iguales por valor; dos hermanos homónimos son dos instancias distintas en la lista y ambos aparecen (caso límite).

### `Group` (value object)

- `int number` (1..N), `List<GroupMember> members` (inmutable, puede estar vacía).

### `Draw` (resultado del sorteo, value object)

- `List<Group> groups`, ordenados por `number`.
- Factoría `Draw.of(List<GroupMember> roster, GroupCount count, RandomGenerator random)`:
  1. Copia el roster con su índice original.
  2. Fisher-Yates sobre la copia (σ) y sobre los números 1..N (π).
  3. Posición i de σ → grupo π(i mod N).
  4. En cada grupo, ordena por índice original (el roster llega en orden de directorio).
- Invariantes, comprobadas por test y no en tiempo de ejecución:
  - exactamente N grupos numerados 1..N;
  - el multiconjunto de miembros es el del roster (cobertura y unicidad);
  - max(tamaño) − min(tamaño) ≤ 1;
  - si M < N, exactamente M grupos de 1 y N − M vacíos;
  - cada reparto etiquetado válido es equiprobable.

### `Requester` (value object)

- `RequesterRole role` (`REGISTERED`, `MODERATOR`, `ADMINISTRATOR`), `UUID communityId` (la del usuario).

### `GroupingPolicy` (servicio de dominio)

| Regla | Resultado |
|---|---|
| administrador sin comunidad pedida | `GroupsFieldInvalid("communityId", "REQUIRED")` → 422 |
| registrado o moderador sin comunidad pedida | usa la suya |
| registrado o moderador con otra comunidad | `GroupsDomainException("FORBIDDEN")` → 403, antes de leer nada |
| comunidad inexistente (solo alcanzable por el administrador) | `GroupsDomainException("NOT_FOUND")` → 404 |
| comunidad desactivada | `GroupsDomainException("COMMUNITY_DEACTIVATED")` → 409, todos los roles |

### Excepciones

- `GroupsDomainException(String code)` y `GroupsFieldInvalid(String field, String code)`; mensajes sin datos
  personales.

## Aplicación (`groups.application`)

| Puerto | Tipo | Firma |
|---|---|---|
| `GenerateRandomGroups` | entrada | `Draw generate(Requester requester, Optional<UUID> communityId, GroupCount count)` |
| `CommunityRosters` | salida | `Optional<Roster> rosterOf(UUID communityId)`; `Roster(boolean active, List<GroupMember> members)` |

`GenerateRandomGroupsService(CommunityRosters rosters, RandomGenerator random)`: `GroupingPolicy` resuelve la comunidad
→ `rosters.rosterOf` → 404 si vacío → 409 si `!active` → `Draw.of`. Sin `@Transactional` propio: la lectura
transaccional es la de `CommunityApi.roster`.

## Infraestructura (`groups.infrastructure`)

- `in/rest/RandomGroupsController` implementa `RandomGroupsApi` generado; `RequesterResolver` sobre
  `IdentityApi.currentUser()` (sin usuario → 401); `RandomGroupsMapper` de `Draw` a `RandomGroups`;
  `GroupsProblemHandler` (`@RestControllerAdvice(basePackages = "…groups")`, logs solo con `code` y `status`).
- `out/community/CommunityRostersAdapter` sobre `CommunityApi.roster` (traduce `RosterMember` a `GroupMember`).
- `config/GroupsConfig`: bean `RandomGenerator` = `new SecureRandom()` con calificador propio del módulo y bean del
  servicio.

## API raíz nueva en `community`

Ver [contracts/community-roster-api.md](./contracts/community-roster-api.md): `CommunityApi.roster(UUID)` →
`Optional<CommunityRoster(boolean active, List<RosterMember(givenName, Optional surnames)>)>`, en orden de
`DirectoryOrder`, transacción de solo lectura.

## Cliente (`app/src`)

| Elemento | Forma | Reglas |
|---|---|---|
| `GroupCountState` (`lib/groups/group-count.ts`) | `number` | inicial 2; `increment`/`decrement` saturan en 2 y 20 |
| `RandomGroupsResult` (`lib/api/random-groups-api.ts`) | `{ ok: true; groups: RandomGroup[] }` o fallo `{ ok: false; status; code?; fieldErrors? }` | tipos de `components['schemas']` generados |
| Estado del hook `useRandomGroups` | `idle`, `loading`, `ready`, `empty` (todos los grupos vacíos), `deactivated`, `forbidden`, `error` | solo en `useState`; número de petición para descartar respuestas viejas; se limpia al cambiar de comunidad y al desmontar |
| Texto para copiar (`lib/groups/groups-text.ts`) | `string` | un bloque por grupo: «Grupo N» y un nombre por línea («Nombre Apellidos» o solo nombre); los vacíos con «(vacío)»; nada más |

## Transiciones de estado (pantalla)

```text
idle ──Generar──▶ loading ──200 con hermanos──▶ ready ──Volver a sortear / cambiar N y Generar──▶ loading
                     │──200 todos vacíos──▶ empty
                     │──409──▶ deactivated
                     │──403 FORBIDDEN──▶ forbidden
                     │──401 / 403 pasos pendientes──▶ (sesión: login o paso pendiente)
                     └──red / 5xx──▶ error
cambio de comunidad (administrador) o salida de la pantalla ──▶ idle (resultado descartado)
```
