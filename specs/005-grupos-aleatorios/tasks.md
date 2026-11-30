# Tasks: Grupos aleatorios

**Input**: Design documents from `/specs/005-grupos-aleatorios/`

**Prerequisites**: plan.md, spec.md, research.md (R1-R9), data-model.md, contracts/random-groups.openapi.yaml, contracts/community-roster-api.md, quickstart.md, `.specify/memory/constitution.md`

**Tests**: obligatorios (constitución IV, regla 3 del proyecto): cada regla de negocio nace de un test que falla. Dentro de cada historia el orden es capa a capa: dominio, aplicación, adaptadores (MockMvc y Testcontainers), cliente; en cada capa el test va antes que su implementación y debe verse fallar. Los escenarios siguen quickstart.md § 2; cada FR-001 a FR-019 y SC-001 a SC-007 tiene al menos una tarea de test o de comprobación manual.

**Organization**: tareas agrupadas por historia de usuario (US1-US5). Cero comentarios en código y configuración. Sin migraciones, tablas, eventos ni dependencias nuevas; `groups` no tiene `infrastructure/out/persistence` (R7). `community` no importa `groups`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede ejecutar en paralelo (ficheros distintos, sin dependencias)
- **[Story]**: US1 a US5
- **Manual**: tarea que no puede cerrar el asistente en local (persona, dispositivo o lectura humana de logs); se deja sin marcar hasta hacerla
- Las citas `data-model.md Entidad.campo` indican el campo restringido que la tarea implementa o valida

## Path Conventions

- `B/` = `backend/src/main/java/io/github/escumartin/neocatecumenal/` (módulos `B/groups/` y `B/community/`)
- `BT/` = `backend/src/test/java/io/github/escumartin/neocatecumenal/` (`BT/groups/`, `BT/community/`)
- `A/` = `app/src/`
- Contrato: `api/openapi.yaml` (fuente de verdad; borrador en `specs/005-grupos-aleatorios/contracts/random-groups.openapi.yaml`)

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: contrato primero y esqueleto del módulo; sin cambios en `backend/pom.xml`

- [X] T001 Fusionar `specs/005-grupos-aleatorios/contracts/random-groups.openapi.yaml` en `api/openapi.yaml` según la regla de fusión de plan.md (aditiva: `servers`, `security` y `securitySchemes` de `api/openapi.yaml`; referencias `../../../api/openapi.yaml#/components/...` a locales; etiqueta `random-groups`, path `/api/random-groups`, respuestas `RandomGroupsCommunityNotFound` y `RandomGroupsConflict`, esquemas `RandomGroupsRequest`, `RandomGroups`, `RandomGroup` y `RandomGroupMember`; sin llevar `x-merge`; `info.version` 0.5.0), conservando el borrador de `contracts/` como referencia, y validar con Redocly (`npx --yes @redocly/cli@2.76.0 lint api/openapi.yaml --config api/redocly.yaml`); sin subir `MINIMUM_APP_VERSION` (regla 12)
- [X] T002 [P] Generar las interfaces del backend con `cd backend && ./mvnw -B generate-sources` (`RandomGroupsApi`, `RandomGroupsRequest`, `RandomGroups`, `RandomGroup`, `RandomGroupMember`), sin editar nada generado, y comprobar en `backend/target/generated-sources/openapi` que `RandomGroupsRequest.groupCount` lleva `@NotNull` (por `required: [groupCount]`) y que el parámetro del cuerpo en `RandomGroupsApi.drawRandomGroups` lleva `@Valid`; si falta alguno, se corrige el contrato de T001 y no el código generado, porque el `422 groupCount REQUIRED` depende de ello (el `ProblemDetailsHandler` traduce `NotNull` a `REQUIRED`)
- [X] T003 [P] Regenerar los tipos del cliente en `A/api/schema.d.ts` (`cd app && npm run api:generate` y `npm run api:check`)
- [X] T004 [P] Crear el esqueleto del módulo `groups` en `B/groups/` (`package-info.java` con `@ApplicationModule(allowedDependencies = {"identity", "community", "generated"})`; paquetes `domain`, `application/port/in`, `application/port/out`, `application/service`, `infrastructure/{in/rest,out/community,config}`; sin `out/persistence`)
- [X] T005 Comprobar, sin cambiar `BT/ModularityTest.java`, que `ApplicationModules.verify()` queda verde con el esqueleto: `groups` solo depende de `identity`, `community` y `generated`, y `community` no depende de `groups` (principio III)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: API raíz de lectura de `community`, reglas de alcance, manejador de errores y actor, y barrera ArchUnit de efimeridad. Bloquea todas las historias.

