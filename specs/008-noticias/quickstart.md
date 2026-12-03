# Quickstart: Noticias

**Feature**: `008-noticias` | **Plan**: [plan.md](./plan.md) | **Contrato**: [contracts/news.openapi.yaml](./contracts/news.openapi.yaml)

Guía de validación de extremo a extremo. Campos y reglas en [data-model.md](./data-model.md); decisiones en
[research.md](./research.md).

## 1. Requisitos

- Java 25 (`JAVA_HOME`), Docker (Rancher Desktop: `export TESTCONTAINERS_RYUK_DISABLED=true`), Node y `npm ci` en `app/`.
- Contrato fusionado en `api/openapi.yaml` (0.8.0) y código generado: `cd backend && ./mvnw -B generate-sources`,
  `cd app && npm run api:generate`.
- Datos sintéticos: comunidades A (n.º 1), B (n.º 2) y C (n.º 3, desactivada); un moderador de A
  y otro de B, un registrado de A, un administrador.

## 2. Pruebas automáticas (gates)

```bash
cd backend && ./mvnw -B verify
cd app && npm run lint && npm run typecheck && npm test && npx expo export -p web
for t in ../deploy/tests/test-restore.sh ../deploy/tests/test-update.sh; do bash "$t"; done
```

Cobertura mínima esperada:

| Requisito | Nivel | Qué se prueba |
|---|---|---|
| FR-003, US2-2 | dominio | título y cuerpo: vacío, solo espacios, 120/121 y 4000/4001 puntos de código tras `strip`, emojis, `\r\n`, control en título |
| FR-004, FR-008 | dominio | alta con `publishedAt = now`; edición conserva autor y fecha, fija `editedAt`, sube versión; versión distinta → conflicto; edición sin cambios no-op |
| FR-005, FR-006, FR-007, SC-003 | dominio + MockMvc | matriz de R5 completa: visitante `401`, registrado `403`, moderador de A sobre B y sobre parroquia `403`, administrador parroquia y comunidad; comunidad inexistente `422 COMMUNITY_NOT_FOUND`; desactivada `422 COMMUNITY_DEACTIVATED` |
| FR-001, US1-6 | MockMvc | `GET` sin sesión, con token caducado y con pasos pendientes → `200`; `POST`, `PUT`, `DELETE` sin sesión → `401` |
| FR-002, FR-015, US1-5 | Testcontainers | orden `published_at desc, id desc`; páginas de 20; `size` 21 → `422`; filtros parroquia, comunidad, comunidad inexistente (página vacía) y combinaciones inválidas |
| FR-008, caso límite | Testcontainers + MockMvc | dos ediciones con la misma versión → la segunda `409 CONCURRENT_MODIFICATION`; editar o borrar inexistente `404` |
| FR-011 | Testcontainers | purga borra la de hace 1 año y 1 s y conserva la de hace 1 año − 1 s (`Clock` fijo, `Europe/Madrid`, 29 de febrero); lectura y edición de una caducada no purgada → `404` |
| FR-011, caso límite | Testcontainers | borrar comunidad A (vacía) borra sus noticias y no las de B ni de la parroquia; alta concurrente con el borrado → noticia borrada o `422`, nunca huérfana |
| FR-011 | Testcontainers | borrar un usuario no cambia ninguna noticia |
| FR-010, SC-005 | MockMvc + log | ninguna respuesta tiene `userId`, `createdBy`, `editedBy` ni nombres de usuario; los logs no contienen título ni cuerpo |
| FR-012, SC-004 | cliente (Testing Library) | `<script>`, `**negrita**`, `[x](javascript:alert(1))` y `https://...` se muestran literales en lista y detalle |
| FR-013, FR-014 | cliente | portada con lista, vacía, error y botón «Iniciar sesión»; «Cargar más»; detalle con «Editada»; acciones solo con `canManage`; filtro solo del administrador; aviso de datos personales en el formulario |
| Principios I a III | arquitectura | `ArchitectureTest` y `ModularityTest` con el módulo `news` |
| Reglas 11 y 13 | despliegue | `test-update.sh` (backend 0.7.0 sobre `V14`; la versión anterior es la de `master` en el momento de la prueba, por `NEOCAT_PREVIOUS_RELEASE_REF:-master`); `test-restore.sh` con noticias en el `seed` |

## 3. Validación manual

1. Sin sesión, abrir la app (web e iOS o Android): se ve la portada con las noticias y «Iniciar sesión» en menos de 5 s
   en 4G con 200 noticias (SC-001). Sin noticias: mensaje de vacío y el botón.
2. Abrir una noticia: título, fecha y hora en `Europe/Madrid`, autor («Comunidad 1» o «Parroquia») y cuerpo con sus saltos de línea.
3. Iniciar sesión como moderador de A: pestaña «Noticias», «Nueva noticia», publicar en menos de 1 minuto (SC-002); sale
   la primera; editar el cuerpo → «Editada»; borrar con confirmación → desaparece.
4. Con dos sesiones del mismo moderador, editar la misma noticia: la segunda ve el aviso de que cambió y recarga.
5. Como administrador: publicar como «Parroquia», filtrar por autor, editar una de A y borrar una de B.
6. Accesibilidad: VoiceOver o TalkBack leen cada tarjeta como «título, autor, fecha»; fuente del sistema al 200 % sin
   cortes; objetivos de al menos 48 px; modo oscuro; movimiento reducido sin animaciones de carga.
7. Pestañas: el moderador y el administrador ven como mucho cinco; «Reservas» está en «Gestión» y abrir
   `/reservas` lleva a `/gestion/reservas`.

## 4. Despliegue

- Orden de despliegue, versión mínima y vuelta atrás: [docs/operacion.md § 9](../../docs/operacion.md) y [research.md R11 y R12](research.md).
