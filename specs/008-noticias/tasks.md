# Tasks: Noticias

**Input**: Design documents from `/specs/008-noticias/`

**Prerequisites**: plan.md, spec.md, research.md (R1-R13), data-model.md, contracts/news.openapi.yaml, contracts/community-api.md, quickstart.md, `.specify/memory/constitution.md`

**Tests**: obligatorios (constitución IV, regla 3 del proyecto): cada regla de negocio nace de un test que falla. Dentro de cada historia el orden es capa a capa: dominio, aplicación, adaptadores (MockMvc y Testcontainers), cliente; en cada capa el test va antes que su implementación y debe verse fallar antes de implementar. Los escenarios siguen quickstart.md § 2; cada FR-001 a FR-015 y SC-001 a SC-005 tiene al menos una tarea de test o de comprobación manual.

**Organization**: tareas agrupadas por historia de usuario (US1-US3). Cero comentarios en código y configuración. Contrato primero (T001 a T003 antes de backend y cliente). Migración `V14` compatible con el backend anterior (regla 11). Contrato 0.7.0 a 0.8.0 solo aditivo: `MINIMUM_APP_VERSION` no cambia (regla 12, R11); la app pasa a 1.2.0. `news` no guarda usuarios: `apply-erasures.sql` no cambia y `test-restore.sh` se amplía (regla 13, R13). `news` depende solo de `identity`, `community` (raíz) y `generated`; `community` no conoce `news`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede ejecutar en paralelo (ficheros distintos, sin dependencias con tareas sin cerrar)
- **[Story]**: US1 a US3
- **Manual**: tarea que no puede cerrar el asistente en local (persona, dispositivo o lectura humana); se deja sin marcar hasta hacerla
- Las citas `data-model.md Entidad.campo` indican el campo restringido que la tarea implementa o valida; no se repiten las restricciones

## Path Conventions

- `B/` = `backend/src/main/java/io/github/escumartin/neocatecumenal/` (módulo nuevo `B/news/`)
- `BT/` = `backend/src/test/java/io/github/escumartin/neocatecumenal/`
- `BR/` = `backend/src/main/resources/`
- `A/` = `app/src/`
- `D/` = `deploy/`
- Contrato: `api/openapi.yaml` (fuente de verdad; borrador en `specs/008-noticias/contracts/news.openapi.yaml`)

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: contrato primero y esqueleto del módulo nuevo; sin cambios en `backend/pom.xml` ni dependencias nuevas

- [x] T001 Fusionar `specs/008-noticias/contracts/news.openapi.yaml` en `api/openapi.yaml` según «Regla de fusión del contrato» de plan.md: `servers`, `security` y `securitySchemes` del contrato real; referencias `../../../api/openapi.yaml#/...` a locales; añadir la etiqueta `news`, los paths `/api/news` y `/api/news/{newsId}`, el parámetro `NewsId`, las respuestas `NewsNotFound` y `NewsStateConflict` y los esquemas `NewsAuthorKind`, `NewsAuthor`, `NewsSummary`, `News`, `NewsPage`, `CreateNews` y `UpdateNews`; no tocar `Problem.code` ni `ValidationProblem.errors[].code`; eliminar `x-merge`; `info.version` 0.7.0 a 0.8.0; conservar el borrador como referencia; validar con `npx --yes @redocly/cli@2.76.0 lint api/openapi.yaml --config api/redocly.yaml` (Principio V; regla 12; R11)
- [x] T002 [P] Generar las interfaces del backend con `cd backend && ./mvnw -B generate-sources` sin editar nada generado y comprobar en `backend/target/generated-sources/openapi` que `NewsApi` contiene `listNews`, `getNews`, `publishNews`, `updateNews` y `deleteNews`, y que los campos obligatorios llevan `@NotNull`; si falta algo se corrige el contrato de T001, no lo generado
- [x] T003 [P] Regenerar los tipos del cliente en `A/api/schema.d.ts` (`cd app && npm run api:generate` y `npm run api:check`)
- [x] T004 [P] Crear `B/news/package-info.java` con `@ApplicationModule(allowedDependencies = {"identity", "community", "generated"})` y los paquetes `domain`, `application/port/in`, `application/port/out`, `application/service`, `infrastructure/in/rest`, `infrastructure/in/events`, `infrastructure/out/identity`, `infrastructure/out/persistence` e `infrastructure/config` (R1)
- [x] T005 Comprobar, sin cambiar `BT/ModularityTest.java`, que `ApplicationModules.verify()` sigue verde con el esqueleto (principio III; depende de T004)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: migración `V14`, dominio del agregado `News`, extracto y corte de retención, puertos, persistencia, directorio de comunidades y errores. Bloquea todas las historias.

**CRITICAL**: ninguna historia empieza hasta cerrar esta fase.

### Tests (escribir primero, ver fallar)

