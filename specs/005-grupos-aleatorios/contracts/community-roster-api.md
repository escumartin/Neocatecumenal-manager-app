# Contrato: API de módulo de `community` para `groups`

**Feature**: `005-grupos-aleatorios` | **Decisión**: [research.md](../research.md) R2, R3

Dependencias en un solo sentido: `groups → community` y `groups → identity`, solo por sus raíces. `community` no importa
nada de `groups` y no gana dependencias nuevas. `ApplicationModules.verify()` lo comprueba.

## Tipos nuevos en la raíz de `community`

| Tipo | Forma | Uso |
|---|---|---|
| `CommunityApi` | interfaz, implementada por `community.application.service.CommunityApiService` | API pública del módulo; hoy solo la necesita `groups` |
| `CommunityRoster` | `record(boolean active, List<RosterMember> members)` | estado de la comunidad y sus hermanos, ya en orden de directorio |
| `RosterMember` | `record(String givenName, Optional<String> surnames)` | solo el nombre: ni id, ni contacto, ni consentimiento, ni vínculo con usuario |

## `CommunityApi`

| Método | Semántica |
|---|---|
| `Optional<CommunityRoster> roster(UUID communityId)` | lectura sin control de actor, en transacción de solo lectura; vacío si la comunidad no existe; incluye las desactivadas con `active = false`; los hermanos en el orden de `DirectoryOrder` (apellidos, después nombre; sin apellidos, por nombre) |

El control de quién puede pedir el reparto de qué comunidad es regla de `groups` (`GroupingPolicy`), que lo aplica
antes de llamar a `roster`: un registrado o moderador que pide otra comunidad recibe `403` sin que se consulte nada.

## Lo que no cambia

- `community` no publica eventos nuevos ni gana tablas, columnas o migraciones.
- `MemberAccessPolicy`, `ListMembers` y `/api/members` siguen igual.
- `package-info.java` de `community` no cambia; el de `groups` declara
  `allowedDependencies = {"identity", "community", "generated"}`.
