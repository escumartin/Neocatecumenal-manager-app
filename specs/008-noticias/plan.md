# Implementation Plan: Noticias

**Branch**: `feat/008-noticias` | **Date**: 2026-12-02 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `specs/008-noticias/spec.md`

## Summary

Implementa el contexto 6, Noticias: avisos públicos de la parroquia y de sus comunidades. Cualquiera, sin sesión, ve la
lista paginada y el detalle desde una portada pública con acceso a iniciar sesión; el moderador publica, edita y borra las
de su comunidad; el administrador, las de cualquiera y en nombre de la parroquia.

Enfoque técnico:

- Módulo Modulith nuevo `news` con el agregado `News` (autor sellado `Parish` | `CommunityAuthor`, título, cuerpo,
  `publishedAt`, `editedAt`, `version`) y `NewsPolicy` (R1, R5).
- `GET /api/news` y `GET /api/news/{newsId}` públicos con sesión opcional (`canManage`); `POST`, `PUT`, `DELETE`
  autenticados (R4).
- Borrado en cascada por evento `CommunityDeleted` publicado por `community` y consumido de forma síncrona en `news`,
  sin FK entre módulos (R2).
- Purga diaria a un año de la publicación y el mismo corte en lectura (R9). Edición concurrente con `version` (R6).
- Texto plano guardado tal cual y pintado con `Text`; extracto calculado en el servidor (R7).
- Contrato 0.7.0 → 0.8.0 solo aditivo: `MINIMUM_APP_VERSION` no cambia (R11). Migración `V14` que solo crea tabla (R12).
- Cliente: portada pública `/inicio` y pestaña `noticias`; `reservas` pasa a `gestion` para no superar cinco pestañas,
  con redirección desde `/reservas` (R10).

## Technical Context

**Language/Version**: Java 25 (backend); TypeScript strict (cliente)

**Primary Dependencies**: Spring Boot 4, Spring Modulith 2.2, Spring Data JPA, Spring Security, Flyway (existentes);
Expo, Expo Router (`NativeTabs`), NativeWind, React Native Reusables, `openapi-fetch` (existentes). Sin dependencias
nuevas. Generación: `openapi-generator-maven-plugin` existente; aparece la interfaz `NewsApi` (etiqueta `news`) en
`generated.api`.

**Storage**: PostgreSQL 18. Migración nueva `V14__news.sql`, solo `create table` e índices (R12).

**Testing**: JUnit 5 y AssertJ sin Spring (`NewsTitle`, `NewsBody`, `News`, `NewsPolicy`, extracto, servicios con
puertos en memoria); Testcontainers (orden, paginación, filtros, purga con `Clock` fijo, cascada al borrar comunidad y su
carrera con el alta, optimistic lock); MockMvc (matriz de permisos, públicos con token caducado, `401` en escrituras,
ausencia de datos de usuario, logs sin textos); `ArchitectureTest` y `ModularityTest`; `deploy/tests/test-update.sh` y
`test-restore.sh`; cliente con `jest-expo` y Testing Library ([quickstart.md](./quickstart.md) § 2).

**Target Platform**: servidor Linux (JVM) y cliente Expo web, iOS y Android

**Project Type**: web-service + cliente móvil/web

**Performance Goals**: portada con la primera noticia en < 5 s en 4G con 200 noticias (SC-001): página de 20 resúmenes
(≈ 6 KB), dos consultas (página y números de comunidad).

**Constraints**:

- Endpoints de lectura sin sesión; escrituras con sesión y rol.
- Sin datos de usuario en la tabla, en las respuestas ni en los logs (FR-010, SC-005).
- Texto plano sin interpretar (FR-012).
- `Europe/Madrid` para la purga y la presentación.
- Reglas 11, 12 y 13 de `AGENTS.md`; máximo cinco pestañas (`DESIGN.md` y límite de Android).

**Scale/Scope**:

- Backend: módulo `news` (1 agregado, 7 casos de uso, 2 puertos de salida); `community` (1 evento);
  `identity` (2 reglas de seguridad y 2 rutas alcanzables con pasos pendientes); 1 migración.
