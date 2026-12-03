# Research: Noticias

**Feature**: `008-noticias` | **Fecha**: 2026-12-02 | **Plan**: [plan.md](./plan.md) | **Spec**: [spec.md](./spec.md)

Fuentes: `spec.md`, constitución 1.0.0, `dominio.md` (roles, contextos y reglas), plan de la 007, código de `agenda`
(`EventPurgeJob`, `PurgeExpiredEventsService`, `CommunityGuard`, `UserDeletedListener`), `community`
(`DeleteCommunityService`, `CommunityHistoryAdapter`, `CommunityEvents`), `identity` (`IdentityApi`,
`IdentitySecurityConfig`, `SessionAuthenticationFilter`, `PendingStepsAuthorization`, `ProblemDetailsHandler`), raíz
(`FreeText`), migraciones `V1` a `V13`, `api/openapi.yaml` 0.7.0, `deploy/sql/apply-erasures.sql`,
`deploy/tests/test-restore.sh`, rutas de `app/src/app/`, `navigation-permissions.ts`, `SessionGuard`, `DESIGN.md` y
`react-native-screens` (`TabsHost.kt`). No quedan `NEEDS CLARIFICATION`.

## R1. Módulo `news` y sus dependencias

**Contexto**: Noticias es el contexto 6 de `dominio.md`, aún sin implementar. Necesita saber quién opera (rol y
comunidad), si existe la comunidad autora, cómo se presenta y enterarse del borrado de una comunidad.

**Opciones**:

1. **Dentro de `community`**: Pro: tiene el nombre y el borrado a mano. Contra: mezcla un contexto público con el
   directorio de hermanos, que es el más sensible; rompe «un módulo por contexto».
2. **Módulo propio `news`** (elegida) con `allowedDependencies = {"identity", "community", "generated"}`: usuario actual,
   número de la comunidad y bloqueo compartido por `IdentityApi`; evento de borrado por la raíz de `community`.

**Decisión**: opción 2. `news` no expone API pública (nadie depende de él), así que no hay interfaz raíz; la interfaz
generada por la etiqueta `news` se llama `NewsApi` en `generated.api` y no choca con nada.

**Consecuencias**: `community` no conoce `news` (sin ciclos). `ApplicationModules.verify()` lo comprueba.

## R2. Borrado en cascada al borrar una comunidad

**Contexto**: FR-011 y el caso límite exigen que las noticias de una comunidad desaparezcan con ella. Hoy
`DeleteCommunityService` bloquea la comunidad, bloquea su fila del catálogo de `identity` (`lockForRemoval`), comprueba
que no tiene hermanos, usuarios ni historia (`CommunityHistory` → agenda y reservas) y borra. No existe ningún evento de
borrado de comunidad. Los eventos entre módulos se consumen hoy con `@EventListener` síncrono (`UserDeleted`,
`MemberDeleted`), sin registro de publicaciones de Modulith.

**Opciones**:

1. **FK `news.author_community_id → identity_community(id) ON DELETE CASCADE`**: Pro: atómico y sin código. Contra: FK
   entre tablas de módulos distintos (la 007 lo descarta: «sin tablas compartidas ni FK entre módulos»); el borrado
   queda escondido en la base de datos.
2. **`community` llama a `news` por una API (`NewsApi.deleteFor`)**: Pro: atómico. Contra: `community → news` y
   `news → community` (para la etiqueta y el evento) forman un ciclo; `community` tendría que conocer un contexto que no
   le concierne.
3. **Que las noticias cuenten como historia y bloqueen el borrado**: contradice la spec.
4. **Evento `CommunityDeleted(UUID communityId)` en la raíz de `community`, publicado por `DeleteCommunityService` tras
   `catalog.remove` y consumido en `news` con `@EventListener` síncrono** (elegida).
5. **El mismo evento con `@ApplicationModuleListener` (asíncrono tras el commit)**: Pro: desacopla la transacción.
   Contra: necesita el registro de publicaciones (`event_publication`) que el proyecto no usa; entre el commit y el
   listener la lista pública mostraría noticias de una comunidad que ya no existe y sin etiqueta.

