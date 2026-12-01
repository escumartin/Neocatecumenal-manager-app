# Contrato interno: API raíz de `community` usada por `groups`

**Feature**: `006-grupos-matrimonios-historial` | Amplía [005 › community-roster-api.md](../../005-grupos-aleatorios/contracts/community-roster-api.md)

Paquete raíz `io.github.escumartin.neocatecumenal.community`. `groups` solo depende de estos tipos; `community` no
importa nada de `groups`.

## `CommunityApi`

| Método | Devuelve | Reglas |
|---|---|---|
| `roster(UUID communityId)` | `Optional<CommunityRoster>` | sin cambios de semántica: vacío si no existe; transacción de solo lectura; orden de `DirectoryOrder` |
| `communityOfMember(UUID memberId)` | `Optional<UUID>` | nuevo; vacío si el hermano no existe; solo lectura; no revela nada más |

## `RosterMember`

```text
RosterMember(UUID id, String givenName, Optional<String> surnames, Optional<UUID> spouseId)
```

- `id` y `spouseId` son nuevos. `spouseId` solo está presente si el vínculo es recíproco y los dos hermanos son de la
  misma comunidad (lectura defensiva, R1).
- Sigue sin contacto, consentimiento, usuario vinculado ni responsable.

## Eventos publicados (síncronos, dentro de la transacción del caso de uso)

| Evento | Cuándo | Consumidor |
|---|---|---|
| `MemberDeleted(UUID memberId, UUID communityId)` | `DeleteMemberService`, tras deshacer el matrimonio y antes del `commit` | `groups`: quita al hermano de todos los repartos usados, borra los que quedan con < 2 integrantes y purga |
| `MemberTransferred(UUID memberId, UUID fromCommunityId, UUID toCommunityId)` | `TransferMemberService`, solo si cambia de comunidad | `groups`: quita al hermano de los repartos de `fromCommunityId` y purga; en la de destino empieza sin historial |

Se publican con un puerto de salida `CommunityEvents` y un adaptador sobre `ApplicationEventPublisher`, como
`identity.IdentityEventPublisher`. El consumidor usa `@EventListener`: si falla, falla el borrado o el traslado entero
(FR-022 exige que no quede rastro). Los eventos solo llevan ids, nunca nombres.

## Lo que no cambia

- `community` no conoce los repartos: el borrado de comunidad sigue exigiendo comunidad vacía (`COMMUNITY_NOT_EMPTY`) y,
  como un reparto se borra al quedar con menos de 2 integrantes, una comunidad sin hermanos no tiene historial.