- Contrato: 5 operaciones (`listNews`, `getNews`, `publishNews`, `updateNews`, `deleteNews`), 7 esquemas, 2 respuestas.
- Cliente: portada pública con detalle; pestaña de noticias con lista, detalle, alta, edición, borrado y filtro;
  traslado de `reservas` a `gestion`.

## Dependencies

- **002 Identidad y acceso** (implementada): `IdentityApi.currentUser`, `community`, `lockCommunityForShare`; cadena de
  seguridad. Se añaden dos `permitAll`.
- **003 Comunidades y hermanos** (implementada): `DeleteCommunityService`, `CommunityEvents`. Se añade
  `CommunityDeleted` ([contracts/community-api.md](./contracts/community-api.md)).
- **004 Despliegue** (implementada): `test-update.sh`, `test-restore.sh`, `MINIMUM_APP_VERSION` (sin cambio).
- **007 Agenda** (implementada): patrones de purga, `version`, `canManage`, `FreeText` y paginación.

## Reutilización

| Pieza | Acción | Justificación |
|---|---|---|
| `api/openapi.yaml` | UPDATE | fusión del borrador 0.8.0, solo aditiva |
| `FreeText`, `ValidationErrors` (raíz) | REUSE | validación de textos y errores por campo |
| `agenda` `EventPurgeJob`, `PurgeExpiredEventsService`, `CommunityGuard`, `UserDeletedListener`, `ActorResolver` | REUSE como patrón | `NewsPurgeJob`, `PurgeExpiredNewsService`, bloqueo compartido, `CommunityDeletedListener`, resolución de actor opcional |
| `identity` `IdentitySecurityConfig` | UPDATE | `permitAll` para los dos `GET` |
| `identity` `PendingStepsAuthorization` | UPDATE | lectura de noticias con pasos pendientes (FR-001, R4) |
| `identity` `ProblemDetailsHandler` | REUSE | códigos existentes; `news` añade su `NewsProblemHandler` como `AgendaProblemHandler` |
| `community` `DeleteCommunityService`, `CommunityEvents`, `SpringCommunityEvents`, `CommunityConfig` | UPDATE | evento de borrado; la factoría inyecta el publicador |
| `deploy/sql/apply-erasures.sql` | REUSE sin cambios | sin columnas de usuario (regla 13) |
| `deploy/tests/test-restore.sh` | UPDATE | noticias en el `seed` y comprobación tras restaurar |
| `deploy/tests/test-update.sh` | REUSE | ya ejecuta el backend anterior sobre el esquema nuevo |
| `app/src/screens/auth/session-guard.tsx` | UPDATE | el anónimo va a `/inicio` |
| `app/src/lib/auth/navigation-permissions.ts`, `app/(app)/(tabs)/_layout.tsx` | UPDATE | pestaña `noticias`, `reservas` fuera de las pestañas, permisos de noticias |
| `app/src/app/(app)/(tabs)/reservas/` | MOVE a `gestion/reservas/` + redirección desde `/reservas` | máximo cinco pestañas (R10) |
| `app/src/components/ui/*` (`ListSection`, `ListRow`, `StateView`, `Button`, `FormField`, `FormScroll`, `RadioSection`, `AlertDialog`) | REUSE | sin componentes nuevos de base |
| `app/src/lib/confirm.ts`, `lib/haptics.ts`, `hooks/events/use-upcoming-events.tsx` | REUSE / patrón | confirmación, feedback y paginación con «Cargar más» |
| `app/app.json`, `app/package.json` | UPDATE | versión 1.2.0; mínimo sin cambio |

## Regla de fusión del contrato

El borrador [contracts/news.openapi.yaml](./contracts/news.openapi.yaml) se fusiona en `api/openapi.yaml` como primera
tarea:

1. `servers`, `security` y `securitySchemes` del contrato real; las referencias `../../../api/openapi.yaml#/...` pasan a
   locales.
2. Se añaden la etiqueta `news`, los paths `/api/news` y `/api/news/{newsId}`, el parámetro `NewsId`, las respuestas
   `NewsNotFound` y `NewsStateConflict` y los esquemas `NewsAuthorKind`, `NewsAuthor`, `NewsSummary`, `News`,
   `NewsPage`, `CreateNews` y `UpdateNews`. Ningún nombre choca; nada se sustituye.