**Decisión**: opción 4. Mismo patrón que `UserDeleted` y `MemberDeleted`: atómico (si falla el borrado de noticias, no se
borra la comunidad) y sin FK entre módulos. `CommunityEvents` gana `publish(CommunityDeleted)` y `SpringCommunityEvents`
lo implementa.

**Carrera con un alta**: el alta de una noticia de comunidad toma `IdentityApi.lockCommunityForShare(id)` antes de
insertar (como `agenda`). El borrado toma `lockForRemoval` (exclusivo) antes de publicar el evento. Si el alta llega
primero, el borrado espera y luego borra también la noticia nueva; si llega después, `lockCommunityForShare` devuelve
`false` y el alta responde `422 COMMUNITY_NOT_FOUND`. No quedan huérfanas.

**Consecuencias**: un cambio pequeño en `community` (evento y publicación); log del borrado solo con `communityId` y el
número de noticias borradas.

## R3. Autor y etiqueta pública de la comunidad

**Contexto**: el autor es una comunidad o «Parroquia» (FR-003, FR-010). La spec habla del «nombre de la comunidad»
(US1-1), pero en toda la app la comunidad se presenta por su número («Comunidad 3»); el nombre (`community.name`) es
opcional y solo lo tiene `community`. El visitante no puede llamar a `GET /api/communities`.

**Opciones**:

1. **Solo el número, resuelto al leer desde `IdentityApi.communities()`** (elegida): Pro: coherente con el resto de la
   app; sin tocar la API de `community`. Contra: no muestra el nombre opcional.
2. **Copiar el número en la noticia al publicarla**: Pro: lectura sin consultas. Contra: queda desfasado al renumerar;
   duplica datos de otro contexto.
3. **Número y nombre con una operación nueva `CommunityApi.labels()`**: Pro: muestra el nombre cuando existe. Contra:
   amplía la API de `community` para un dato que el resto de la app no enseña.

**Decisión**: opción 1, confirmada por el usuario. El contrato devuelve `author.kind`, `author.communityId` y
`author.communityNumber`; el cliente compone «Comunidad 3» o «Parroquia». «Nombre de la comunidad» de US1-1 se lee como
esa etiqueta.

**Consecuencias**: una consulta más por página a `IdentityApi.communities()` (decenas de filas, sin N+1). La autora se guarda como `author_community_id`
nulo = parroquia.

## R4. Endpoints públicos y seguridad

**Contexto**: FR-001 y FR-007. La cadena de `IdentitySecurityConfig` exige autenticación salvo una lista explícita
(`/api/sessions` POST, `/api/health`, `/api/compatibility`). `SessionAuthenticationFilter` deja anónima una petición con
token inválido, así que un `permitAll` funciona también con una cookie caducada.

**Opciones**:

1. **Prefijo `/api/public/news`** para la consulta y `/api/news` para la gestión: Pro: una regla de seguridad por
   prefijo. Contra: dos recursos para la misma noticia; el moderador consulta por la ruta pública y gestiona por otra.
2. **Mismo recurso `/api/news`, con `permitAll` solo para `GET /api/news` y `GET /api/news/*`** (elegida); `POST`, `PUT`
   y `DELETE` siguen autenticados.
3. **Cadena de seguridad propia en `news`**: Pro: `identity` no conoce rutas de otros. Contra: dos `SecurityFilterChain`
   con orden y filtros de sesión duplicados; más riesgo que dos `requestMatchers`.

**Decisión**: opción 2. En OpenAPI, `security: [{}, {bearerAuth: []}, {cookieAuth: []}]` en las dos operaciones `GET`
(autenticación opcional: con sesión se calcula `canManage`). Un `401` del filtro nunca llega a estas rutas.

**Pasos pendientes del primer acceso**: `PendingStepsAuthorization` respondería `403` a una sesión con pasos pendientes,
y FR-001 pide la consulta con o sin sesión. `isReachable` deja pasar `GET /api/news` y `GET /api/news/*` aunque haya
pasos pendientes; el resto de rutas sigue bloqueado. Esas sesiones reciben `canManage = false` (sin pasos completados no
se gestiona nada).

