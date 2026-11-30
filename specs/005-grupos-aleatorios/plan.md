# Implementation Plan: Grupos aleatorios

**Branch**: `feat/005-grupos-aleatorios` | **Date**: 2026-11-30 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `specs/005-grupos-aleatorios/spec.md`

## Summary

El registrado (y por herencia el moderador; el administrador tras elegir comunidad) reparte al azar a los hermanos de su
comunidad en 2–20 grupos lo más parejos posible, con grupos vacíos si hay más grupos que hermanos, y copia o comparte el
resultado. Nada se guarda.

Enfoque técnico:

- Módulo Spring Modulith nuevo `groups`, sin tablas ni escrituras, que lee el roster de la comunidad por una API raíz
  nueva de `community` (`CommunityApi.roster`), con nombre y apellidos en orden de directorio y nada más (R1, R2).
- `POST /api/random-groups` con cuerpo `{groupCount, communityId?}` → `200`; errores 401/403/404/409/422 con los
  códigos ya existentes; sin códigos nuevos (R3).
- Sorteo en dominio Java puro: Fisher-Yates de los hermanos y de los números de grupo, reparto por turnos; todo reparto
  etiquetado válido es equiprobable. `RandomGenerator` inyectado: `SecureRandom` en producción, semilla fija en tests
  (R4, R5).
- SC-002 y SC-003 con tests de dominio deterministas (R6). Privacidad: nada en logs, cachés ni almacenamiento (R7).
- Cliente: pantalla `comunidad/grupos` en la pestaña Comunidad, con acceso desde el directorio (R8).
- Contrato primero: borrador en `contracts/random-groups.openapi.yaml`, fusión aditiva 0.4.0 → 0.5.0.

## Technical Context

**Language/Version**: Java 25 (backend); TypeScript strict (cliente)

**Primary Dependencies**:

- Backend: Spring Boot 4, Spring Modulith, Spring Security (de 002). Sin dependencias nuevas; `SecureRandom` y
  `RandomGenerator` del JDK.
- Generación: `openapi-generator-maven-plugin` existente; interfaz nueva `RandomGroupsApi` (etiqueta `random-groups`).
- Cliente: Expo 58, Expo Router, NativeWind, React Native Reusables, `openapi-fetch`, `openapi-typescript`,
  `expo-clipboard` (ya instalado), `Share` de React Native. Sin dependencias nuevas.

**Storage**: N/A. Sin migraciones, tablas ni columnas; solo lectura de `community_member` y `community` vía `community`.

**Testing**:

- JUnit 5 y AssertJ sin Spring: `GroupCount`, `Draw` (SC-002 exhaustivo, SC-003 con semilla, equiprobabilidad completa
  en un caso pequeño, grupo grande uniforme), `GroupingPolicy`, `GenerateRandomGroupsService` con roster falso.
- Testcontainers PostgreSQL: `CommunityApi.roster` (orden, desactivada, inexistente, solo lectura).
- MockMvc con la cadena de seguridad real: matriz de roles y comunidades, 401/403/404/409/422, minimización de la
  respuesta, `Cache-Control: no-store`, log capturado sin datos personales.
- `ModularityTest` y `ArchitectureTest` existentes, más una regla ArchUnit: `groups` no depende de persistencia.
- Cliente: `jest-expo` y Testing Library para `lib/groups`, `useRandomGroups` y la pantalla.

**Target Platform**: servidor Linux (JVM) y cliente Expo web, iOS y Android

**Project Type**: web-service + cliente móvil/web

**Performance Goals**: un sorteo de 80 hermanos y 20 grupos en < 200 ms p95 extremo a extremo en servidor; SC-001
(reparto en < 30 s desde abrir la pantalla).

**Constraints**:

- Nada del reparto, del número de grupos ni de quien lo pide en almacenamiento, copias ni logs (FR-007, FR-017).
- Respuesta solo con nombre y apellidos (FR-009, VIII).
- Alcance por comunidad decidido en servidor antes de leer datos (FR-013).