3. `Problem.code` y `ValidationProblem.errors[].code` no cambian. Se elimina `x-merge`.
4. `info.version` 0.7.0 → 0.8.0. Después: Redocly con `api/redocly.yaml`, `./mvnw -B generate-sources` y
   `npm run api:generate`.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principio | Cómo lo cumple el plan | Pre | Post |
|---|---|---|---|
| I. Dominio puro | `News`, `NewsAuthor`, `NewsTitle`, `NewsBody`, `NewsPolicy`, `Actor` en Java puro; `now` y el corte entran como argumentos; solo usa `FreeText` de la raíz (Java puro) | PASS | PASS |
| II. Puertos y adaptadores | puertos `ListNews`, `GetNews`, `PublishNews`, `EditNews`, `DeleteNews`, `PurgeExpiredNews`, `DeleteCommunityNews`, `NewsRepository`, `CommunityDirectory` en `application.port`; REST, JPA, listener, job y acceso a `identity`/`community` en `infrastructure` | PASS | PASS |
| III. Un módulo por contexto | `news` con `allowedDependencies = {identity, community, generated}`; usa solo `IdentityApi` y `CommunityDeleted`; `community` no conoce `news`; sin FK ni tablas compartidas; `ApplicationModules.verify()` | PASS | PASS |
| IV. Tests primero | cada regla (longitudes, permisos, versión, extracto, corte) nace de un test de dominio o aplicación sin Spring; persistencia, cascada y purga con Testcontainers ([quickstart.md](./quickstart.md) § 2) | PASS | PASS |
| V. Contrato primero | borrador en `contracts/`; primera tarea: fusión y generación; nada generado se edita a mano; cambio aditivo (regla 12) | PASS | PASS |
| VI. Separación en cliente y tokens | llamadas en `lib/api/news-api.ts`; extracto ya viene del servidor; autor, fecha y reglas de formulario en `lib/news/`; estado en `hooks/news/`; pantallas con tokens y `components/ui` | PASS | PASS |
| VII. Accesible para todas las edades | FR-013: texto ≥ 18 px (`text-body`), metadatos `text-small`, filas ≥ 48 px, «Cargar más» como botón explícito, AA, etiquetas, escalado al 200 %, movimiento reducido, claro y oscuro; «Editada» con texto; confirmación de borrado; máximo cinco pestañas | PASS | PASS |
| VIII. Privacidad por diseño | sin datos de usuario en tabla, respuestas ni logs ([data-model.md](./data-model.md) § Justificación); aviso en el formulario; base legal y retención de un año (FR-011); cascada al borrar comunidad; borrar usuario no afecta | PASS | PASS |
| IX. Higiene de código | sin comentarios; identificadores en inglés; textos en `app/src/i18n/es/news.ts`; logs en castellano solo con ids y contadores | PASS | PASS |

Restricciones adicionales: stack conforme, sin dependencias nuevas, sin secretos, datos de prueba sintéticos.

Reglas de `AGENTS.md`:

- **11 (migraciones compatibles)**: `V14` solo crea `news` e índices. El backend 0.7.0 arranca (`ddl-auto: validate`
  no mapea la tabla) y Flyway ignora la migración futura en la vuelta atrás; `test-update.sh` lo ejercita (R12).
- **12 (contrato aditivo)**: sí es aditivo; ningún esquema, `enum` ni operación existente cambia. **No se sube
  `MINIMUM_APP_VERSION`** (sigue 1.1.0); la app pasa a 1.2.0 (R11).
- **13 (supresiones y copias)**: no se cambian columnas de `identity`, `community`, `agenda` ni `spaces` (solo código
  Java en `community` e `identity`). `apply-erasures.sql` no cambia: `news` no guarda usuarios. `test-restore.sh` se
  amplía con dos noticias sintéticas para comprobar que la tabla nueva viaja en la copia (R13).

Coherencia con `dominio.md`: «No identificado: ver noticias e iniciar sesión» y «Moderador: CRUD de noticias solo de su
comunidad» se cumplen; el administrador opera sobre cualquiera y además como parroquia. Se actualiza al cerrar
(contexto 6 implementado; regla de autoría y retención).

Desviaciones registradas (no son violaciones):

- El filtro por autor no se restringe por rol en el servidor (datos públicos); el cliente lo muestra solo al
  administrador (R8).