**CRITICAL**: ninguna historia empieza hasta cerrar esta fase.

### Tests (escribir primero, ver fallar)

- [X] T006 [P] Test Testcontainers de `CommunityApi.roster` en `BT/community/application/service/CommunityApiServiceIT.java`: hermanos en el orden de `DirectoryOrder` (apellidos y después nombre; sin apellidos, por nombre), comunidad desactivada con `active = false` y sus hermanos, comunidad inexistente `Optional.empty`, homónimos conservados como dos filas, hermano sin apellidos con `surnames` vacío, hermanos sin usuario incluidos, usuarios sin hermano ausentes, método `@Transactional(readOnly = true)` sin escrituras, y `RosterMember` con solo `givenName` y `surnames` (FR-003, FR-009; data-model.md `GroupMember.givenName`, `GroupMember.surnames`)
- [X] T007 [P] Tests de `GroupingPolicy` y `Requester` en `BT/groups/domain/GroupingPolicyTest.java`: administrador sin comunidad `GroupsFieldInvalid("communityId", "REQUIRED")`; administrador con comunidad pedida la usa; registrado y moderador sin comunidad usan la suya; con la suya explícita también; con otra `GroupsDomainException("FORBIDDEN")`, sin diferencia entre comunidad existente o no (FR-012, FR-013; data-model.md `Requester.role`, `Requester.communityId`)
- [X] T008 [P] Tests del manejador de errores y del actor de `groups` en `BT/groups/infrastructure/GroupsProblemHandlerTest.java` y `BT/groups/infrastructure/RequesterResolverTest.java`: `FORBIDDEN` a `403`, `NOT_FOUND` a `404`, `COMMUNITY_DEACTIVATED` a `409`, `GroupsFieldInvalid` a `422 VALIDATION_FAILED` con `errors` de un campo y un código, sin manejadores genéricos que pisen los de `identity`; el log capturado solo lleva `code` y `status`, sin nombres, `groupCount` ni ids; el actor copia rol y `communityId` de `IdentityApi.currentUser()` y sin usuario responde `401` (FR-014, FR-017)
- [X] T009 [P] Regla ArchUnit en `BT/ArchitectureTest.java`: las clases de `groups` no dependen de `jakarta.persistence` ni de `org.springframework.data`, y `groups.domain` sin Spring ni Jackson (FR-007, SC-004; R7)

### Implementation

- [X] T010 `CommunityApi` (`roster(UUID)`), `CommunityRoster(boolean active, List<RosterMember> members)` y `RosterMember(String givenName, Optional<String> surnames)` en la raíz `B/community/`, e implementación `B/community/application/service/CommunityApiService.java` con `@Transactional(readOnly = true)` y `DirectoryOrder`, sin control de actor, sin ids ni contacto (contracts/community-roster-api.md; data-model.md `GroupMember.givenName`, `GroupMember.surnames`)
- [X] T011 [P] Dominio de alcance en `B/groups/domain/`: `GroupMember`, `RequesterRole`, `Requester`, `GroupsDomainException`, `GroupsFieldInvalid` y `GroupingPolicy` con las reglas de T007, mensajes sin datos personales (data-model.md `GroupMember.givenName`, `GroupMember.surnames`, `Requester.role`, `Requester.communityId`)
- [X] T012 [P] Puerto de salida `CommunityRosters` con `Roster(boolean active, List<GroupMember> members)` en `B/groups/application/port/out/` y `B/groups/infrastructure/out/community/CommunityRostersAdapter.java` sobre `CommunityApi.roster`, que traduce `RosterMember` a `GroupMember` (depende de T010 y de `GroupMember` de T011)
- [X] T013 [P] `B/groups/infrastructure/in/rest/GroupsProblemHandler.java` (`@RestControllerAdvice(basePackages = "io.github.escumartin.neocatecumenal.groups")`, `@Order(Ordered.HIGHEST_PRECEDENCE)`, logs solo con `code` y `status`) y `RequesterResolver.java` sobre `IdentityApi.currentUser()`, siguiendo `CommunityProblemHandler` y `ActorResolver` de `community`