- [x] T006 [P] Test Testcontainers de `V14` en `BT/news/infrastructure/NewsSchemaMigrationIT.java`: título o cuerpo vacío o solo espacios rechazado por el `check` de `btrim`, `edited_at < published_at` rechazado, `author_community_id` nulo admitido (parroquia), los dos índices existen, la tabla no tiene ninguna columna de usuario, y con el esquema anterior (sin `V14`) el modelo existente sigue leyéndose y escribiéndose (regla 11; data-model.md `news.title`, `news.body`, `news.published_at`, `news.edited_at`, `news.version`, `news.author_community_id`)
- [x] T007 [P] Tests de dominio de los value objects en `BT/news/domain/NewsTitleTest.java` y `NewsBodyTest.java`: NFC, `strip`, vacío y solo espacios → `REQUIRED`, 120/121 y 4000/4001 puntos de código tras `strip`, emojis, `\r\n` y `\r` a `\n`, control de formato en título → `INVALID_FORMAT`, control distinto de `\n` y `\t` en cuerpo → `INVALID_FORMAT`, `<script>` y marcas aceptados tal cual (FR-003, FR-012; R7; data-model.md `NewsTitle.value`, `NewsBody.value`)
- [x] T008 [P] Tests de dominio del agregado en `BT/news/domain/NewsTest.java`: `publish` con `publishedAt = now`, `editedAt` vacío y `version` 0; `edit` con versión distinta → `ConcurrentModification`, sin cambios → no-op (ni `editedAt` ni versión), con cambios → `editedAt = now` y `version + 1`, autor y fecha de publicación intactos; `restore` sin validar `publishedAt`; `isExpired(cutoff)` con `publishedAt < cutoff` estricto (FR-004, FR-008; data-model.md `News.version`, `News.publishedAt`, `News.editedAt`, `News.author`)
- [x] T009 [P] Tests de `NewsPolicy` en `BT/news/domain/NewsPolicyTest.java`: matriz completa de R5 por `Actor(role, community)` y autor (`Parish` o `CommunityAuthor`): administrador crea y gestiona cualquiera; moderador solo `CommunityAuthor(su comunidad)`; moderador sobre otra comunidad y sobre parroquia → `NewsForbidden`; registrado → `NewsForbidden`; `canManage(Optional.empty(), news)` es `false` (FR-005, FR-006, FR-007; SC-003; data-model.md `Actor.role`)
- [x] T010 [P] Tests de funciones puras en `BT/news/application/ExcerptTest.java` y `RetentionCutoffTest.java`: extracto de 200 puntos de código con saltos a espacios, cortado en el último espacio y con «…» solo si se corta, cuerpo corto intacto, emojis no partidos; corte a un año con `Clock` fijo en `Europe/Madrid`, 29 de febrero y cambio de hora (FR-011; R7, R9)
- [x] T011 [P] Test Testcontainers de `NewsPersistenceAdapter` en `BT/news/infrastructure/NewsPersistenceIT.java`: guardado y lectura con mapeo explícito, `@Version` con bloqueo optimista, `find(id, cutoff)` ignora caducadas, `page` por `published_at desc, id desc` con empate de instante, páginas de 20, filtros `Any`, `ParishOnly` y `OfCommunity` (comunidad inexistente → página vacía), `deleteByCommunity` y `deletePublishedBefore` devuelven el recuento (FR-002, FR-011, FR-015; R8; data-model.md `news.published_at`, `news.author_community_id`, `news.version`)
- [x] T012 [P] Reglas en `BT/ArchitectureTest.java` y `BT/ModularityTest.java`: dominio de `news` sin Spring, JPA ni Jackson; `news` solo importa de `identity` y `community` tipos de la raíz exportada (`IdentityApi`, `CommunityDeleted`); `community` no importa `news`; entidades JPA solo en `infrastructure.out.persistence` (principios I a III)
- [x] T013 [P] Tests del manejador de errores en `BT/news/infrastructure/NewsProblemHandlerTest.java`: `NOT_FOUND`, `FORBIDDEN`, `CONCURRENT_MODIFICATION`, `COMMUNITY_NOT_FOUND`, `COMMUNITY_DEACTIVATED`, `COMMUNITY_REQUIRED`, `FIELD_NOT_ALLOWED` y los códigos de validación `422` con campo y código; los logs llevan solo `code` y `status`, sin título ni cuerpo (FR-010)

### Implementation