**Consecuencias**: `IdentitySecurityConfig` gana dos `requestMatchers(HttpMethod.GET, ...)` y
`PendingStepsAuthorization.isReachable` las dos rutas de lectura; tests MockMvc de anónimo, token caducado, sesión con
pasos pendientes (`200` en lectura, `403` en escritura) y métodos de escritura sin sesión (`401`).

## R5. Autorización

**Decisión**: `NewsPolicy` en el dominio, con `Actor(role, communityId)` y la autora:

| Operación | Administrador | Moderador | Registrado | Visitante |
|---|---|---|---|---|
| Consultar | sí | sí | sí | sí |
| Crear como parroquia | sí | `403` | `403` | `401` |
| Crear como comunidad X | X existe, si no `422 COMMUNITY_NOT_FOUND` | solo su comunidad; otra `403` | `403` | `401` |
| Editar o borrar | cualquiera | solo autora = su comunidad; parroquia u otra `403` | `403` | `401` |

Orden de comprobación al editar o borrar: `404 NOT_FOUND` → `403 FORBIDDEN` → `422` → `409 CONCURRENT_MODIFICATION`. En el alta, `403` va antes que `422`: un moderador que envía `PARISH` o el `communityId` de otra comunidad recibe `403`. La
noticia es pública, así que `403` no filtra nada. Los permisos se evalúan con el usuario actual en cada petición: el
moderador que cambia de comunidad o de rol pierde la gestión al instante (caso límite). En el alta, `authorKind` es
opcional (por defecto `COMMUNITY`); `communityId` es obligatorio para el administrador con `COMMUNITY`
(`422 COMMUNITY_REQUIRED`) y el moderador puede omitirlo o mandar el suyo (patrón de la 007). `communityId` con
`PARISH` responde `422 FIELD_NOT_ALLOWED`.

**Comunidad desactivada**: spec FR-006. Decisión: el alta para una comunidad desactivada se rechaza con
`422 COMMUNITY_DEACTIVATED` (como el alta de eventos); sus noticias siguen visibles, editables y borrables. Confirmado por el usuario; es una
decisión del plan, no una violación.

**Alternativa descartada**: `404` para no revelar existencia; no aplica a un contenido público.

## R6. Edición concurrente

**Contexto**: FR-008 y el caso límite: gana el primero; el segundo recibe aviso.

**Opciones**:

1. **`version` en el cuerpo de `PUT`** (elegida), como `UpdateEvent` de la 007: el servicio compara la leída con la
   actual (`409 CONCURRENT_MODIFICATION`) y `@Version` de JPA cubre la carrera entre lectura y escritura.
2. **`ETag` / `If-Match`**: Pro: estándar HTTP. Contra: distinto del resto del contrato y del cliente.

**Decisión**: opción 1. `ObjectOptimisticLockingFailureException` se traduce al mismo `409`. Una edición sin cambios
(título y cuerpo iguales tras normalizar) no cambia `editedAt` ni la versión. El borrado no lleva versión (FR-008 solo la
pide al editar; igual que `deleteEvent`).

## R7. Texto plano, normalización y límites

**Contexto**: FR-003, FR-012, SC-004. `FreeText` (raíz) ya ofrece `hasForbiddenCharacter` (títulos de una línea) y
`hasControlCharacterOtherThanWhitespace` (textos con saltos).

**Decisión**:

- `NewsTitle`: NFC, `strip`, vacío → `REQUIRED`, carácter de control o formato → `INVALID_FORMAT`, > 120 puntos de código
  → `TOO_LONG`.
- `NewsBody`: NFC, `\r\n` y `\r` → `\n`, `strip`, vacío → `REQUIRED`, control distinto de `\n` y `\t` → `INVALID_FORMAT`,
  > 4000 puntos de código → `TOO_LONG`.
- Se guarda tal cual; no se escapa ni se sanea en el servidor: la respuesta es JSON y el cliente lo pinta con `Text`, que
  no interpreta HTML, Markdown ni enlaces (en web, `react-native-web` crea nodos de texto). Prohibido en el cliente:
  `dangerouslySetInnerHTML`, librerías de Markdown y autolinks.