- Topes de transporte en el contrato (480 y 16000) distintos de los límites de negocio (120 y 4000) porque estos se
  miden tras quitar espacios (R7).

**Resultado**: sin violaciones. No hace falta *Complexity Tracking*.

## Project Structure

### Documentation (this feature)

```text
specs/008-noticias/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── news.openapi.yaml
│   └── community-api.md
├── checklists/
│   └── requirements.md
└── tasks.md                # lo genera /speckit.tasks
```

### Source Code (repository root)

```text
api/openapi.yaml                                        # fusión 0.8.0 (aditiva)

backend/src/main/resources/db/migration/
└── V14__news.sql                                       # CREATE

backend/src/main/java/io/github/escumartin/neocatecumenal/
├── news/                                               # CREATE
│   ├── package-info.java                               # @ApplicationModule(allowedDependencies = {identity, community, generated})
│   ├── domain/                                         # News, NewsId, NewsAuthor (Parish, CommunityAuthor), NewsTitle,
│   │                                                   #   NewsBody, NewsPolicy, Actor, ActorRole, CommunityId,
│   │                                                   #   NewsFieldInvalid, NewsForbidden, NewsNotFound,
│   │                                                   #   ConcurrentModification
│   ├── application/port/in/                            # ListNews, GetNews, PublishNews, EditNews, DeleteNews,
│   │                                                   #   PurgeExpiredNews, DeleteCommunityNews, AuthorFilter,
│   │                                                   #   PublishNewsCommand, EditNewsCommand, NewsView,
│   │                                                   #   NewsSummaryView, NewsSummaryPage, AuthorLabel
│   ├── application/port/out/                           # NewsRepository, NewsPage, CommunityDirectory, CommunityInfo
│   ├── application/service/                            # un servicio por puerto de entrada; Excerpt; RetentionCutoff
│   └── infrastructure/
│       ├── in/rest/                                    # NewsController, NewsMapper, NewsProblemHandler, ActorResolver
│       ├── in/events/                                  # CommunityDeletedListener
│       ├── out/identity/                               # IdentityCommunityDirectoryAdapter (IdentityApi)
│       ├── out/persistence/                            # NewsEntity, NewsSpringDataRepository, NewsPersistenceAdapter
│       └── config/                                     # NewsConfig, NewsPurgeJob
├── community/
│   ├── CommunityDeleted.java                           # CREATE
│   ├── application/port/out/CommunityEvents.java       # + publish(CommunityDeleted)
│   ├── application/service/DeleteCommunityService.java # publica CommunityDeleted
│   ├── infrastructure/config/CommunityConfig.java      # UPDATE: la factoría de DeleteCommunityService recibe CommunityEvents
│   └── infrastructure/config/SpringCommunityEvents.java # UPDATE: publish(CommunityDeleted)
└── identity/infrastructure/in/security/
    ├── IdentitySecurityConfig.java                     # UPDATE: permitAll GET /api/news, /api/news/*
    └── PendingStepsAuthorization.java                  # UPDATE: isReachable deja GET /api/news y /api/news/*

backend/src/test/java/io/github/escumartin/neocatecumenal/news/{domain,application,infrastructure}/
backend/src/test/java/io/github/escumartin/neocatecumenal/community/  # publicación del evento y cascada de extremo a extremo

deploy/tests/test-restore.sh                            # MODIFY: noticias en el seed (regla 13)

app/
├── app.json, package.json                              # version 1.2.0
└── src/
    ├── api/schema.d.ts                                 # generado
    ├── lib/api/news-api.ts                             # CREATE
    ├── lib/news/                                       # CREATE: etiqueta de autor, fecha en Europe/Madrid, reglas de
    │                                                   #   formulario (límites tras strip), mapeo de errores
    ├── hooks/news/                                     # CREATE: use-news-page (páginas y dedupe), use-news,
    │                                                   #   use-publish-news, use-update-news, use-delete-news
    ├── screens/news/                                   # CREATE: news-list, news-card, news-details, news-form,
    │                                                   #   author-filter, public-home (lista + Iniciar sesión)
    ├── app/(public)/_layout.tsx                        # CREATE: con sesión → "/"
    ├── app/(public)/inicio/{index,[newsId]}.tsx        # CREATE
    ├── app/(app)/(tabs)/noticias/                      # CREATE: _layout, index, nueva (formSheet),
    │                                                   #   [newsId]/{index,editar}
    ├── app/(app)/(tabs)/gestion/reservas/              # MOVE desde (tabs)/reservas
    ├── app/(app)/reservas/index.tsx                    # CREATE: redirige a /gestion/reservas
    ├── app/(app)/(tabs)/_layout.tsx                    # pestaña noticias, sin reservas
    ├── lib/auth/navigation-permissions.ts              # tabs y canManageNews, canFilterNewsByAuthor
    ├── screens/auth/session-guard.tsx                  # anónimo → /inicio
    └── i18n/es/{news,navigation}.ts                    # CREATE / MODIFY
```