**Checkpoint**: `./mvnw -B verify` en verde; `CommunityApi.roster` consultable; `ModularityTest` y `ArchitectureTest` con `groups`.

---

## Phase 3: User Story 1 - Generar grupos aleatorios de mi comunidad (Priority: P1) 🎯 MVP

**Goal**: un registrado indica de 2 a 20 grupos y ve el reparto aleatorio y uniforme de los hermanos de su comunidad.

**Independent Test**: comunidad de 23 hermanos, 5 grupos: salen grupos de 5, 5, 5, 4 y 4, cada hermano en uno solo y ninguno falta (quickstart § 3, paso 1).

### Tests de dominio

- [X] T014 [P] [US1] Tests de `GroupCount` en `BT/groups/domain/GroupCountTest.java`: 2 y 20 válidos; 1, 21, 0 y negativos `GroupsFieldInvalid("groupCount", "INVALID_FORMAT")`; `MIN` y `MAX` como única fuente del rango (FR-002; data-model.md `GroupCount.value`)
- [X] T015 [P] [US1] Tests exhaustivos de `Draw.of` en `BT/groups/domain/DrawTest.java` con semilla fija (`RandomGeneratorFactory.of("L64X128MixRandom")`): bucle M 0..80 × N 2..20 (1539 casos) con N grupos numerados 1..N, multiconjunto igual al del roster (cobertura y unicidad, homónimos incluidos), max − min ≤ 1, M < N con exactamente M grupos de 1 y N − M vacíos; hermanos de cada grupo en el orden del roster; el generador solo se pasa por argumento (FR-003, FR-004, FR-005, FR-009; SC-002; data-model.md `Group.number`, `GroupMember.givenName`, `GroupMember.surnames`)
- [X] T016 [P] [US1] Tests de distribución de `Draw.of` en `BT/groups/domain/DrawDistributionTest.java` con semilla fija: N = 4, M = 12, 100 000 sorteos, matriz 12 × 4 con cada celda a ±3 % relativo de 25 000; M = 3, N = 2, los 6 repartos etiquetados con 60 000 sorteos a ±3 % de 10 000 cada uno; M = 13, N = 4, cada número de grupo es el de 4 hermanos con frecuencia 1/4 ± 3 % (FR-006; SC-003; R6)

### Implementación de dominio

- [X] T017 [US1] `GroupCount`, `Group` y `Draw` (factoría `Draw.of(roster, count, random)`: Fisher-Yates de los hermanos y de los números de grupo, reparto por turnos, orden por índice de roster dentro de cada grupo) en `B/groups/domain/`, sin Spring, JPA ni Jackson (data-model.md `GroupCount.value`, `GroupMember.givenName`, `GroupMember.surnames`, `Group.number`, `Draw.groups`)

### Tests de aplicación

- [X] T018 [P] [US1] Tests de `GenerateRandomGroupsService` con roster falso en `BT/groups/application/GenerateRandomGroupsServiceTest.java`: usa la comunidad que resuelve `GroupingPolicy`, roster vacío da N grupos vacíos sin error, comunidad inexistente `NOT_FOUND`, comunidad desactivada `COMMUNITY_DEACTIVATED` para registrado, moderador y administrador, y con `FORBIDDEN` el puerto de roster no se llama (FR-001, FR-003, FR-013, FR-015, FR-016)

### Implementación de aplicación

- [X] T019 [US1] Puerto de entrada `GenerateRandomGroups` (`Draw generate(Requester, Optional<UUID>, GroupCount)`) y `GenerateRandomGroupsService(CommunityRosters, RandomGenerator)` sin `@Transactional` propio, en `B/groups/application/` (data-model.md `GroupCount.value`)

### Tests de adaptadores

