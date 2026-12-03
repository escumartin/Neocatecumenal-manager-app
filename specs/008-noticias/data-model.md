# Data Model: Noticias

**Feature**: `008-noticias` | **Fecha**: 2026-12-02 | **Plan**: [plan.md](./plan.md) | **Research**: [research.md](./research.md)

Módulo nuevo `news`. Nombres de dominio en inglés; entre paréntesis, el término del glosario. Instantes en UTC;
presentación en `Europe/Madrid`. `now` lo pasa el servicio desde el `Clock`.

## Módulo `news`

### Value objects (`news.domain`, Java puro)

| Tipo | Campos | Reglas |
|---|---|---|
| `NewsId` | `UUID value` | no nulo |
| `CommunityId` | `UUID value` | id de otro contexto, propio de `news` |
| `NewsTitle` (título) | `String value` | NFC, `strip`; vacío → `REQUIRED`; control o formato → `INVALID_FORMAT`; > 120 puntos de código → `TOO_LONG` (R7) |
| `NewsBody` (cuerpo) | `String value` | NFC, saltos a `\n`, `strip`; vacío → `REQUIRED`; control distinto de `\n` y `\t` → `INVALID_FORMAT`; > 4000 puntos de código → `TOO_LONG` (R7) |
| `NewsAuthor` (autor) | sellado: `Parish` \| `CommunityAuthor(CommunityId)` | inmutable tras el alta (FR-008) |
| `Actor` | `ActorRole role`, `CommunityId community` | `ADMINISTRATOR`, `MODERATOR`, `REGISTERED` |
| `NewsFieldInvalid` | `String field`, `String code` | errores de validación por campo |
| `NewsForbidden`, `NewsNotFound`, `ConcurrentModification` | — | `403`, `404`, `409` |

### Agregado `News` (noticia)

| Campo | Tipo | Regla |
|---|---|---|
| `id` | `NewsId` | asignado al crear |
| `author` | `NewsAuthor` | fijo |
| `title` | `NewsTitle` | editable |
| `body` | `NewsBody` | editable |
| `publishedAt` | `Instant` | `now` del alta; fijo (FR-004, FR-008) |
| `editedAt` | `Optional<Instant>` | `now` de la última edición con cambios |
| `version` | `long` | 0 al crear; +1 en cada edición con cambios |

Operaciones:

- `News.publish(id, author, title, body, now)`: crea publicada (sin borradores).
- `news.edit(expectedVersion, title, body, now)`: versión distinta → `ConcurrentModification`; sin cambios → no-op; con
  cambios → nuevos textos, `editedAt = now`, `version + 1`.
- `News.restore(...)`: rehidratación desde persistencia, sin validar `publishedAt`.
- `news.isExpired(cutoff)`: `publishedAt < cutoff`.

No hay estados: existe (publicada) o no existe (borrada o purgada).

### `NewsPolicy` (dominio)

- `requireCanCreate(Actor, NewsAuthor)`: administrador, cualquier autor; moderador, solo `CommunityAuthor(actor.community)`;
  resto → `NewsForbidden`.
- `canManage(Optional<Actor>, News)`: administrador siempre; moderador si la autora es su comunidad; resto `false`.
- `requireCanManage(Actor, News)`: `canManage` o `NewsForbidden`.

Matriz completa en [research.md](./research.md) R5.

### Puertos

| Puerto | Tipo | Operaciones |
|---|---|---|
| `ListNews` | in | `list(Optional<Actor>, AuthorFilter, page, size) → NewsSummaryPage` |
| `GetNews` | in | `get(Optional<Actor>, NewsId) → NewsView` |
| `PublishNews` | in | `publish(Actor, PublishNewsCommand) → NewsView` |
| `EditNews` | in | `edit(Actor, EditNewsCommand) → NewsView` |
| `DeleteNews` | in | `delete(Actor, NewsId)` |
| `PurgeExpiredNews` | in | `purge()` |
| `DeleteCommunityNews` | in | `deleteFor(CommunityId) → int` (lo llama el listener de `CommunityDeleted`) |
| `NewsRepository` | out | `save`, `find(NewsId, Instant cutoff)`, `page(AuthorFilter, Instant cutoff, page, size)`, `delete(NewsId)`, `deleteByCommunity(CommunityId)`, `deletePublishedBefore(Instant)` |
| `CommunityDirectory` | out | `lockForShare(CommunityId) → boolean`, `find(CommunityId) → Optional<CommunityInfo(number, active)>`, `numbers() → Map<CommunityId, Integer>` |