**Structure Decision**: web-service en `backend/` con el módulo nuevo `news` y cambios mínimos en `community` e
`identity`; cliente Expo en `app/`. Convención de `hexagonal-ddd`.

## Decisiones principales

Detalle, alternativas y consecuencias en [research.md](./research.md).

1. **Módulo `news` sin API pública** (R1): depende de `identity` y `community`; nadie depende de él.
2. **Cascada por evento síncrono `CommunityDeleted`** (R2): atómica, sin FK entre módulos ni ciclos; el alta toma el
   bloqueo compartido de la comunidad para no dejar huérfanas.
3. **Autor «Comunidad N» o «Parroquia», con el número resuelto al leer desde `IdentityApi`** (R3): como el resto de la
   app; sin copias desfasadas.
4. **Mismo recurso `/api/news` con `GET` públicos** (R4): dos `permitAll` y `security: [{}, ...]` en el contrato.
5. **`NewsPolicy` con `403` para lo ajeno** (R5): contenido público, sin ocultar existencia.
6. **`version` en el cuerpo de `PUT`** (R6), como la agenda.
7. **Texto plano sin sanear, extracto en el servidor y topes de transporte holgados** (R7).
8. **Paginación `page`/`size` ≤ 20 y filtro por autor abierto** (R8).
9. **Purga diaria y corte en lectura** (R9).
10. **Portada pública `/inicio` y pestaña `noticias`; `reservas` dentro de `gestion` con redirección
    desde `/reservas`** (R10).
11. **Contrato 0.8.0 aditivo sin subir `MINIMUM_APP_VERSION`** (R11).
12. **Alta rechazada en comunidad desactivada** (`422 COMMUNITY_DEACTIVATED`, R5), como la agenda; sus noticias siguen
    visibles y gestionables.

## Criterios de éxito

| Criterio | Cómo se mide | Dónde |
|---|---|---|
| SC-001, SC-002 | prueba manual cronometrada en 4G con 200 noticias | quickstart § 3 |
| SC-003 | matriz de permisos en dominio y MockMvc | quickstart § 2 |
| SC-004 | Testing Library con marcas, código y enlaces | quickstart § 2 |
| SC-005 | MockMvc sobre todas las respuestas y captura de logs | quickstart § 2 |

## Riesgos

- **Navegación**: mover `reservas` a `gestion` cambia rutas publicadas en la app 1.1.0 (`/reservas`); mitigado con
  `(app)/reservas/index.tsx`, fuera de las pestañas, que redirige a `/gestion/reservas`.
- **Paginación por desplazamiento**: una noticia publicada mientras se pagina desplaza la lista; el cliente deduplica
  por `id`, pero puede saltarse una al final de la página siguiente hasta recargar.
- **Endpoint público**: lectura sin sesión expuesta a scraping o carga; páginas de 20 y extracto acotan el coste. Sin
  limitador de peticiones propio.
- **Cascada síncrona**: un fallo en `news` impide borrar la comunidad (preferible a dejar noticias huérfanas).
- **Versión de la app**: quien no actualice a 1.2.0 sigue sin portada de noticias, sin errores.

## Desviaciones del diseño

Ninguna todavía; se registran aquí durante la implementación.

## Pendientes fuera del ámbito de este plan

- Al cerrar: `dominio.md` (contexto 6 implementado; autor comunidad o parroquia; retención de un año).
- Regla 13 de `AGENTS.md`: anotar que `news` no guarda usuarios y queda fuera de `apply-erasures.sql`.

## Complexity Tracking

Sin violaciones de la constitución.