- [x] T014 [P] `BR/db/migration/V14__news.sql` exactamente como en data-model.md (solo `create table news` y los dos índices; sin FK a `identity_community`; regla 11; R12; data-model.md `news.title`, `news.body`, `news.published_at`, `news.edited_at`, `news.version`, `news.author_community_id`)
- [x] T015 [P] Dominio en `B/news/domain/` en Java puro: `NewsId`, `CommunityId`, `NewsTitle`, `NewsBody`, `NewsAuthor` (`Parish`, `CommunityAuthor`), `News`, `NewsPolicy`, `Actor`, `ActorRole`, `NewsFieldInvalid`, `NewsForbidden`, `NewsNotFound`, `ConcurrentModification`; reutiliza `FreeText` de la raíz (FR-003, FR-008; data-model.md `NewsTitle.value`, `NewsBody.value`, `News.publishedAt`, `News.editedAt`, `News.version`, `News.author`, `Actor.role`; depende de T007, T008, T009)
- [x] T016 `Excerpt` y `RetentionCutoff` en `B/news/application/service/` como funciones puras (R7, R9; depende de T010, T015)
- [x] T017 Puertos en `B/news/application/port/`: `in` (`ListNews`, `GetNews`, `PublishNews`, `EditNews`, `DeleteNews`, `PurgeExpiredNews`, `DeleteCommunityNews`, `AuthorFilter` con `Any`, `ParishOnly` y `OfCommunity`, `PublishNewsCommand`, `EditNewsCommand`, `NewsView`, `NewsSummaryView`, `NewsSummaryPage`, `AuthorLabel`) y `out` (`NewsRepository`, `NewsPage`, `CommunityDirectory`, `CommunityInfo`) con las firmas de data-model.md § Puertos (depende de T015)
- [x] T018 Persistencia y directorio en `B/news/infrastructure/out/`: `NewsEntity` con `@Version`, `NewsSpringDataRepository`, `NewsPersistenceAdapter` con las consultas de T011, e `IdentityCommunityDirectoryAdapter` sobre `IdentityApi.lockCommunityForShare`, `IdentityApi.community` e `IdentityApi.communities()` (R2, R3; depende de T014, T017, T011)
- [x] T019 `NewsProblemHandler`, `ActorResolver` (actor opcional) y `NewsConfig` cableado con los puertos en `B/news/infrastructure/in/rest/` y `infrastructure/config/` (patrón `AgendaProblemHandler`; depende de T013, T017)

**Checkpoint**: Foundation lista; `./mvnw -B verify` verde sobre T006 a T013.

---

## Phase 3: User Story 1 - Consultar noticias sin iniciar sesión (Priority: P1) 🎯 MVP

**Goal**: cualquier persona, con o sin sesión, ve la lista paginada y el detalle desde una portada pública con acceso a iniciar sesión; el registrado las ve desde su pestaña `noticias`.

**Independent Test**: con noticias de dos comunidades y de la parroquia, un visitante sin sesión las ve ordenadas de la más reciente a la más antigua, abre el detalle de una y llega a «Iniciar sesión» (spec US1; quickstart § 3, pasos 1 y 2).

### Tests de aplicación y adaptadores

- [x] T020 [P] [US1] Tests de `ListNewsService` y `GetNewsService` con puertos en memoria en `BT/news/application/ListNewsServiceTest.java` y `GetNewsServiceTest.java`: orden y tamaño de página, `authorLabel` («Parroquia» o número de comunidad) con una sola consulta de números por página, extracto, `canManage` por actor (anónimo y registrado `false`, moderador solo su comunidad, administrador `true`), corte de retención aplicado, `NewsNotFound` para inexistente y caducada (FR-001, FR-002, FR-011; R3, R8, R9)
- [x] T021 [P] [US1] Tests MockMvc en `BT/news/infrastructure/NewsQueryControllerTest.java`: `GET /api/news` y `GET /api/news/{newsId}` sin sesión, con token caducado y con sesión de registrado; `size` 21 → `422`; `authorKind=COMMUNITY` sin id y `authorCommunityId` sin `COMMUNITY` → `422`; comunidad inexistente → `200` con página vacía; detalle inexistente o caducado → `404`; paginación con `totalItems` (FR-001, FR-002, FR-015, US1-5; R8)
- [x] T022 [P] [US1] Tests de seguridad de lectura en `BT/identity/infrastructure/NewsPublicAccessTest.java`: `GET /api/news` y `GET /api/news/{id}` con anónimo, token caducado y sesión con pasos pendientes → `200` (`canManage = false`); el resto de rutas con pasos pendientes sigue en `403`; el `permitAll` no alcanza `POST`, `PUT` ni `DELETE` (FR-001, US1-6; R4)

### Tests de cliente