**Scale/Scope**:

- Backend: 1 módulo nuevo (`groups`), 1 operación HTTP nueva, 1 API raíz nueva en `community` con un método.
- Cliente: 1 pantalla, 1 componente `ui` nuevo (selector − / +), 1 hook, 3 ficheros de `lib/groups` y el cliente de API, cambios menores en el
  directorio y la navegación.

## Dependencies

- **`002-identity-access`** (implementada): sesión, roles, sesión restringida (`PendingStepsAuthorization`),
  `IdentityApi.currentUser`. Sin cambios.
- **`003-comunidades-hermanos`** (implementada): comunidades, hermanos, `DirectoryOrder`, estado desactivado,
  `CommunityPicker` y `DirectoryScreen`. Gana `CommunityApi` en su raíz; nada más cambia.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principio | Cómo lo cumple el plan | Pre | Post |
|---|---|---|---|
| I. Dominio puro | `groups.domain` sin Spring, JPA ni Jackson; aleatoriedad por `java.util.random.RandomGenerator` recibido como argumento, como el reloj en 003 | PASS | PASS |
| II. Puertos y adaptadores | `GenerateRandomGroups` (entrada) y `CommunityRosters` (salida) en `groups.application.port`; adaptadores REST y hacia `community` en `groups.infrastructure`; `RandomGenerator` es interfaz del JDK, no infraestructura | PASS | PASS |
| III. Un módulo por contexto | `groups` es el contexto 7 de `dominio.md`; `groups → community` y `groups → identity` solo por sus raíces (`CommunityApi`, `IdentityApi`); `community` no importa `groups`; ninguna tabla compartida; `ApplicationModules.verify()` | PASS | PASS |
| IV. Tests primero | cada regla (rango, cobertura, uniformidad, equiprobabilidad, alcance, desactivada) nace de un test de dominio sin Spring; roster con Testcontainers; [quickstart.md](./quickstart.md) § 2 mapea cada escenario | PASS | PASS |
| V. Contrato primero | borrador `contracts/random-groups.openapi.yaml`; primera tarea: fusión y generación; nada generado se edita a mano; solo aditivo (regla 12), sin subir `MINIMUM_APP_VERSION` | PASS | PASS |
| VI. Separación en cliente y tokens | datos en `lib/api/random-groups-api.ts`, lógica en `lib/groups/` y `hooks/groups/`; pantalla y `ui/stepper.tsx` solo con tokens de `design-system` | PASS | PASS |
| VII. Accesible para todas las edades | FR-018/FR-019: texto ≥ 18 px, objetivos ≥ 48 px, AA en claro y oscuro, etiquetas y `accessibilityActions` en el selector, grupos distinguidos por título «Grupo N» y no por color, escalado al 200 % con desplazamiento vertical, sin animaciones propias; estados con `StateView` | PASS | PASS |
| VIII. Privacidad por diseño | solo nombre y apellidos, justificados en [data-model.md](./data-model.md); sin persistencia, sin caché (`no-store`), parámetros en el cuerpo y no en la URL, logs solo con `code` y `status`, test de log capturado; derechos de acceso, rectificación y supresión sin cambios (no hay datos nuevos) | PASS | PASS |
| IX. Higiene de código | sin comentarios; identificadores en inglés (`Draw`, `GroupCount`, `GroupingPolicy`); textos en `app/src/i18n/es/groups.ts`; errores como `code` estables | PASS | PASS |

Restricciones adicionales: stack conforme, sin dependencias nuevas, sin secretos, datos de prueba sintéticos.

Reglas de `AGENTS.md`: 11 (sin migraciones), 12 (contrato aditivo), 13 (no cambia ninguna columna: `apply-erasures.sql` y
`test-restore.sh` sin cambios).

Coherencia con `dominio.md`: reglas de negocio de grupos aleatorios en `.agents/context/dominio.md` § Reglas de negocio.