- [X] T020 [P] [US1] Tests MockMvc con la cadena de seguridad real en `BT/groups/infrastructure/RandomGroupsControllerTest.java`: `POST /api/random-groups` de un registrado `200` con N grupos y la cabecera `Cache-Control` con `no-store`; `groupCount` 1 y 21 `422` con `groupCount` `INVALID_FORMAT`; ausente `422` con `groupCount` `REQUIRED` (depende del `@NotNull` del DTO y del `@Valid` del controlador); `2.5` y `"5"` `422` con `body` `INVALID_FORMAT`; ningún grupo en las respuestas de error; comunidad sin hermanos `200` con N grupos vacíos; cada miembro con solo `givenName` y, si existe, `surnames`; dos llamadas seguidas devuelven cada una un reparto válido completo (FR-002, FR-003, FR-009, FR-016, FR-017; data-model.md `GroupCount.value`, `GroupMember.givenName`, `GroupMember.surnames`)
- [X] T021 [P] [US1] Tests con el cableado real en `BT/groups/infrastructure/RandomGroupsWiringIT.java` y de logs en `BT/groups/infrastructure/NoPersonalDataInLogsIT.java`: una pasada de SC-003 con el `RandomGenerator` de producción del contexto (sin semilla); el log capturado de toda la batería de `RandomGroupsControllerTest` sin nombres, sin `groupCount` y sin ids de usuario o comunidad; y `BT/groups/infrastructure/RandomGroupsPerformanceIT.java`: 80 hermanos y 20 grupos en menos de 200 ms p95 extremo a extremo en servidor (FR-006, FR-007, FR-017; SC-003, SC-004; rendimiento del plan)

### Implementación de adaptadores

- [X] T022 [US1] `RandomGroupsController` implementando `drawRandomGroups` de `RandomGroupsApi` con `@Valid` en el cuerpo (si la interfaz generada ya lo lleva, comprobado en T002, se mantiene en la firma del `@Override`), `RandomGroupsMapper` de `Draw` a `RandomGroups` y cabecera `Cache-Control: no-store`, en `B/groups/infrastructure/in/rest/`; y `B/groups/infrastructure/config/GroupsConfig.java` con el `RandomGenerator` (`new SecureRandom()`, con calificador propio del módulo) y el bean del servicio; sin `log.*` en el camino feliz (data-model.md `GroupCount.value`, `GroupMember.givenName`, `GroupMember.surnames`, `Group.number`)

### Cliente

- [X] T023 [P] [US1] Tests del cliente en `A/lib/groups/__tests__/group-count.test.ts`, `A/components/ui/__tests__/stepper.test.tsx`, `A/hooks/groups/__tests__/use-random-groups.test.tsx` y `A/screens/groups/__tests__/GroupsScreen.test.tsx`: contador inicial 2 con `increment` y `decrement` saturados en 2 y 20; `Stepper` con botones − y + de 48 px, etiquetas, `accessibilityActions`, botones deshabilitados y anunciados en los límites; el hook pasa de `idle` a `loading` y a `ready` o `empty` (todos los grupos vacíos, con el mensaje de FR-016) y a `error` sin datos personales; la pantalla muestra «Grupo N» por tarjeta con los nombres y los vacíos indicados como tales sin depender del color, y se recorre con desplazamiento vertical; el hook y la pantalla no escriben en `SecureStore`, almacenamiento web ni parámetros de ruta (FR-002, FR-016, FR-018, FR-019; data-model.md `GroupCount.value`, `GroupCountState`)
- [X] T024 [US1] `A/lib/api/random-groups-api.ts` (resultado `ok` o fallo con `status`, `code` y `fieldErrors`) y su export en `A/lib/api/index.ts`, `A/lib/groups/group-count.ts`, `A/components/ui/stepper.tsx`, `A/hooks/groups/use-random-groups.tsx` (estado solo en `useState`), `A/screens/groups/{index,group-card}.tsx`, ruta `A/app/(app)/(tabs)/comunidad/grupos.tsx` y `Stack.Screen` en `A/app/(app)/(tabs)/comunidad/_layout.tsx`, textos en `A/i18n/es/groups.ts` y título en `A/i18n/es/navigation.ts`, botón «Hacer grupos» en `A/screens/directory/index.tsx` (estado `ready`), solo con tokens de `design-system`, texto ≥ 18 px, sin animaciones propias y sin almacenamiento, parámetros de ruta ni cachés globales para el resultado (data-model.md `GroupCount.value`, `Group.number`, `GroupCountState`)

**Checkpoint**: US1 funcional; SC-001 (< 30 s) y SC-002 y SC-003 comprobables.