- [x] T023 [P] [US1] Tests de `A/lib/news/__tests__/author-label.test.ts` y `format-date.test.ts`: «Comunidad N» y «Parroquia», fecha y hora en `Europe/Madrid` (cambio de hora y medianoche UTC) (R3; FR-013)
- [x] T024 [P] [US1] Tests de hooks en `A/hooks/news/__tests__/use-news-page.test.tsx` y `use-news.test.tsx`: primera página, «Cargar más», deduplicación por `id`, error, vacío, detalle `404` indica que ya no existe (US1-4, US1-5; caso límite de noticia borrada abierta; R8)
- [x] T025 [P] [US1] Tests de pantallas en `A/screens/news/__tests__/PublicHomeScreen.test.tsx`, `NewsListScreen.test.tsx`, `NewsCardScreen.test.tsx` y `NewsDetailsScreen.test.tsx`: lista con título, fecha, autor y extracto; mensaje de vacío y botón «Iniciar sesión»; error con reintento; «Cargar más» como botón; detalle con «Editada» y la fecha y hora de última edición; `<script>`, `**negrita**`, `[x](javascript:alert(1))` y `https://...` literales en lista y detalle (SC-004, FR-012); etiquetas, texto ≥ 18 px y objetivos ≥ 48 px (FR-013, FR-014)
- [x] T026 [P] [US1] Tests de navegación en `A/lib/auth/__tests__/navigation-permissions.test.ts` (ampliar), `A/screens/auth/__tests__/session-guard.test.tsx` (ampliar), `A/app/__tests__/public-layout.test.tsx` y `A/app/__tests__/reservas-redirect.test.tsx`: registrado `agenda, noticias, comunidad, cuenta`; moderador y administrador `agenda, noticias, gestion, comunidad, cuenta` (máximo cinco); anónimo → `/inicio`; con sesión `(public)` → `/`; `/reservas` redirige a `/gestion/reservas` (FR-014; R10)

### Implementación

- [x] T027 [US1] Servicios `ListNewsService` y `GetNewsService` en `B/news/application/service/` con `NewsView`, `NewsSummaryView` y la consulta de números de comunidad (R3; depende de T016, T017, T018, T020)
- [x] T028 [US1] `NewsController.listNews` y `getNews` y `NewsMapper` en `B/news/infrastructure/in/rest/`: `AuthorFilter` desde `authorKind` y `authorCommunityId`, `size` 1..20 y `page` 0..10000, sin datos de usuario (R8; depende de T027, T021, T019)
- [x] T029 [US1] `IdentitySecurityConfig` con `permitAll` para `GET /api/news` y `GET /api/news/*`, y `PendingStepsAuthorization.isReachable` con las mismas dos rutas solo para `GET` en `B/identity/infrastructure/in/security/` (R4; depende de T022)
- [x] T030 [P] [US1] Cliente de lectura: `listNews` y `getNews` en `A/lib/api/news-api.ts`, `A/lib/news/author-label.ts` y `format-date.ts`, `A/hooks/news/use-news-page.tsx` y `use-news.tsx` (depende de T003, T023, T024)
- [x] T031 [US1] Pantallas de lectura en `A/screens/news/` (`news-list.tsx`, `news-card.tsx`, `news-details.tsx`, `public-home.tsx`) con `components/ui` y tokens, texto con `Text` sin Markdown ni `dangerouslySetInnerHTML`, y `A/i18n/es/news.ts` (depende de T025, T030)
- [x] T032 [US1] Rutas `A/app/(public)/_layout.tsx`, `A/app/(public)/inicio/index.tsx` y `[newsId].tsx`, y pestaña de lectura `A/app/(app)/(tabs)/noticias/` (`_layout`, `index`, `[newsId]/index`) (depende de T031)
- [x] T033 [US1] Navegación: mover `A/app/(app)/(tabs)/reservas/` a `A/app/(app)/(tabs)/gestion/reservas/`, crear `A/app/(app)/reservas/index.tsx` que redirige a `/gestion/reservas`, actualizar `A/app/(app)/(tabs)/_layout.tsx`, `A/lib/auth/navigation-permissions.ts`, `A/screens/auth/session-guard.tsx` y `A/i18n/es/navigation.ts`; las pruebas de reservas existentes siguen verdes con la ruta nueva (FR-014; R10; depende de T026, T032)

**Checkpoint**: US1 funcional; la portada pública y la pestaña de noticias son legibles.

---

## Phase 4: User Story 2 - Gestionar las noticias de mi comunidad (Priority: P1)

**Goal**: el moderador publica, edita y borra las noticias de su comunidad; no puede con las de otras ni con las de la parroquia; registrado y visitante no pueden escribir.

**Independent Test**: un moderador de A publica una noticia, la ve la primera en la lista pública, corrige su cuerpo (aparece «Editada») y la borra tras confirmar; sobre una de B recibe `403` (spec US2; quickstart § 3, pasos 3 y 4).

### Tests de aplicación y adaptadores