`AuthorFilter`: sellado `Any` \| `ParishOnly` \| `OfCommunity(CommunityId)`. `NewsView` y `NewsSummaryView` llevan
`authorLabel` (`Parish` o `CommunityNumber(CommunityId community, int number)`) y `canManage`; nunca usuarios. `excerpt` se calcula en `application` (R7).

Adaptadores: `IdentityCommunityDirectoryAdapter` en `infrastructure/out/identity/` (`IdentityApi.lockCommunityForShare`,
`IdentityApi.community` e `IdentityApi.communities()` para los números); `NewsPersistenceAdapter` (JPA); `NewsController` (REST);
`CommunityDeletedListener` (`@EventListener`); `NewsPurgeJob` (`@Scheduled`).

## Cambios en otros módulos

| Módulo | Cambio |
|---|---|
| `community` | raíz: `record CommunityDeleted(UUID communityId)`; `CommunityEvents.publish(CommunityDeleted)`; `DeleteCommunityService` publica tras `catalog.remove` |
| `identity` | `IdentitySecurityConfig`: `permitAll` para `GET /api/news` y `GET /api/news/*`; `PendingStepsAuthorization.isReachable` deja pasar esas dos rutas solo en `GET` |

## Persistencia

`V14__news.sql`:

```sql
create table news (
    id                  uuid          primary key,
    author_community_id uuid,
    title               varchar(120)  not null check (length(btrim(title)) > 0),
    body                varchar(4000) not null check (length(btrim(body)) > 0),
    published_at        timestamptz   not null,
    edited_at           timestamptz   check (edited_at is null or edited_at >= published_at),
    version             bigint        not null
);

create index idx_news_published on news (published_at desc, id desc);
create index idx_news_author_published on news (author_community_id, published_at desc, id desc);
```

- `author_community_id` nulo = parroquia. Sin FK a `identity_community` (R2).
- `varchar(n)` cuenta caracteres en PostgreSQL, coherente con el límite en puntos de código.
- El primer índice sirve la lista y la purga; el segundo, el filtro por comunidad y el borrado en cascada. El filtro
  «solo parroquia» usa el segundo con `author_community_id is null`.
- `NewsEntity` con `@Version`; mapeo explícito a `News`.

## Justificación de datos (FR-010, principio VIII)

| Campo | Por qué | Dato personal |
|---|---|---|
| `id` | identificar la noticia | no |
| `author_community_id` | autoría y permisos del moderador | no |
| `title`, `body` | contenido del aviso | no por diseño; el formulario avisa de no incluirlos |
| `published_at` | orden, fecha mostrada y retención de un año | no |
| `edited_at` | indicar que fue editada (US2-3) | no |
| `version` | edición concurrente (FR-008) | no |

No se guardan `created_by` ni `edited_by` (FR-010, SC-005).

## Ciclo de vida

```text
(alta) → publicada ──edición──▶ publicada (editedAt, version+1)
            │
            ├── borrado por moderador o administrador ──▶ eliminada
            ├── borrado de su comunidad (CommunityDeleted) ──▶ eliminada
            └── publishedAt < ahora − 1 año (job diario y filtro en lectura) ──▶ eliminada
```

## Restauración y supresiones

- `deploy/sql/apply-erasures.sql`: sin cambios (ninguna columna con usuarios).
- `deploy/tests/test-restore.sh`: `seed` con una noticia de la comunidad 1 y otra de la parroquia; se comprueba que se
  restauran (R13).