---

## Phase 4: User Story 5 - Acceso restringido a la propia comunidad (Priority: P1)

**Goal**: solo quien tiene sesión y pertenece a la comunidad (o el administrador sobre la que elige) genera sus grupos; las sesiones restringidas, caducadas y las comunidades desactivadas se deniegan sin filtrar datos.

**Independent Test**: un registrado de A pide B y recibe el mismo `403` exista B o no; un visitante recibe `401` y es llevado a iniciar sesión.

### Tests de adaptadores

- [X] T025 [P] [US5] Tests MockMvc de aislamiento con la cadena de seguridad real en `BT/groups/infrastructure/RandomGroupsAccessIT.java`: sin sesión `401`; usuario borrado `401`; aviso pendiente `403 PRIVACY_NOTICE_PENDING`; contraseña inicial `403 PASSWORD_CHANGE_REQUIRED`; registrado y moderador de A piden B existente y B inexistente con el mismo `403 FORBIDDEN` y el mismo cuerpo, y el puerto de roster no se llama; comunidad desactivada `409 COMMUNITY_DEACTIVATED` para registrado, moderador y administrador; administrador con comunidad inexistente `404 NOT_FOUND`; 0 hermanos de otra comunidad en ninguna respuesta (FR-001, FR-013, FR-014, FR-015; SC-005)

### Cliente

- [X] T026 [P] [US5] Tests de componente y de hook en `A/hooks/groups/__tests__/use-random-groups-access.test.tsx` y `A/screens/groups/__tests__/GroupsAccess.test.tsx`: `401` lleva a iniciar sesión sin datos; `403` de paso pendiente lleva a completar el aviso o la contraseña; `409 COMMUNITY_DEACTIVATED` muestra el mensaje de comunidad desactivada y ningún grupo; `403 FORBIDDEN` muestra el estado `forbidden`; visitante sin acceso a la ruta (FR-014, FR-015, FR-018)
- [X] T027 [US5] Estados `deactivated` y `forbidden` y la gestión de `401` y de los `403` de pasos pendientes en `A/hooks/groups/use-random-groups.tsx` y `A/screens/groups/index.tsx`, con `StateView` y los textos en `A/i18n/es/groups.ts`, reutilizando el flujo de sesión de 002

**Checkpoint**: US5 funcional; SC-005 verificado por la matriz de T025.

---

## Phase 5: User Story 2 - Volver a sortear (Priority: P2)

**Goal**: repetir el sorteo con el mismo número, o cambiarlo, sustituyendo el reparto anterior sin poder recuperarlo.

**Independent Test**: generar 4 grupos y pulsar «Volver a sortear»: se muestra un reparto nuevo completo y válido que sustituye al anterior.

### Cliente

- [X] T028 [P] [US2] Tests en `A/hooks/groups/__tests__/use-random-groups-redraw.test.tsx` y `A/screens/groups/__tests__/GroupsRedraw.test.tsx`: «Volver a sortear» repite con el mismo número y sustituye el resultado; cambiar el número y generar sustituye; el hook numera las peticiones y descarta respuestas que no sean la última (varias pulsaciones seguidas); ante un error de red se borra el resultado anterior y se muestra el mensaje sin datos personales; no hay forma de volver al reparto anterior (FR-010; R9)
- [X] T029 [US2] Acción «Volver a sortear», numeración de peticiones y descarte de respuestas tardías en `A/hooks/groups/use-random-groups.tsx` y `A/screens/groups/index.tsx`, con objetivos táctiles ≥ 48 px y etiquetas, y textos en `A/i18n/es/groups.ts`

**Checkpoint**: US2 funcional; backend sin cambios (cada llamada es independiente por T020).

---

## Phase 6: User Story 3 - Copiar o compartir el resultado (Priority: P2)

**Goal**: copiar el reparto como texto o compartirlo con el menú del dispositivo, solo con números de grupo y nombres.

**Independent Test**: generar 3 grupos, copiar, pegar en un editor: están los 3 grupos con todos sus nombres y nada más.

### Cliente