- [x] T034 [P] [US2] Tests de `PublishNewsService` con puertos en memoria en `BT/news/application/PublishNewsServiceTest.java`: moderador con comunidad propia por defecto o explícita (otra → `NewsForbidden`), `publishedAt` desde el `Clock`, bloqueo compartido previo al alta, comunidad inexistente → `COMMUNITY_NOT_FOUND`, desactivada → `COMMUNITY_DEACTIVATED`, textos inválidos con error por campo, registrado → `NewsForbidden` (FR-004, FR-005, FR-007, US2-1, US2-2, US2-6; R2, R5)
- [x] T035 [P] [US2] Tests de `EditNewsService` y `DeleteNewsService` en `BT/news/application/EditNewsServiceTest.java` y `DeleteNewsServiceTest.java`: orden de comprobación `404` → `403` → `422` → `409`, conserva autor y fecha, edición sin cambios no-op, noticia caducada → `404`, borrado definitivo, moderador sobre otra comunidad y sobre parroquia → `NewsForbidden`; el permiso se evalúa con la comunidad actual del usuario, de modo que un moderador que cambia de comunidad pierde la gestión (FR-005, FR-008, FR-009, US2-3 a US2-5; R5, R6)
- [x] T036 [P] [US2] Tests MockMvc de escritura en `BT/news/infrastructure/NewsWriteControllerTest.java` con la cadena real: visitante `401` en `POST`, `PUT` y `DELETE`; registrado `403`; moderador de A sobre B y sobre parroquia `403`; propia `201`, `200` y `204`; `422` por campo (vacío, solo espacios, 121 y 4001, topes de transporte 480 y 16000 del contrato); `404` y `409 CONCURRENT_MODIFICATION` con `version` vieja; moderador que envía `authorKind=PARISH` o un `communityId` ajeno → `403` (antes que cualquier `422`); administrador con `communityId` y `PARISH` → `422 FIELD_NOT_ALLOWED` (FR-005, FR-007, SC-003; R5, R7)
- [x] T037 [P] [US2] Test explícito de escritura con pasos pendientes en `BT/identity/infrastructure/NewsPendingStepsWriteTest.java`: con una sesión de moderador con pasos pendientes, `POST /api/news`, `PUT /api/news/{id}` y `DELETE /api/news/{id}` → `403` y `GET` → `200`; es guarda de regresión del acuerdo de research.md R4 que quickstart no cubre, y se comprueba que falla si se amplía `isReachable` a todos los métodos de `/api/news` (FR-001, FR-007; R4)
- [x] T038 [P] [US2] Test Testcontainers de edición concurrente en `BT/news/infrastructure/NewsConcurrencyIT.java`: dos ediciones con la misma `version` en transacciones simultáneas dejan una aplicada y la otra en `409 CONCURRENT_MODIFICATION` (también por `ObjectOptimisticLockingFailureException`); editar o borrar una noticia ya borrada → `404` (FR-008; R6; data-model.md `news.version`)

### Tests de cliente

- [x] T039 [P] [US2] Tests de reglas de formulario en `A/lib/news/__tests__/news-form-rules.test.ts`: límites tras `strip` con las mismas fronteras que el backend, campo de solo espacios vacío, mapeo de errores `422` y `409` a mensajes por campo (US2-2; FR-003; data-model.md `NewsTitle.value`, `NewsBody.value`)
- [x] T040 [P] [US2] Tests de `A/screens/news/__tests__/NewsFormScreen.test.tsx`: aviso de no incluir datos personales bajo los campos, errores por campo, envío único, aviso de que cambió y recarga ante `409`, `404` indica que ya no existe, etiquetas y escalado de fuente (FR-010, FR-013, caso límite de edición simultánea)
- [x] T041 [P] [US2] Tests de acciones en `A/screens/news/__tests__/NewsActions.test.tsx` y de hooks en `A/hooks/news/__tests__/use-news-mutations.test.tsx`: «Nueva noticia» en la lista y «Editar» y «Borrar» en el detalle solo con `canManage`; borrar pide confirmación y es definitivo; tras publicar o borrar se refresca la lista; borrar una noticia que ya no existe (`404`) informa de que ya no existe y refresca; sin acciones para registrado ni visitante (FR-009, FR-014, US2-5, US2-6)

### Implementación

- [x] T042 [US2] Servicios `PublishNewsService`, `EditNewsService` y `DeleteNewsService` en `B/news/application/service/` con logs en castellano solo con `newsId`, `authorCommunityId` y códigos (FR-010; R2, R5, R6; depende de T015, T017, T018, T034, T035)
- [x] T043 [US2] `NewsController.publishNews`, `updateNews` y `deleteNews` y `NewsMapper` ampliado en `B/news/infrastructure/in/rest/`: `authorKind` opcional por defecto `COMMUNITY`, `communityId` del moderador omitido o propio, `version` en `UpdateNews` (depende de T042, T036, T037, T038)
- [x] T044 [P] [US2] Cliente de escritura: `publishNews`, `updateNews` y `deleteNews` en `A/lib/api/news-api.ts`, `A/lib/news/news-form-rules.ts`, `A/hooks/news/use-publish-news.tsx`, `use-update-news.tsx` y `use-delete-news.tsx` con `lib/confirm.ts` y `lib/haptics.ts`; límites de título y cuerpo según data-model.md `NewsTitle.value` y `NewsBody.value` (depende de T039, T041)
- [x] T045 [US2] Formulario y acciones: `A/screens/news/news-form.tsx` (`FormField`, `FormScroll`), acciones de crear en la lista y de editar y borrar en el detalle, rutas `A/app/(app)/(tabs)/noticias/nueva.tsx` (`formSheet`) y `[newsId]/editar.tsx`, y textos en `A/i18n/es/news.ts` (depende de T040, T044, T032)

