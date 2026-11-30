# Research: Grupos aleatorios

**Feature**: `005-grupos-aleatorios` | **Plan**: [plan.md](./plan.md)

Fuentes: `spec.md`, `.specify/memory/constitution.md`, `.agents/context/dominio.md` (§ Bounded contexts y Reglas),
`specs/003-comunidades-hermanos/{plan.md,contracts/}`, `api/openapi.yaml` (paths de comunidades y hermanos,
`components.responses` y `Problem`), `backend` (`community`, `ProblemDetailsHandler`, `application.yml`),
`deploy/edge/nginx.conf` y `app/src` (rutas, `DirectoryScreen`, `CommunityPicker`).

No quedan `NEEDS CLARIFICATION`.

## R1. Dónde se calcula el sorteo

**Contexto**: el reparto es una función pura sobre el directorio de la comunidad. El registrado ya recibe ese directorio
por `GET /api/members`. FR-007 prohíbe guardar el resultado, el número de grupos y quién lo pidió, también en registros
técnicos. La constitución exige contrato primero (V), dominio puro con tests primero (I, IV) y un módulo por contexto
(III), y `dominio.md` enumera «Grupos aleatorios» como contexto propio.

**Opciones**:

| Opción | Pros | Contras |
|---|---|---|
| A. Cliente: barajar la respuesta de `GET /api/members` | sin endpoint, sin backend ni cambio de contrato; ninguna línea de log distinta de abrir el directorio; volver a sortear sin red | la regla de negocio vive solo en TypeScript, fuera del dominio Java y de `dominio.md`; el cliente recibe teléfonos y correos consentidos que el reparto no necesita (VIII); `listMembers` exime al administrador de `COMMUNITY_DEACTIVATED`, así que FR-015 dependería solo del cliente; aleatoriedad de `Math.random` (o dependencia nueva `expo-crypto`); cada plataforma (web, iOS, Android) ejecuta su copia |
| B. Backend: endpoint que devuelve el reparto | regla en el dominio Java, testeada sin Spring; permisos y desactivación aplicados en servidor (FR-012, FR-013, FR-015); respuesta solo con nombres (minimización real); `SecureRandom`; un único algoritmo para todos los clientes | endpoint, módulo y cambio de contrato nuevos; cada sorteo es una petición; hay que garantizar que nada del reparto llega a logs ni a cachés |

**Decisión**: B. La minimización (VIII) y que FR-013/FR-015 no dependan del cliente pesan más que ahorrarse un endpoint.
El riesgo de traza se controla: el borde (`deploy/edge/nginx.conf`) registra solo fecha, método, ruta sin query con ids
enmascarados, estado, bytes y duración; los parámetros van en el cuerpo, que nadie registra; el backend no registra
nada en el camino feliz y sus manejadores de errores solo `code` y `status`; Spring Security ya envía
`Cache-Control: no-store`.

**Consecuencias**: el borde registra que hubo una petición a `/api/random-groups` (hora, estado, tamaño), sin quién, sin
número de grupos y sin nombres: compatible con FR-007. Volver a sortear exige red; sin red se muestra el mensaje del caso límite
«fallo de red al generar».

## R2. Módulo Modulith

**Contexto**: el reparto necesita los nombres de los hermanos y el estado de la comunidad, que son de `community`.

**Opciones**:

| Opción | Pros | Contras |
|---|---|---|
| A. Caso de uso dentro de `community` | reutiliza `MemberAccessPolicy`, `ActorResolver`, `DirectoryOrder` y el manejador de errores | mezcla en `community` un contexto que `dominio.md` separa; `community` ya es el módulo más grande (19 operaciones) |
| B. Módulo nuevo `groups` que lee de `community` por su raíz | sigue `dominio.md` y el principio III; `groups` no tiene tablas ni escribe nada, y se puede verificar como tal; dependencia en un solo sentido | `community` necesita por primera vez una API raíz (`CommunityApi`); la regla de alcance por rol se escribe en `groups` (pocas líneas, sin duplicar estado) |

**Decisión**: B, módulo `groups` con `allowedDependencies = {"identity", "community", "generated"}`. `community` gana
`CommunityApi.roster(UUID)` (ver [contracts/community-roster-api.md](./contracts/community-roster-api.md)), que devuelve
`active` y los nombres en orden de directorio, sin ids ni contacto. La regla de quién puede pedir qué comunidad es de
`groups` (`GroupingPolicy`) y se aplica antes de consultar a `community`, de modo que un registrado que pide otra
comunidad recibe `403` sin que se lea nada.

**Consecuencias**: sin ciclos (`groups → community → identity`); `community` no conoce `groups`. Si en el futuro la
regla de visibilidad del directorio cambia, hay que revisar `GroupingPolicy` a la vez (mismo criterio: administrador,
o comunidad propia).

## R3. Forma del endpoint

**Contexto**: la operación no cambia estado, pero cada llamada debe dar un sorteo nuevo y sus parámetros no deben acabar
en ningún log.

**Opciones**:

| Opción | Pros | Contras |
|---|---|---|
| A. `GET /api/random-groups?groupCount=N&communityId=…` | método seguro; parseo estricto de la query | la query viaja en la URL: hoy el borde no la registra, pero cualquier registro futuro (proxy, APM, historial del navegador web) la capturaría; semántica de recurso cacheable para algo que cambia en cada llamada |
| B. `POST /api/random-groups` con cuerpo `{groupCount, communityId?}` → `200` | parámetros fuera de la URL; «ejecuta un sorteo» como acción; ninguna caché intermedia reutiliza respuestas de `POST` | `POST` para algo que no persiste; sin reintento automático de intermediarios (no hace falta) |
| C. `POST /api/communities/{communityId}/random-groups` | el alcance va en la ruta | el registrado tendría que conocer y mandar su `communityId`; rompe la convención de `/api/members` (comunidad implícita salvo administrador) |

**Decisión**: B, operación `drawRandomGroups`, etiqueta nueva `random-groups` (interfaz generada `RandomGroupsApi`,
implementada solo por `groups`). Respuesta `200` sin `Location`. Errores:

| Estado | Código | Cuándo |
|---|---|---|
| 401 | `UNAUTHENTICATED` | sin sesión, sesión caducada o usuario borrado (cadena de seguridad de 002) |
| 403 | `PRIVACY_NOTICE_PENDING`, `PASSWORD_CHANGE_REQUIRED` | sesión restringida (filtro `PendingStepsAuthorization` de 002, sin cambios) |
| 403 | `FORBIDDEN` | registrado o moderador con `communityId` distinto del suyo, exista o no (FR-013; igual que `listMembers`) |
| 404 | `NOT_FOUND` | solo administrador, `communityId` inexistente |
| 409 | `COMMUNITY_DEACTIVATED` | comunidad desactivada, para todos los roles, administrador incluido (FR-015) |
| 422 | `VALIDATION_FAILED` | `groupCount` ausente (`groupCount`, `REQUIRED`); entero fuera de 2–20 (`groupCount`, `INVALID_FORMAT`); decimal, texto o cuerpo ilegible (`body`, `INVALID_FORMAT`, como en el resto de la API); administrador sin `communityId` (`communityId`, `REQUIRED`) |

No se usa `400`: la convención del proyecto (`ProblemDetailsHandler`) responde a toda entrada inválida con `422
ValidationProblem`. `application.yml` ya tiene `allow-coercion-of-scalars: false` y `accept-float-as-int: false`, así
que `2.5` y `"5"` no se convierten: Jackson falla, `ProblemDetailsHandler` responde `422` con campo `body` y `INVALID_FORMAT`, sin código nuevo. El cliente no los envía (selector − / +).

Comunidad sin hermanos: `200` con `groupCount` grupos vacíos. No es un error (SC-002 incluye M = 0); el cliente muestra
el mensaje de FR-016 cuando todos los grupos están vacíos.

**Consecuencias**: contrato solo aditivo: una ruta, una etiqueta, dos respuestas y cuatro esquemas nuevos; ningún
código de `Problem` ni de validación nuevo; `info.version` 0.4.0 → 0.5.0; `MINIMUM_APP_VERSION` no cambia (regla 12).

## R4. Fuente de aleatoriedad

**Opciones**:

| Opción | Pros | Contras |
|---|---|---|
| A. `java.util.Random` | simple, reproducible con semilla | estado de 48 bits: alcanza una fracción ínfima de las 80! permutaciones; predecible |
| B. `SecureRandom` instanciado dentro del dominio | buena calidad | el test de SC-003 no sería reproducible; el dominio crearía su propia fuente |
| C. `java.util.random.RandomGenerator` inyectado: `SecureRandom` en producción, generador con semilla en tests | dominio puro (interfaz del JDK, como `Clock`); producción imprevisible y bien distribuida; tests deterministas | ninguno relevante |

**Decisión**: C. El dominio recibe un `RandomGenerator` como argumento; `GenerateRandomGroupsService` lo recibe por
constructor; `groups.infrastructure.config` publica un `SecureRandom` (`new SecureRandom()`, no bloqueante, seguro entre
hilos). Los tests usan `RandomGeneratorFactory.of("L64X128MixRandom").create(seed)`.

**Consecuencias**: es una dependencia técnica del JDK, como `Clock` en `ClockConfig`, no un puerto propio. Ningún PRNG
alcanza literalmente las 80! permutaciones; la equiprobabilidad de FR-006 se verifica estadísticamente (R6).

## R5. Algoritmo

**Contexto**: FR-004 (tamaños ⌊M/N⌋ o ⌈M/N⌉), FR-005 (grupos vacíos si N > M) y FR-006 (todo reparto válido
equiprobable, y también qué grupos son los grandes).

**Opciones**:

| Opción | Pros | Contras |
|---|---|---|
| A. Fisher-Yates de los hermanos y reparto por turnos (posición i → grupo i mod N + 1) | O(M), sencillo | los grupos grandes son siempre los primeros: incumple FR-006 |
| B. A más una permutación Fisher-Yates de los números de grupo (posición i → grupo π(i mod N)) | O(M + N); uniforme: qué r grupos son grandes es un subconjunto uniforme y, dado ese reparto de tamaños, la asignación de hermanos es uniforme | dos barajados |
| C. Asignar cada hermano a un grupo al azar y reequilibrar | — | no garantiza uniformidad ni equiprobabilidad |

**Decisión**: B. Con σ y π uniformes e independientes, la probabilidad de cada reparto etiquetado válido es
1 / (C(N, r) · M! / ((q+1)!^r · q!^(N−r))), con M = qN + r, igual para todos. Dentro de cada grupo, los hermanos se
ordenan por su posición en la lista de `CommunityApi.roster`, que ya viene en orden de directorio (FR-009): `groups` no
reimplementa el `Collator` de `DirectoryOrder`.

**Consecuencias**: el orden de grupos vacíos o grandes en pantalla es aleatorio; la spec no pide agruparlos al final.

## R6. Cómo se testean SC-002 y SC-003

**Decisión**: tests de dominio en JUnit sin Spring, deterministas por semilla fija:

- SC-002: bucle exhaustivo M ∈ 0..80, N ∈ 2..20 (1539 casos): N grupos numerados 1..N, cobertura y unicidad (multiconjunto
  igual al de entrada, duplicados de nombre incluidos), max − min ≤ 1, exactamente min(M, N) grupos no vacíos si M < N.
- SC-003: N = 4, M = 12, 100 000 sorteos; matriz 12 × 4 de frecuencias; cada celda dentro de ±3 % relativo de 25 000
  (±750; σ ≈ 137, unas 5,5 σ). Semilla fija: el test no es intermitente. Tarda < 1 s.
- FR-006 completo: M = 3, N = 2 → los 6 repartos etiquetados válidos; 60 000 sorteos; cada uno dentro de ±3 % relativo
  de 10 000. Y M = 13, N = 4: cada número de grupo es el de 4 hermanos con frecuencia 1/4 ± 3 %.
- Una sola pasada de SC-003 con el `SecureRandom` de producción (sin semilla) en el test del cableado: probabilidad de
  falso fallo ≈ 2·10⁻⁶ por ejecución, asumible, y detecta un cableado sesgado.

**Alternativas**: test χ² con umbral estadístico (más fino, pero menos legible que el criterio de la spec); test con
`SecureRandom` siempre (no determinista).

## R7. Privacidad y efimeridad

**Decisión**:

- `groups` no tiene `infrastructure/out/persistence`, ni entidades, ni migraciones, ni eventos; `CommunityApi.roster` es
  `@Transactional(readOnly = true)`. Un test de ArchUnit prohíbe a `groups` depender de `jakarta.persistence` y de
  `org.springframework.data`.
- Ningún `log.*` en `groups` salvo el del manejador de errores, que solo escribe `code` y `status` (patrón de
  `CommunityProblemHandler`). Test con log capturado: ni nombres, ni `groupCount`, ni ids de usuario o comunidad.
- La respuesta solo lleva `givenName` y `surnames`; test de que el JSON no tiene más claves.
- Cliente: el resultado vive en el estado del hook de la pantalla; nada en `SecureStore`, almacenamiento web, parámetros
  de ruta ni cachés globales; se pierde al desmontar la pantalla, al cambiar de comunidad y al cerrar sesión.
- Copias de seguridad y supresiones (regla 13): no cambia ninguna columna; nada que revisar en `apply-erasures.sql`.

## R8. Pantalla en el cliente

**Opciones**:

| Opción | Pros | Contras |
|---|---|---|
| A. Pestaña nueva «Grupos» | acceso directo | el moderador ya tiene 5 pestañas; la sexta acaba en «Más» en iOS |
| B. Pantalla `comunidad/grupos` en la pila de la pestaña Comunidad, con acceso desde el directorio | todos los roles con sesión ya tienen esa pestaña; contexto natural (son los hermanos del directorio) | un toque más |

**Decisión**: B. Botón «Hacer grupos» en `DirectoryScreen` (estado `ready`) que abre `/comunidad/grupos`. La pantalla
repite el patrón del directorio: el administrador elige comunidad con `CommunityPicker` (preseleccionada si viene del
directorio con una elegida, por parámetro `communityId`); al cambiarla se borra el resultado (US4-4). Selector − / + de
48 px, valor inicial 2, límites 2–20 (FR-019), sin teclado. «Copiar» con `expo-clipboard` y «Compartir» con `Share` de
React Native, oculto si la plataforma no lo ofrece (US3-4). Ninguna dependencia nueva.

## R9. Respuestas tardías y repetición

**Decisión**: el hook numera cada petición y descarta respuestas que no sean la última («pulsar Generar varias veces»);
mientras hay una en curso, «Generar» sigue activo pero solo se muestra el último reparto. Ante error de red, el
resultado anterior se borra y se muestra el mensaje, sin datos personales.