- Contrato: FR-003 mide tras quitar espacios, pero `maxLength` del contrato se aplicaría antes. Por eso el contrato fija
  topes técnicos holgados (título 480, cuerpo 16000) y describe los límites reales; el dominio da el `TOO_LONG` exacto.
  Sin `minLength`: el texto hecho de espacios llega al dominio y responde `REQUIRED` por campo (US2-2).
- Extracto de la lista (`excerpt`): primeros 200 puntos de código del cuerpo con los saltos de línea convertidos en
  espacios, cortado en el último espacio y con «…» si se corta. Se calcula en `application` (función pura del cuerpo).

**Alternativa descartada**: recortar en el cliente con `numberOfLines`. Obliga a bajar 20 cuerpos de hasta 4000
caracteres en 4G para la portada (SC-001).

## R8. Paginación y filtro por autor

**Contexto**: FR-002 (20 por página, de la más reciente a la más antigua, cargar las siguientes) y FR-015 (filtro del
administrador).

**Opciones**:

1. **`page`/`size` con `totalItems`** (elegida), como `EventPage`; orden `published_at desc, id desc`.
2. **Cursor por `(publishedAt, id)`**: Pro: sin duplicados si se publica mientras se pagina. Contra: patrón nuevo en
   contrato y cliente; con unas decenas de noticias al mes el riesgo es mínimo.

**Decisión**: opción 1, `size` 1..20 (por defecto 20), `page` 0..10000. El cliente deduplica por `id` al añadir páginas.
Filtro: `authorKind` (`PARISH` | `COMMUNITY`) y `authorCommunityId`; `authorCommunityId` sin `authorKind=COMMUNITY` o
`COMMUNITY` sin id → `422`. Un `authorCommunityId` de una comunidad inexistente (o borrada) devuelve una página vacía
(`200`, `totalItems` 0), sin consultar `identity`: el filtro no valida existencia. El filtro no se restringe por rol (los datos son públicos); el cliente solo lo muestra al
administrador.

## R9. Retención y purga

**Contexto**: FR-011: un año desde la publicación. La 007 purga eventos con `EventPurgeJob` (`@Scheduled`, 03:45
`Europe/Madrid`) que llama al caso de uso `PurgeExpiredEvents`.

**Decisión**: `PurgeExpiredNews` + `NewsPurgeJob` a las 03:50 `Europe/Madrid`; borra `published_at < corte`, con
`corte = ZonedDateTime.now(clock en Europe/Madrid).minusYears(1).toInstant()`. Las lecturas, la edición y el borrado
aplican el mismo corte, así que una noticia caducada que el job aún no ha borrado ya no se ve ni se gestiona (`404`).
Log: solo el número de noticias borradas.

**Alternativa descartada**: solo filtrar en lectura sin borrar; incumple el borrado de FR-011.

## R10. Pantalla de inicio pública y navegación del cliente

**Contexto**: FR-014. Hoy `/` es `(app)/index.tsx`, dentro de `SessionGuard`, que manda al visitante a `/login`. Las
pestañas son `agenda`, `reservas`, `gestion`, `comunidad` y `cuenta`; el moderador y el administrador ya ven las cinco.
`DESIGN.md` fija «max 5 items» y `react-native-screens` lanza una excepción en Android con más de cinco pestañas
visibles (`BottomNavigationView supports at most 5 items`).

**Opciones para el visitante**:

1. **Portada pública en un grupo `(public)`** (elegida): `/inicio` (lista y botón «Iniciar sesión») y `/inicio/[newsId]`
   (detalle). `SessionGuard` redirige al anónimo a `/inicio` en lugar de `/login`. El layout de `(public)` manda a `/` a
   quien ya tiene sesión (que sigue a sus pasos pendientes o a su primera pestaña).
2. **Noticias dentro de `login.tsx`**: mezcla el formulario con una lista paginada; peor para lector de pantalla.