**Checkpoint**: US1 y US2 funcionan; el moderador gestiona las noticias de su comunidad.

---

## Phase 5: User Story 3 - Administrar todas las noticias (Priority: P2)

**Goal**: el administrador publica como «Parroquia» o como cualquier comunidad, edita y borra cualquier noticia sin cambiar su autor, y filtra la lista por autor.

**Independent Test**: un administrador publica una noticia de la parroquia, edita una de A y borra una de B, y filtra por «Parroquia» y por una comunidad (spec US3; quickstart § 3, paso 5).

### Tests de aplicación y adaptadores

- [x] T046 [P] [US3] Tests de servicios del administrador en `BT/news/application/AdministratorNewsServicesTest.java`: alta como `Parish` y como `CommunityAuthor` existente, comunidad inexistente → `COMMUNITY_NOT_FOUND`, desactivada → `COMMUNITY_DEACTIVATED`, edición y borrado de cualquier autor sin cambiar autor ni fecha (FR-006, FR-008, US3-1, US3-2; R5)
- [x] T047 [P] [US3] Tests MockMvc del administrador en `BT/news/infrastructure/NewsAdministratorControllerTest.java`: `authorKind=PARISH` y `COMMUNITY` con `communityId` → `201`; `COMMUNITY` sin `communityId` → `422 COMMUNITY_REQUIRED`; `PARISH` con `communityId` → `422 FIELD_NOT_ALLOWED`; `PUT` y `DELETE` sobre noticias de A, de B y de la parroquia; filtros `authorKind` y `authorCommunityId` combinados y su orden (FR-006, FR-015, US3-3)

### Tests de cliente

- [x] T048 [P] [US3] Tests en `A/screens/news/__tests__/AuthorFilter.test.tsx`, `NewsFormAuthor.test.tsx` y `A/lib/auth/__tests__/navigation-permissions.test.ts` (ampliar): filtro por autor visible solo al administrador con opciones «Todas», «Parroquia» y cada comunidad; selector de autor en el alta solo para el administrador; `canManageNews` y `canFilterNewsByAuthor` por rol (FR-014, FR-015)

### Implementación

- [x] T049 [US3] Backend del administrador: autor elegido y filtro de autor en `PublishNewsService`, `ListNewsService`, `NewsController` y `NewsMapper`, de modo que T046 y T047 pasen sin alterar los permisos de US2 (depende de T043, T046, T047)
- [x] T050 [US3] Cliente del administrador: `A/screens/news/author-filter.tsx` y selector de autor con `RadioSection` en `news-form.tsx`, y `canManageNews` y `canFilterNewsByAuthor` en `A/lib/auth/navigation-permissions.ts` (depende de T045, T048)

**Checkpoint**: las tres historias funcionan de forma independiente.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: borrado en cascada y retención, privacidad, copias y vuelta atrás, versión de la app, documentación, pruebas manuales y gates.

### Borrado en cascada al borrar una comunidad

- [x] T051 [P] Tests en `BT/community/application/CommunityQueriesAndDeleteTest.java` (ampliar): publica `CommunityDeleted(communityId)` después de `catalog.remove` y solo si el borrado procede; no lo publica si la comunidad tiene hermanos, usuarios o historia (FR-011; R2; contracts/community-api.md)
- [x] T052 [P] Test Testcontainers en `BT/news/infrastructure/NewsCascadeIT.java`: borrar la comunidad A borra sus noticias y no las de B ni las de la parroquia; borrar un usuario no cambia ninguna noticia; alta concurrente con el borrado → noticia borrada o `422 COMMUNITY_NOT_FOUND`, nunca huérfana; fallo del listener revierte el borrado de la comunidad (FR-011, caso límite; R2)
- [x] T053 `B/community/CommunityDeleted.java` (`record CommunityDeleted(UUID communityId)`), `CommunityEvents.publish(CommunityDeleted)`, `SpringCommunityEvents`, `DeleteCommunityService` y `CommunityConfig` (la factoría recibe `CommunityEvents`) según contracts/community-api.md; `community` no depende de `news` (depende de T051)
- [x] T054 `DeleteCommunityNewsService` en `B/news/application/service/` y `CommunityDeletedListener` (`@EventListener` síncrono) en `B/news/infrastructure/in/events/`, con log solo de `communityId` y recuento (R2; depende de T017, T018, T052, T053)

### Retención