- [X] T030 [P] [US3] Tests en `A/lib/groups/__tests__/groups-text.test.ts`, `A/lib/groups/__tests__/share-availability.test.ts` y `A/screens/groups/__tests__/GroupsShare.test.tsx`: un bloque por grupo con «Grupo N» y un nombre por línea («Nombre Apellidos» o solo nombre sin apellidos), vacíos con «(vacío)», homónimos ambos, sin datos de contacto ni ids; «Copiar» llama al portapapeles de `expo-clipboard` y confirma con un mensaje; «Compartir» abre `Share` con el mismo texto y no se muestra si la plataforma no lo ofrece, dejando «Copiar» disponible (FR-011; data-model.md `GroupMember.givenName`, `GroupMember.surnames`)
- [X] T031 [US3] `A/lib/groups/groups-text.ts`, `A/lib/groups/share-availability.ts` y las acciones «Copiar» y «Compartir» con mensaje de confirmación en `A/screens/groups/index.tsx`, textos en `A/i18n/es/groups.ts`, con objetivos ≥ 48 px y etiquetas (data-model.md `GroupMember.givenName`, `GroupMember.surnames`)

**Checkpoint**: US3 funcional; SC-007 se mide en la prueba manual (T036).

---

## Phase 7: User Story 4 - Moderador y administrador generan grupos (Priority: P3)

**Goal**: el moderador genera los grupos de su comunidad; el administrador elige comunidad y genera los de esa.

**Independent Test**: un moderador de A ve solo hermanos de A; un administrador elige B y genera con los de B; al cambiar a C el resultado desaparece.

### Tests de adaptadores

- [X] T032 [P] [US4] Tests MockMvc en `BT/groups/infrastructure/RandomGroupsRolesIT.java`: moderador sin `communityId` recibe su comunidad y con la suya explícita también; administrador con `communityId` recibe los hermanos de la pedida (cualquier comunidad activa); administrador sin `communityId` `422` con `communityId` `REQUIRED`; ningún dato de otra comunidad en la respuesta del moderador (FR-012, FR-013; data-model.md `Requester.role`, `Requester.communityId`)

### Cliente

- [X] T033 [P] [US4] Tests en `A/screens/groups/__tests__/GroupsAdmin.test.tsx` y `A/hooks/groups/__tests__/use-random-groups-community.test.tsx`: el administrador ve `CommunityPicker` y, sin comunidad elegida, se le pide elegir una antes de generar; con `communityId` por parámetro desde el directorio la preselecciona; la petición lleva `communityId` solo para el administrador; cambiar de comunidad, desmontar la pantalla y cerrar sesión dejan el hook en `idle` y descartan el resultado; moderador y registrado no ven el selector (FR-008, FR-012; US4-4)
- [X] T034 [US4] `CommunityPicker` y la petición con `communityId` para el administrador en `A/screens/groups/index.tsx`, `A/hooks/groups/use-random-groups.tsx` y `A/lib/api/random-groups-api.ts`; el botón «Hacer grupos» de `A/screens/directory/index.tsx` pasa `communityId` si el administrador eligió una; textos en `A/i18n/es/groups.ts`

**Checkpoint**: US4 funcional; las cinco historias completas.

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: documentación, accesibilidad manual, prueba manual y gates.