**Opciones para el registrado, moderador y administrador** (sexta pestaña imposible):

1. **`reservas` pasa a ser una sección de `gestion`** (`/gestion/reservas`, `/gestion/reservas/nueva`) y entra la pestaña
   `noticias` (elegida, provisional): `gestion` ya agrupa salones y lugares; solo la ven moderador y administrador, igual
   que `reservas`. Pestañas: registrado `agenda, noticias, comunidad, cuenta`; moderador y administrador `agenda,
   noticias, gestion, comunidad, cuenta`.
2. **Noticias dentro de `agenda`** con un selector «Agenda | Noticias»: sin tocar pestañas, pero esconde las noticias y
   mezcla dos listas paginadas en una pantalla.
3. **`cuenta` sale de las pestañas** a un botón de cabecera: rompe la regla «icono y texto» y esconde cerrar sesión.

**Decisión**: opciones 1 y 1, confirmadas por el usuario. `reservas` pasa a `gestion/reservas/` y una ruta
`(app)/reservas/index.tsx`, fuera de las pestañas, redirige `/reservas` a `/gestion/reservas` para no romper enlaces de
la app 1.1.0.

**Consecuencias**: crear, editar y borrar viven en la pestaña `noticias` (alta y edición como `formSheet`, según
`DESIGN.md`). El detalle se comparte entre la portada pública y la pestaña con el mismo componente de `screens/news/`.

## R11. Contrato aditivo y versión mínima de la app

**Contexto**: reglas 5 (contrato primero) y 12 (contrato aditivo).

**Decisión**: 0.7.0 → 0.8.0 solo añade: etiqueta `news`, cinco operaciones, parámetro `NewsId`, respuestas
`NewsNotFound` y `NewsStateConflict` y esquemas `NewsAuthorKind`, `NewsAuthor`, `News`, `NewsSummary`, `NewsPage`,
`CreateNews` y `UpdateNews`. Reutiliza códigos existentes (`NOT_FOUND`, `FORBIDDEN`, `CONCURRENT_MODIFICATION`,
`REQUIRED`, `TOO_LONG`, `INVALID_FORMAT`, `COMMUNITY_REQUIRED`, `COMMUNITY_NOT_FOUND`, `COMMUNITY_DEACTIVATED`,
`FIELD_NOT_ALLOWED`): ningún `enum` cambia. La app 1.1.0 no llama a nada nuevo ni cambia de forma: **no se sube
`MINIMUM_APP_VERSION`** (sigue 1.1.0). La app pasa a 1.2.0 para publicar la portada; quien siga en 1.1.0 no ve noticias
hasta actualizar, sin errores.

## R12. Migración compatible

**Decisión**: `V14__news.sql` solo crea la tabla `news` y sus índices. El backend 0.7.0 arranca con `ddl-auto: validate`
(no mapea la tabla) y Flyway ignora la migración futura al volver atrás; `deploy/tests/test-update.sh` lo cubre sin
cambios. Sin FK hacia `identity_community` (R2).

## R13. Supresiones, copias y privacidad

**Contexto**: regla 13 y FR-010.

**Decisión**:

- `news` no guarda usuarios (ni `created_by` ni `edited_by`) y no cambia columnas de `identity`, `community`, `agenda`
  ni `spaces`: `deploy/sql/apply-erasures.sql` **no cambia**; borrar un usuario no toca las noticias.
- `deploy/tests/test-restore.sh` no está obligado por la regla 13, pero se añade una noticia sintética de la comunidad 1 y
  otra de la parroquia al `seed` y se comprueba que sobreviven a la restauración (verifica que la copia incluye la tabla
  nueva). El borrado de una comunidad no es una supresión RGPD: una restauración anterior a ese borrado la devuelve con
  sus noticias, igual que hoy con la comunidad.
- Logs: `newsId`, `authorCommunityId` y contadores; nunca título, cuerpo ni ids de usuario. El aviso de no poner datos
  personales va bajo los campos del formulario (i18n).
- Acceso, rectificación y borrado: no hay datos personales propios del contexto; el texto libre se rectifica o borra con
  la edición y el borrado.