- [x] T055 [P] Test Testcontainers en `BT/news/infrastructure/NewsPurgeIT.java` con `Clock` fijo en `Europe/Madrid`: borra la de hace 1 año y 1 s y conserva la de hace 1 año menos 1 s, 29 de febrero, lectura, edición y borrado de una caducada aún no purgada → `404`, log solo con el número de noticias borradas (FR-011; R9; data-model.md `news.published_at`)
- [x] T056 `PurgeExpiredNewsService` en `B/news/application/service/` y `NewsPurgeJob` (`@Scheduled` 03:50 `Europe/Madrid`) en `B/news/infrastructure/config/` (R9; depende de T016, T055)

### Privacidad, copias y vuelta atrás

- [x] T057 [P] Tests de privacidad en `BT/news/infrastructure/NewsPrivacyTest.java`: ninguna respuesta de ninguna operación y rol contiene `userId`, `createdBy`, `editedBy` ni nombres de usuario; los logs de alta, edición, borrado, purga, cascada y errores no contienen título ni cuerpo (FR-010, SC-005; data-model.md § Justificación de datos)
- [x] T058 Ampliar `D/tests/test-restore.sh` según regla 13 (R13): sembrar en `seed_database` una noticia de la comunidad 1 y otra de la parroquia, y comprobar tras restaurar y reaplicar `D/sql/apply-erasures.sql` que ambas existen y que `apply-erasures.sql` no cambia; verlo fallar sin el seed nuevo
- [x] T059 Ampliar `D/tests/test-update.sh` según regla 11 (R12): sembrar con la versión nueva una noticia de la comunidad 1 y otra de la parroquia, comprobar que el backend anterior (0.7.0) arranca con `V14` aplicada, sirve el resto de endpoints y no expone `news`; después ejecutar `D/tests/test-update.sh` y `D/tests/test-restore.sh` con Docker en marcha (`NEOCAT_SMOKE_PORT` si el 8088 está ocupado); verlo fallar sin el seed nuevo (depende de T014, T058)

### Versión, documentación y harness

- [x] T060 [P] Versión de la app 1.2.0 en `app/app.json` y `app/package.json`; comprobar que `MINIMUM_APP_VERSION` sigue en 1.1.0 (`BR/application.yml`, `D/compose.yaml`, `D/env/*`, `D/tests/smoke.sh`) y que `BT/identity/infrastructure/ServicePropertiesTest.java`, `ServiceInfoControllerTest.java` y `BT/ProductionConfigurationGuardTest.java` siguen verdes sin tocarlos; `info.version` del contrato en 0.8.0 (T001) (regla 12; R11)
- [x] T061 [P] Actualizar `docs/operacion.md` § 5 y § 9: orden «backend con `V14` → web → builds 1.2.0», mínimo sin cambio, la app 1.1.0 no ve noticias, y vuelta atrás con la tabla `news` sin uso (quickstart § 4; R11, R12)
- [x] T062 [P] Actualizar `.agents/context/dominio.md`: «Implementados» incluye el contexto 6 (Noticias), regla de autoría (comunidad o parroquia, sin usuario), administrador como parroquia, retención de un año y borrado en cascada, sin duplicar la spec (plan Pendientes)
- [x] T063 [P] Actualizar la regla 13 de `AGENTS.md`: tablas nuevas de la 008, `news` no guarda usuarios y queda fuera de `apply-erasures.sql`, con enlace a `specs/008-noticias/data-model.md` (plan Pendientes)

### Gates

- [x] T064 Gates finales: `npx --yes @redocly/cli@2.76.0 lint api/openapi.yaml --config api/redocly.yaml`, `cd backend && ./mvnw -B verify` con `JAVA_HOME` en Java 25 (y `TESTCONTAINERS_RYUK_DISABLED=true` si hace falta; incluye `ModularityTest` y `ArchitectureTest`), `cd app && npm run lint && npm run typecheck && npm test && npx expo export -p web`, `npm run api:check`, y cada `D/tests/*.sh` con Docker en marcha (`smoke.sh` con el puerto 8088 libre) (depende de todas las anteriores salvo las manuales)

### Tareas manuales del usuario