- [X] T035 Revisar `.agents/context/dominio.md` y actualizar solo lo que haya cambiado respecto de «Grupos aleatorios» (contexto `groups` implementado, lectura por `CommunityApi.roster`, efímero), sin duplicar lo de la spec
- [ ] T036 **Manual**: ejecutar quickstart.md § 3 con 80 hermanos sintéticos y cronometrar a una persona que no conoce la pantalla: SC-001 (paso 1, < 30 s), SC-006 (paso 4, 20 grupos y 80 hermanos con la fuente del sistema al máximo, sin texto cortado), paso 5 (salir y volver, cerrar sesión y entrar: no hay resultado), paso 6 (administrador) y SC-007 (paso 8, 9 de 10 personas, incluidas mayores, copian o comparten a la primera), anotando tiempo y si necesitó ayuda
- [ ] T037 **Manual**: revisión de accesibilidad (FR-018, principio VII) en la pantalla de grupos: VoiceOver y TalkBack con etiquetas en el selector y en cada acción, fuente al 200 % sin cortes, movimiento reducido, contraste AA en claro y oscuro, objetivos ≥ 48 px, texto ≥ 18 px y grupos distinguibles sin color
- [ ] T038 **Manual**: revisar con `docker logs` del borde y del backend, tras T036, que solo consta `POST /api/random-groups` con estado, tamaño y duración, sin nombres, número de grupos ni ids (FR-007, FR-017, SC-004; quickstart § 3, paso 7); y repasar uno a uno FR-001 a FR-019 y SC-001 a SC-007, diciendo cuáles se cumplen y cuáles no
- [ ] T039 Gates finales: `npx --yes @redocly/cli@2.76.0 lint api/openapi.yaml --config api/redocly.yaml`, `cd backend && ./mvnw -B verify` (con `TESTCONTAINERS_RYUK_DISABLED=true` si hace falta; incluye `ArchitectureTest` y `ModularityTest`), `cd app && npm run lint && npm run typecheck && npm test && npx expo export -p web` y `npm run api:check`; reglas 11 y 13 sin cambios (sin migraciones; `apply-erasures.sql` y `test-restore.sh` intactos)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: sin dependencias; la fusión del contrato va primero. T002 y T003 dependen de T001; T005 de T004.
- **Foundational (Phase 2)**: depende de Setup y bloquea todas las historias. T010 y T011 antes de T012.
- **User Stories (Phase 3+)**: dependen de Foundational. Orden de entrega: US1 y US5 (P1), US2 y US3 (P2), US4 (P3).
- **Polish (Phase 8)**: depende de las historias deseadas; T036 a T038 son manuales y no se cierran en local.

### User Story Dependencies

- **US1**: solo Foundational.
- **US5**: US1 (controlador y pantalla donde se comprueban las denegaciones).
- **US2**: US1 (hook y pantalla).
- **US3**: US1 (resultado en pantalla).
- **US4**: US1 y US5 (política de alcance y manejo de estados en el cliente).

### Within Each User Story

- Capa a capa: dominio, aplicación, adaptadores, cliente; en cada capa el test va antes que la implementación y se ve fallar.
- Contrato fusionado y generado (T001 a T003) antes del backend y del cliente; nada generado se edita a mano.

### Parallel Opportunities

- En Setup, T002, T003 y T004.
- En Foundational, T006 a T009 (ficheros distintos) y T011, T012 y T013.
- En US1, T014 a T016 (dominio) y T020 y T021; backend y cliente una vez fijado el contrato.
- US2 y US3 en paralelo tras US1 (tocan el mismo `index.tsx`: se coordinan o se hacen en serie).

---

## Parallel Example: User Story 1

```bash
Task: "Tests de GroupCount en BT/groups/domain/GroupCountTest.java"
Task: "Tests exhaustivos de Draw.of en BT/groups/domain/DrawTest.java"
Task: "Tests de distribución de Draw.of en BT/groups/domain/DrawDistributionTest.java"

Task: "Tests MockMvc en BT/groups/infrastructure/RandomGroupsControllerTest.java"
Task: "Tests del cliente en A/hooks/groups/__tests__/use-random-groups.test.tsx"
```

---

## Implementation Strategy

### MVP First (US1 + US5)

1. Phase 1 Setup y Phase 2 Foundational.
2. Phase 3 US1 (generar) y Phase 4 US5 (acceso): ambas P1; juntas dan un sorteo útil y seguro para el registrado.
3. **STOP y validar**: quickstart § 2 y § 3 pasos 1 y 5, `./mvnw -B verify`.

### Incremental Delivery

1. Setup + Foundational (API de roster, alcance, errores, ArchUnit).
2. US1 y US5: MVP.
3. US2: volver a sortear.
4. US3: copiar y compartir.
5. US4: moderador y administrador.
6. Polish: docs, pruebas manuales y gates.

### Parallel Team Strategy

1. Un equipo cierra Setup + Foundational.
2. Con US1 cerrada: US5 en paralelo con US2 y US3 en backend y cliente separados; US4 al final.

---

## Notes

- [P] = ficheros distintos, sin dependencias.
- [Story] enlaza la tarea con su historia.
- Verificar que cada test falla antes de implementar.
- Cada historia es entregable por separado salvo las dependencias indicadas.
- Nada generado se edita a mano; `backend/pom.xml` no cambia.
- Sin comentarios en código ni configuración; textos de interfaz en `A/i18n/es`; ni datos reales ni secretos en el repo.
