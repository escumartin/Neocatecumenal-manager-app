# Quickstart: Grupos aleatorios

**Feature**: `005-grupos-aleatorios` | **Plan**: [plan.md](./plan.md) | **Contrato**:
[contracts/random-groups.openapi.yaml](./contracts/random-groups.openapi.yaml)

Guía de validación. No contiene implementación.

## 1. Requisitos

- Java 25 (`JAVA_HOME`), Docker o Rancher Desktop (con Rancher, `export TESTCONTAINERS_RYUK_DISABLED=true`), Node y las
  dependencias de `app/` instaladas.
- Contrato fusionado en `api/openapi.yaml` (0.5.0) y código regenerado:

```sh
npx @redocly/cli lint --config api/redocly.yaml api/openapi.yaml
cd backend && ./mvnw -B generate-sources
cd ../app && npm run api:generate
```

## 2. Validación automática

```sh
cd backend && ./mvnw -B verify
cd ../app && npm run lint && npm run typecheck && npm test && npx expo export -p web
```

| Escenario o criterio | Test esperado |
|---|---|
| US1-1, US1-2, FR-003, FR-004, SC-002 | dominio: bucle exhaustivo M 0..80 × N 2..20 sobre `Draw.of` |
| US1-3, FR-005, caso «un solo hermano» | dominio: M < N deja M grupos de 1 y N − M vacíos |
| US1-4, FR-006, SC-003 | dominio: N = 4, M = 12, 100 000 sorteos con semilla, cada celda ±3 % de 1/N; M = 3, N = 2, los 6 repartos equiprobables; M = 13, N = 4, grupo grande uniforme |
| FR-006 en producción | integración: una pasada de SC-003 con el `RandomGenerator` del contexto |
| FR-009 orden y homónimos | dominio: orden de roster conservado en cada grupo; dos homónimos aparecen ambos |
| US1-6, FR-002 | MockMvc: `groupCount` 1 y 21 → 422 `groupCount` `INVALID_FORMAT`; ausente → 422 `groupCount` `REQUIRED`; `2.5` y `"5"` → 422 `body` `INVALID_FORMAT`; ningún grupo en la respuesta |
| US1-7, FR-016 | MockMvc: comunidad sin hermanos → 200 con N grupos vacíos; cliente: estado `empty` con su mensaje |
| US4-1, US4-3, FR-012 | MockMvc: moderador y registrado reciben su comunidad; administrador con `communityId` recibe la pedida |
| US4-2, US5-4 | MockMvc: administrador sin `communityId` → 422 `REQUIRED`; cliente: pide elegir comunidad |
| US5-1 | MockMvc: sin sesión → 401 |
| US5-2, FR-013, SC-005 | MockMvc: registrado y moderador de A piden B existente y B inexistente → mismo 403, mismo cuerpo; el puerto de roster no se llama |
| US5-3, FR-014 | MockMvc: aviso pendiente → 403 `PRIVACY_NOTICE_PENDING`; contraseña inicial → 403 `PASSWORD_CHANGE_REQUIRED`; usuario borrado → 401 |
| US5-5, FR-015 | MockMvc: comunidad desactivada → 409 `COMMUNITY_DEACTIVATED` para registrado, moderador y administrador |
| Admin, comunidad inexistente | MockMvc: 404 `NOT_FOUND` |
| FR-007, FR-017, SC-004 | log capturado de toda la batería: sin nombres, sin `groupCount`, sin ids; cabecera `Cache-Control` con `no-store`; ArchUnit: `groups` sin `jakarta.persistence` ni `org.springframework.data`; `CommunityApi.roster` de solo lectura (Testcontainers) |
| FR-009 minimización | MockMvc: cada miembro solo tiene `givenName` y, si existe, `surnames` |
| Roster de `community` | Testcontainers: orden de directorio, comunidad desactivada con `active = false`, inexistente vacío |
| Módulos | `ModularityTest` y `ArchitectureTest` sin cambios en verde con `groups` |
| US2, FR-010, caso «Generar varias veces» | cliente: hook descarta respuestas que no son la última; el nuevo resultado sustituye al anterior |
| US3, FR-011 | cliente: `groups-text` con vacíos, sin apellidos y solo nombres; «Copiar» llama al portapapeles y confirma; «Compartir» oculto sin `Share` |
| US4-4, FR-008 | cliente: cambiar de comunidad, desmontar la pantalla o cerrar sesión deja el hook en `idle`, sin escrituras en almacenamiento |
| FR-018, FR-019 | cliente: etiquetas en selector y acciones, límites 2 y 20 con los botones deshabilitados y anunciados, valor inicial 2 |

## 3. Validación manual

Con el backend y la app en local (`docs/operacion.md` o el arranque local habitual) y datos sintéticos.

1. Como registrado de una comunidad con 23 hermanos: Comunidad → «Hacer grupos», 5 grupos, «Generar». Se ven 5 grupos
   de 5, 5, 5, 4 y 4, sin repetidos. Cronometrar desde abrir «Grupos» (SC-001: < 30 s).
2. «Volver a sortear»: reparto distinto, mismo número de grupos.
3. «Copiar» y pegar en un editor: solo «Grupo N» y nombres; «Compartir» abre el menú del sistema.
4. Pedir 20 grupos en una comunidad de 80 hermanos con la fuente del sistema al máximo: todo legible con
   desplazamiento vertical (SC-006).
5. Salir de la pantalla y volver: no hay resultado. Cerrar sesión y entrar: no hay resultado.
6. Como administrador: sin elegir comunidad se pide elegirla; elegir B, generar; cambiar a C: el resultado desaparece.
7. Revisar `docker logs` del borde y del backend tras los pasos anteriores: solo `POST /api/random-groups`; el borde registra método, ruta, estado, bytes y
   tiempo de la petición; ningún nombre, número de grupos ni id.
8. SC-007: 10 personas distintas (incluidas mayores) copian o comparten a la primera; aprobado con 9 de 10.