- [ ] T065 **Manual**: cronometrar SC-001 y SC-002 con datos sintéticos (200 noticias sembradas con un script en `~/desarrollo/java/tmp/Neocatecumenal-manager-app/008-noticias/`, no versionado): un visitante sin sesión ve la noticia más reciente en menos de 5 s en 4G desde que abre la app, web e iOS o Android (quickstart § 3, paso 1); un moderador que no conoce la pantalla publica una noticia en menos de 1 minuto desde el móvil (quickstart § 3, paso 3)
- [ ] T066 **Manual**: revisión de accesibilidad (FR-013, principio VII) en portada, lista, detalle, formulario, borrado y filtro: VoiceOver y TalkBack leen cada tarjeta como «título, autor, fecha»; fuente del sistema al 200 % sin cortes; movimiento reducido sin animaciones de carga; contraste AA en claro y oscuro; objetivos ≥ 48 px; «Editada» por texto (quickstart § 3, paso 6)
- [ ] T067 **Manual**: recorrer quickstart § 3 pasos 2, 4, 5 y 7 con datos sintéticos (detalle con fecha en `Europe/Madrid`, edición simultánea con dos sesiones, administrador como «Parroquia» con filtro, cinco pestañas como máximo y `/reservas` hacia `/gestion/reservas`), revisar los logs del backend tras la prueba (sin títulos ni cuerpos), comprobar con una build 1.1.0 que sigue funcionando sin noticias, y repasar uno a uno FR-001 a FR-015 y SC-001 a SC-005 diciendo cuáles se cumplen y cuáles no

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: sin dependencias; la fusión del contrato va primero. T002 y T003 dependen de T001; T005 de T004.
- **Foundational (Phase 2)**: depende de Setup y bloquea todas las historias. T014 antes de T018; T015 antes de T016, T017 y T018; T017 antes de T018 y T019.
- **User Stories (Phase 3+)**: dependen de Foundational. Orden de entrega: US1 y US2 (P1), US3 (P2).
- **Polish (Phase 6)**: el borrado en cascada (T051 a T054) y la purga (T055 y T056) necesitan Foundational y, para los tests de extremo a extremo con altas y borrados, los servicios de US2 (T042, T043); T051 y T055 pueden empezar antes; T057 va tras US1 a US3; T059 depende de T058; T064 es el último de los automatizables y T065 a T067 son manuales.

### User Story Dependencies

- **US1**: solo Foundational. Incluye el traslado de `reservas` a `gestion` (T033), que no depende de las demás historias.
- **US2**: Foundational; usa el controlador, el mapper, el cliente y las pantallas de US1 (T028, T031, T032); los tests de aplicación (T034, T035) pueden empezar antes.
- **US3**: US2 (servicios, controlador, formulario y filtro de lectura de US1).

### Within Each User Story

- Capa a capa: dominio, aplicación, adaptadores, cliente; en cada capa el test va antes que la implementación y se ve fallar.
- Contrato fusionado y generado (T001 a T003) antes del backend y del cliente; nada generado se edita a mano.
- Ficheros compartidos entre historias, en serie: `NewsController` y `NewsMapper` (T028, T043, T049), `PublishNewsService` (T042, T049), `ListNewsService` (T027, T049), `A/lib/api/news-api.ts` (T030, T044), `A/screens/news/news-form.tsx` (T045, T050), `A/i18n/es/news.ts` (T031, T045), `A/lib/auth/navigation-permissions.ts` (T033, T050).

### Parallel Opportunities

- En Setup, T002, T003 y T004.
- En Foundational, todos los tests T006 a T013 y, tras ellos, T014 y T015.
- En cada historia, todos los tests marcados [P] a la vez (aplicación, adaptadores y cliente); backend y cliente en paralelo una vez fijado el contrato.
- En Polish, T051, T052, T055, T057, T060, T061, T062 y T063 a la vez.
- No marcar [P] dos tareas del mismo módulo Maven que compilen a la vez sobre `target/` si se ejecutan con agentes en la misma rama: se solapan.
- `test-restore.sh`, `test-update.sh` y `smoke.sh` se ejecutan de uno en uno (puertos y contenedores).

---

## Parallel Example: User Story 1

```bash
Task: "Tests de ListNewsService y GetNewsService en BT/news/application/ListNewsServiceTest.java"
Task: "Tests MockMvc de lectura en BT/news/infrastructure/NewsQueryControllerTest.java"
Task: "Tests de seguridad de lectura en BT/identity/infrastructure/NewsPublicAccessTest.java"

Task: "Tests de pantallas en A/screens/news/__tests__/PublicHomeScreen.test.tsx"
Task: "Tests de hooks en A/hooks/news/__tests__/use-news-page.test.tsx"
```

---

## Implementation Strategy

### MVP First (US1 + US2)

1. Phase 1 Setup y Phase 2 Foundational.
2. Phase 3 US1 (consultar sin sesión) y Phase 4 US2 (gestión del moderador): son P1.
3. **STOP y validar**: quickstart § 2 y § 3 pasos 1 a 4, `./mvnw -B verify`.

### Incremental Delivery

1. Setup + Foundational (contrato, `V14`, dominio, persistencia).
2. US1: portada pública, lista, detalle y pestaña `noticias`.
3. US2: alta, edición y borrado del moderador.
4. US3: administrador y filtro por autor.
5. Polish: cascada, purga, privacidad, copias, versión 1.2.0, documentación, pruebas manuales y gates.

### Parallel Team Strategy

1. Un equipo cierra Setup + Foundational; después backend y cliente de cada historia por separado.
2. Los tests T051 y T055 de la cascada y la purga pueden ir en paralelo con US2 y US3; su implementación y los tests de extremo a extremo esperan a T042 y T043.
3. Despliegue: backend con `V14` → web → builds 1.2.0; no se toca `MINIMUM_APP_VERSION`.