Desviaciones registradas (no son violaciones):

- `COMMUNITY_DEACTIVATED` se aplica también al administrador, a diferencia de `listMembers`, que lo exime: FR-015 no
  distingue roles y el reparto es una actividad, no un derecho de acceso a datos (R3).
- `422` en lugar de `400` para `groupCount` inválido: convención del proyecto (`ProblemDetailsHandler`) (R3).

**Resultado**: sin violaciones. No hace falta *Complexity Tracking*.

## Project Structure

### Documentation (this feature)

```text
specs/005-grupos-aleatorios/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── random-groups.openapi.yaml
│   └── community-roster-api.md
├── checklists/
│   └── requirements.md
└── tasks.md                # lo genera /speckit.tasks
```

### Source Code (repository root)

```text
api/
└── openapi.yaml                                  # se le fusiona contracts/random-groups.openapi.yaml (0.5.0)

backend/src/main/java/io/github/escumartin/neocatecumenal/
├── community/
│   ├── CommunityApi.java                         # nuevo: roster(UUID)
│   ├── CommunityRoster.java, RosterMember.java   # nuevos, solo nombre
│   └── application/service/CommunityApiService.java   # nuevo, readOnly, DirectoryOrder
└── groups/
    ├── package-info.java                         # allowedDependencies = {"identity", "community", "generated"}
    ├── domain/                                   # GroupCount, GroupMember, Group, Draw, Requester, RequesterRole,
    │                                             # GroupingPolicy, GroupsDomainException, GroupsFieldInvalid
    ├── application/
    │   ├── port/in/GenerateRandomGroups.java
    │   ├── port/out/CommunityRosters.java        # + Roster
    │   └── service/GenerateRandomGroupsService.java
    └── infrastructure/
        ├── in/rest/                              # RandomGroupsController, RequesterResolver, RandomGroupsMapper,
        │                                         # GroupsProblemHandler
        ├── out/community/CommunityRostersAdapter.java
        └── config/GroupsConfig.java              # SecureRandom como RandomGenerator, servicio

backend/src/test/java/io/github/escumartin/neocatecumenal/
├── groups/{domain,application,infrastructure}/
├── community/application/service/CommunityApiServiceIT.java
└── ArchitectureTest.java                         # + groups sin persistencia

app/src/
├── app/(app)/(tabs)/comunidad/grupos.tsx         # CREATE
├── app/(app)/(tabs)/comunidad/_layout.tsx        # MODIFY: Stack.Screen grupos
├── screens/directory/index.tsx                   # MODIFY: botón «Hacer grupos» (pasa communityId si el admin eligió)
├── screens/groups/{index,group-card}.tsx         # CREATE
├── components/ui/stepper.tsx                     # CREATE: − / +, 48 px, adjustable
├── hooks/groups/use-random-groups.tsx            # CREATE
├── lib/api/random-groups-api.ts                  # CREATE
├── lib/api/index.ts                              # MODIFY: exporta el cliente nuevo
├── lib/groups/{group-count,groups-text,share-availability}.ts   # CREATE
├── i18n/es/groups.ts                             # CREATE
└── i18n/es/navigation.ts                         # MODIFY: título de la pantalla
```

**Structure Decision**: web-service en `backend/` con un módulo Modulith nuevo (`groups`) y cliente Expo en `app/`.
Convención de `hexagonal-ddd`; `infrastructure/out/community` agrupa el adaptador hacia la raíz de `community`, como
`community/infrastructure/out/identity` en 003. `groups` no tiene `out/persistence`.

## Tabla de cambios

| Ruta | Acción | Motivo |
|---|---|---|
| `api/openapi.yaml` | MODIFY | fusión aditiva; 0.4.0 → 0.5.0 |
| `community/{CommunityApi,CommunityRoster,RosterMember}.java`, `community/application/service/CommunityApiService.java` | CREATE | R2; API raíz de lectura |
| `groups/**` | CREATE | módulo nuevo |
| `ArchitectureTest.java` | MODIFY | regla `groups` sin persistencia (R7) |
| `app/src/screens/directory/index.tsx`, `app/src/app/(app)/(tabs)/comunidad/_layout.tsx`, `app/src/lib/api/index.ts`, `app/src/i18n/es/navigation.ts` | MODIFY | acceso y registro de la pantalla |
| resto de `app/src/**` marcado CREATE | CREATE | pantalla, hook, `lib` y componente nuevos |

## Regla de fusión del contrato

El borrador `contracts/random-groups.openapi.yaml` se fusiona en `api/openapi.yaml` como primera tarea:

1. `servers`, `security` y `components.securitySchemes` se toman de `api/openapi.yaml`; las referencias
   `../../../api/openapi.yaml#/components/...` pasan a locales.
2. Se añaden la etiqueta `random-groups`, el path `/api/random-groups`, las respuestas `RandomGroupsCommunityNotFound` y
   `RandomGroupsConflict` y los esquemas `RandomGroupsRequest`, `RandomGroups`, `RandomGroup` y `RandomGroupMember`;
   ningún nombre choca con los existentes.
3. `x-merge` está vacío: no se reemplaza nada ni se añaden códigos de `Problem` o de validación. Se elimina en la fusión.
4. `info.version` 0.4.0 → 0.5.0. Tras fusionar: Redocly con `api/redocly.yaml`, `./mvnw -B generate-sources` y
   `npm run api:generate`.

## Decisiones principales

Detalle, alternativas y consecuencias en [research.md](./research.md).

1. **Sorteo en el backend**, no en el cliente: minimización (solo nombres), permisos y desactivación en servidor, un
   algoritmo único (R1).
2. **Módulo `groups`** sin persistencia, que lee de `community` por `CommunityApi.roster`; la regla de alcance es de
   `groups` y se aplica antes de leer (R2).
3. **`POST /api/random-groups`** → `200`; parámetros en el cuerpo; 401/403/404/409/422 con códigos existentes; comunidad
   sin hermanos → `200` con grupos vacíos (R3).
4. **`RandomGenerator` inyectado**: `SecureRandom` en producción, semilla fija en tests (R4).
5. **Fisher-Yates doble** (hermanos y números de grupo) con reparto por turnos: uniforme y equiprobable, también en qué
   grupos son los grandes (R5).
6. **SC-002 exhaustivo y SC-003 con semilla fija** en tests de dominio; una pasada con el generador de producción (R6).
7. **Efímero de verdad**: sin persistencia por diseño y por ArchUnit, `no-store`, logs con solo `code` y `status`,
   resultado solo en el estado de la pantalla (R7).
8. **Pantalla en la pila de Comunidad**, sin pestaña nueva (R8); respuestas viejas descartadas (R9).

## Criterios de éxito

| Criterio | Cómo se mide | Dónde |
|---|---|---|
| SC-001 (< 30 s) | ejecución manual cronometrada por una persona sin experiencia previa | [quickstart.md](./quickstart.md) § 3, paso 1 |
| SC-002, SC-003 | tests de dominio deterministas | quickstart § 2 |
| SC-004 | log capturado, `no-store`, ArchUnit, revisión manual de logs | quickstart § 2 y § 3, paso 7 |
| SC-005 | matriz de permisos con MockMvc | quickstart § 2 |
| SC-006 | prueba manual con fuente al máximo, 20 grupos y 80 hermanos | quickstart § 3, paso 4 |
| SC-007 | prueba manual con 10 personas, 9 de 10 | quickstart § 3, paso 8 |

## Pendientes fuera del ámbito de este plan

- Ninguno bloqueante. Lint del borrador con Redocly en la tarea de fusión (no hay Redocly instalado fuera de `npx`).

## Complexity Tracking

Sin violaciones de la constitución.
