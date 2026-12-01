# Research: Grupos aleatorios con matrimonios, mezcla e historial

**Feature**: `006-grupos-matrimonios-historial` | **Plan**: [plan.md](./plan.md)

Fuentes: `spec.md`, `.specify/memory/constitution.md`, `AGENTS.md` (reglas 11, 12 y 13), `.agents/context/dominio.md`
(§ Bounded contexts y Reglas), `specs/005-grupos-aleatorios/{plan,data-model,research}.md`, `api/openapi.yaml`
(`/api/random-groups`, `/api/members/**`, `Member`, `MemberDataExport`, `Problem`, `ValidationProblem`), backend
(`groups/**`, `community/{CommunityApi,CommunityRoster,RosterMember}`, `community/domain/Member`,
`DeleteMemberService`, `TransferMemberService`, `ExportMemberDataService`, `CommunityHistoryAdapter`,
`identity.UserDeleted` y sus oyentes, `ErasurePurgeJob`, migraciones `V1`–`V8`), `deploy/sql/apply-erasures.sql`,
`deploy/tests/test-restore.sh`, `deploy/compose.yaml` (PostgreSQL 18) y `app/src` (`screens/groups`,
`gestion/hermanos/*`, `i18n/es/members.ts`, `components/ui/switch-row.tsx`).

No quedan `NEEDS CLARIFICATION`.

## R1. Dónde vive el matrimonio

**Contexto**: FR-001 a FR-005. El vínculo es un dato del hermano, lo gestionan los mismos roles que gestionan hermanos
y se deshace al borrar o trasladar, operaciones que ya son de `community`. `groups` solo lo lee.

**Opciones**:

| Opción | Pros | Contras |
|---|---|---|
| A. Columna `spouse_id` en `community_member` (par simétrico) | FK a `community_member(id)` con `on delete set null` (PostgreSQL deshace el vínculo del otro al borrar, también en la restauración); `unique (spouse_id)` garantiza uno por hermano; `check (spouse_id <> id)`; el agregado `Member` ya está cargado en cada caso de uso; una sola tabla que revisar en la regla 13 | la simetría (A→B y B→A) no la garantiza la base: invariante de aplicación, dos filas en la misma transacción |
| B. Tabla `community_marriage(id, first_member_id, second_member_id)` | un registro por vínculo, simetría por construcción | «un matrimonio por hermano» necesita que un id no aparezca en ninguna de las dos columnas de otra fila: exclusión o disparador; otra tabla en la restauración; otro agregado |
| C. Vínculo en `groups` | `community` no cambia | `groups` tendría que gestionar hermanos (permisos, desactivada, borrado, traslado), duplicando reglas de `community`; el vínculo se muestra en la ficha de gestión, que es de `community` |

**Decisión**: A. Es el dato mínimo (FR-003), la base cubre unicidad, autovínculo y borrado, y la simetría se protege en
un único servicio de dominio (`Marriage`) que bloquea a los dos hermanos en orden de id, como `MemberLocks`.

No se usa FK compuesta `(spouse_id, community_id)`: haría fallar al backend anterior (regla 11) al trasladar a un
casado, porque no conoce la columna. La misma comunidad se comprueba en dominio y la lectura solo reconoce un matrimonio
si es recíproco y de la misma comunidad (lectura defensiva frente a datos escritos por el backend anterior).

**Consecuencias**: `Member` gana `Optional<MemberId> spouse`; `transferTo` y el borrado deshacen el vínculo en el
mismo agregado y en el del cónyuge. Limpieza de restos de la vuelta atrás en `community`, en escritura: al registrar o
deshacer un matrimonio, en la misma transacción se pone a `null` todo `spouse_id` que apunte a cualquiera de los
implicados antes de escribir el nuevo vínculo (así no choca con `uk_community_member_spouse`); además, cualquier
guardado de un hermano persiste el cónyuge ya validado al leer. En `groups`, la limpieza es de su tarea horaria (R5). Queda como posible endurecimiento, en un despliegue posterior a este, la FK compuesta.

## R2. Cómo llega el matrimonio a `groups`

**Opciones**: A. `RosterMember` gana `id` y `spouseId`; B. método nuevo `CommunityApi.marriages(communityId)`.

**Decisión**: A. Una lectura transaccional da hermanos y vínculos coherentes entre sí; `groups` necesita además el id
de cada hermano para el historial. El roster sigue sin contacto, consentimiento ni usuario.

**Consecuencias**: cambia el constructor de `RosterMember` (API Java interna del repo, sin compatibilidad externa).
`CommunityApi` gana `Optional<UUID> communityOfMember(UUID)` para autorizar la copia de datos del historial (R9).

## R3. Persistencia del historial

**Contexto**: FR-014, FR-016, FR-019, FR-020 y FR-022. Solo `groups` lee y escribe el historial.

**Opciones**:

| Opción | Pros | Contras |
|---|---|---|
| A. Tablas propias `groups_used_draw` y `groups_used_draw_member(used_draw_id, member_id, group_number)`, sin FK a `community_member` | módulo dueño de sus datos (III, «no compartir tablas»); quitar a un hermano es un `delete` por `member_id`; ningún nombre copiado | el borrado de un hermano debe llegar a `groups` por evento y la restauración debe borrar estas filas a mano |
| B. Igual que A con FK `member_id → community_member(id) on delete cascade` | la cascada cubre borrado y restauración | acopla el esquema de dos módulos; en la restauración, la rama «anonimizado, sigue referenciado» no borra y la cascada no salta; el traslado no borra al hermano y la cascada no ayuda |
| C. Guardar el reparto como JSON con nombres | una fila por reparto | duplica nombres (rectificar no se propaga), borrar a un hermano exige reescribir JSON, peor en la restauración |

**Decisión**: A. Solo ids de hermano y número de grupo; los nombres se resuelven al leer contra el roster actual, así
la rectificación de nombre se propaga y un id que ya no está en la comunidad no se muestra nunca. Migración Flyway
aditiva `V10__groups_used_draw.sql`.

**Consecuencias**: `groups` gana `infrastructure/out/persistence` (en la 005 lo prohibía una regla ArchUnit, que se
retira). Un reparto que queda con menos de 2 integrantes se borra (no aporta parejas; minimización).

## R4. Cómo se entera `groups` del borrado y del traslado

**Opciones**:

| Opción | Pros | Contras |
|---|---|---|
| A. Eventos `MemberDeleted` y `MemberTransferred` en la raíz de `community`, consumidos con `@EventListener` síncrono en la misma transacción | borrado atómico (FR-022): o se borra todo o nada; mismo patrón que `identity.UserDeleted`; `community` no depende de `groups` | si `groups` falla, falla el borrado del hermano |
| B. `@ApplicationModuleListener` (asíncrono tras el commit) | desacoplado, recomendado por Modulith | sin registro de publicaciones en el proyecto: un fallo pierde el evento y deja rastro (FR-022); añadirlo crea la tabla `event_publication` con ids de hermano |
| C. Consulta: `groups` filtra al leer los ids que ya no están en el roster | sin eventos | el rastro sigue en la base (FR-022 y SC-006 fallan) |

**Decisión**: A, más C como red de seguridad: las lecturas ignoran ids fuera del roster y la tarea horaria de R5 los
borra. Cubre filas escritas por el backend anterior tras una vuelta atrás (regla 11).

## R5. Ciclos, coste y purga

**Ciclos (FR-016)**: `CompanionHistory.replay(draws, roster)` recorre los repartos retenidos por `(marked_at, id)`.
Para cada hermano actual acumula compañeros actuales distintos de su cónyuge actual; cuando contienen a todos los
hermanos actuales menos él y su cónyuge, el ciclo se reinicia tras ese reparto. Los ids fuera del roster se ignoran,
así que borrar o trasladar al único que faltaba completa el ciclo.

**Coste (FR-017)**: `DrawCost(repeats, recency)` comparable lexicográficamente. Se precalculan dos matrices por pareja
de hermanos actuales no cónyuges: `repeated[i][j]` (coincidieron en un reparto del ciclo vigente de `i` o de `j`;
cuenta 1 por cada vez que vuelven a estar juntos en el candidato) y `lastPosition[i][j]` (posición 1..R de su
coincidencia retenida más reciente, 0 si nunca). El coste de un candidato es la suma sobre las parejas juntas.

**Responsabilidad única**: `HistoryRetention` decide qué se borra (tope y < 2 integrantes); `CompanionHistory` solo
reproduce ciclos y pesos. No se purga por ciclo: con 5 hermanos y 2 grupos, repartos {ABC|DE}, {ADE|BC}, {BDE|AC},
{CDE|AB}, purgar los dos primeros por ciclo completado hacía repetida la pareja D-E, que sin purga no lo es.

**Conciliación (vuelta atrás, R4)**: la tarea horaria primero quita de cada reparto a los integrantes que ya no están
en el roster actual de su comunidad (`UsedDrawRepository.removeMembersNotIn`), después borra los repartos con menos de
2 integrantes y por último aplica la purga.

**Purga (FR-020)**: se conservan como mucho los 60 repartos más recientes de la comunidad y se borran los que tienen
menos de 2 integrantes actuales. Con un tope de al menos 1, el más reciente nunca se purga, así que el desempate por
recencia (FR-017 b) sigue evitando repetir justo el último reparto. Se purga en la transacción de cada escritura del historial (marcar, borrar
un reparto, hermano borrado o trasladado) y en una tarea programada cada hora. Registrar o deshacer un matrimonio no
escribe en `groups`: no cambia qué es purgable salvo por el tope, así que no hay retraso por ello. La tarea horaria
concilia cada comunidad en su propia transacción: un fallo en una no deshace las demás.

**Alternativa descartada**: purgar por ciclo completado (cambia la reproducción de los ciclos de lo retenido).

**Alternativa descartada**: guardar el ciclo materializado por hermano. Rompe FR-016 («se deriva siempre») y obliga a
recalcularlo al borrar repartos, hermanos o matrimonios.

## R6. Algoritmo de reparto

**Contexto**: FR-007 a FR-011 son restricciones duras; FR-017 pide el menor coste encontrado en el tiempo de SC-005 y
nunca peor que un sorteo uniforme hecho en esa generación; SC-009 exige equiprobabilidad sin matrimonios ni historial.

**Opciones**: A. construcción aleatoria + búsqueda local con reinicios y presupuesto; B. programación entera o CP-SAT
(dependencia nueva, nativa, desproporcionada para 80 hermanos); C. muestreo de K sorteos y quedarse con el mejor
(no alcanza SC-002: 0 repeticiones en el 4.º reparto de 9 hermanos exige casi el óptimo).

**Decisión**: A.

1. **Construcción** (`UnitDeal`), que es también el «sorteo uniforme» de referencia:
   - permutación aleatoria π de los números de grupo, fija para la generación;
   - opción activada: se barajan los matrimonios y se reparten por turnos según π; después, cada soltero barajado va
     al grupo con menos personas, con empates resueltos por el orden π. Si no hay matrimonios, es exactamente el
     algoritmo de la 005 (Fisher-Yates doble y turnos), y se reutiliza `Draw.of`;
   - opción desactivada: se barajan los matrimonios, sus cónyuges se colocan seguidos en la secuencia y se reparten por
     turnos según π (con N ≥ 2 dos posiciones consecutivas caen en grupos distintos); después, los solteros como arriba.
   - Esto da la diferencia de tamaño mínima: las cuotas de matrimonios difieren en 1 y el llenado por el menor iguala lo
     que los solteros permiten; la diferencia 2 solo queda cuando faltan solteros (FR-009, se marca `unevenSizes`).
2. **Búsqueda local** (`CompanionSearch`) desde la construcción, con movimientos que conservan las restricciones duras:
   intercambiar dos matrimonios, dos solteros, o un matrimonio por dos solteros cuando las cuotas siguen a diferencia
   ≤ 1 (activada); intercambiar dos casados si los cónyuges siguen separados, dos solteros, o casado por soltero si los
   casados por grupo siguen a diferencia ≤ 1 y el casado no cae en el grupo de su cónyuge (desactivada). Delta de coste en O(tamaño de grupo) con las matrices de
   R5. Acepta movimientos que no empeoran; reinicia desde otra construcción tras K pasos sin mejora; guarda el mejor y,
   entre iguales, elige uno al azar (muestreo de depósito).
3. **Garantías**: el mejor nunca es peor que la primera construcción (FR-017); si todas las parejas pesan 0 (sin
   historial), se devuelve la construcción sin buscar, lo que conserva la equiprobabilidad de la 005 (SC-009).
4. **Presupuesto**: `SearchBudget(Duration, long maxIterations)` con un `LongSupplier` de nanosegundos inyectado. En
   producción 1 s y 5 000 000 iteraciones (`neocat.groups.search.*`); en tests solo iteraciones, para que el resultado
   dependa únicamente de la semilla. Sale antes si el coste es `(0, 0)`.
5. **Aleatoriedad**: `RandomGenerator` inyectado (`SecureRandom` en producción, `SplittableRandom` con semilla en tests).

**Consecuencias**: el dominio crece (`Unit`, `UnitDeal`, `CompanionHistory`, `CompanionSearch`, `DrawCost`,
`SearchBudget`); `Draw` relaja su invariante de tamaño a ≤ 2 con la opción activada.

## R7. Marcar como usado sin confiar en el cliente

**Contexto**: FR-013 a FR-015, SC-007 y la 005 (la respuesta no lleva ids). El servidor no puede guardar los repartos no
marcados, pero tampoco debe aceptar una composición inventada por el cliente.

**Opciones**:

| Opción | Pros | Contras |
|---|---|---|
| A. Ficha opaca: el servidor cifra y autentica (AES-256-GCM) id del reparto, comunidad, fecha de emisión, número de grupos y pares (hermano, grupo); clave aleatoria en memoria del proceso; caduca a las 12 h | nada del reparto no marcado se guarda en el servidor (FR-015, SC-007); el cliente no puede alterar la composición ni ver ids; idempotencia por el id del reparto (PK) | una ficha emitida antes de un reinicio deja de valer (`DRAW_EXPIRED`: volver a sortear); unos 2 KB por respuesta con 80 hermanos |
| B. El servidor guarda el reparto generado con TTL y el cliente marca su id | ficha corta | guarda repartos no marcados (rompe FR-015/SC-007) |
| C. El cliente envía la composición con ids | sin criptografía | expone ids, acepta composiciones arbitrarias, idempotencia por hash frágil |

**Decisión**: A. La clave en memoria evita un secreto nuevo en `deploy/` y su rotación; hay un solo proceso en
producción (`deploy/compose.yaml`). La ficha solo se devuelve a quien puede marcar (moderador de esa comunidad y
administrador); su presencia decide si el cliente muestra el botón.

**Consecuencias**: al marcar se cruzan los integrantes con el roster actual (los borrados o trasladados entre generar y
marcar no se guardan; los dados de alta no figuran). Volver a marcar la misma ficha devuelve el reparto existente
(`200`); si se borró a mano o se purgó, el servidor recuerda su id en memoria hasta que caduque la ficha (12 h) y
canjearla responde `409 DRAW_EXPIRED`, así que marcar, borrar y volver a marcar no resucita el reparto. La ficha va
ligada al usuario que la pidió (su id entra en los datos asociados de AES-GCM): otro usuario recibe `DRAW_EXPIRED`. Un
reinicio invalida la clave y la memoria a la vez. Una ficha vacía o en blanco es un `422` sobre `drawToken`.

**Nota de implementación**: `CompanionSearch` elige uniformemente entre repartos de igual coste con un contador de
empates (`equalBest`) que crece con cada empate hallado; en historiales con muchos empates el sesgo es despreciable
(reservorio) y el contador cabe de sobra en 64 bits. La recencia de `CompanionHistory` ocupa 32 bits: con 60 repartos
retenidos y una comunidad de 200 hermanos suma 594 000, muy por debajo del límite (cubierto por test).

## R8. Contrato

**Decisión** (borrador en [contracts/random-groups-history.openapi.yaml](./contracts/random-groups-history.openapi.yaml)):

- `POST /api/random-groups`: `keepCouplesTogether` opcional, por defecto `true`; la respuesta gana `unevenSizes`,
  `drawToken` (opcional) y `marriedWithNext` en cada integrante. Las apps publicadas no lo envían y reciben el
  comportamiento por defecto de la spec (FR-006); ignoran los campos nuevos.
- `PUT /api/members/{memberId}/spouse` `{spouseId}` → `200 Member`; `DELETE /api/members/{memberId}/spouse` → `204`.
  Mismo patrón que `/link`; etiqueta `members` (los implementa `community`).
- `CommunityStateConflict`: no se sustituye; se añade una frase al final con los códigos de matrimonio, conservando
  literal el texto vigente.
- `Member.spouse` (`MemberSummary`), presente solo para el moderador de la comunidad y el administrador, como
  `linkedUserId`, en la ficha (`getMember`) y en la copia de datos (`MemberDataExport.member`); `listMembers` no lo incluye. Se lee con las reglas vigentes de
  lectura de hermanos: en comunidad desactivada, solo el administrador (FR-021 ajustado en la spec).
- `POST /api/random-groups/used` `{drawToken}` → `201` primera vez, `200` si ya estaba.
- `GET /api/random-groups/used?communityId=` → lista del más reciente al más antiguo; `DELETE
  /api/random-groups/used/{usedDrawId}` → `204`.
- `GET /api/members/{memberId}/used-random-groups` → los repartos usados del hermano con fecha, grupo y compañeros
  (parte de la copia de datos, FR-024). Etiqueta `random-groups`, para que se genere en `RandomGroupsApi`, que
  implementa `groups` (III); la ruta sigue bajo `/api/members`.
- Códigos nuevos de `Problem`: `MEMBER_ALREADY_MARRIED`, `MEMBER_NOT_MARRIED`, `DRAW_EXPIRED`; de validación:
  `SPOUSE_IS_SAME_MEMBER`. Solo aparecen en operaciones nuevas.

**Compatibilidad (regla 12)**: todo es aditivo; no se sube `MINIMUM_APP_VERSION`. El único cambio visible para una app
publicada es de comportamiento, no de contrato: sus repartos no separan matrimonios y tienen en cuenta el historial, y un
matrimonio sale seguido pero sin la etiqueta de texto (FR-012 solo se cumple en apps nuevas). Se acepta: es lo que pide
la spec por defecto.

**Alternativa descartada**: meter el historial en `MemberDataExport` mediante una SPI de `community` implementada por
`groups`: obliga a `community` a definir tipos de grupos en su API. Se prefiere un endpoint de `groups` y que el cliente
componga la copia (R9).

## R9. Copia de datos (FR-024)

**Opciones**: A. dos llamadas (`/data-export` de `community` y `/used-random-groups` de `groups`) que el cliente une en
una sola copia; B. SPI en `community` (ver R8).

**Decisión**: A. Misma autorización que `/data-export` (moderador de la comunidad o administrador; en comunidad
desactivada, el moderador recibe `409` y el administrador no). Si falla cualquiera de las dos, la pantalla no ofrece
una copia parcial.

## R10. Supresiones y restauración (regla 13, FR-022, SC-006)

**Decisión**: `deploy/sql/apply-erasures.sql`, en el bucle de supresiones de hermano completas (`field is null`) y
antes del subbloque `begin … exception when foreign_key_violation` (hoy líneas 48-60), para que la rama
«anonimizado, sigue referenciado» también quite vínculo y rastro, con cada paso protegido para copias anteriores a `V9`/`V10`: dentro del bloque `DO`
existente, el paso 1 solo si `information_schema.columns` tiene `community_member.spouse_id` y los pasos 2 y 3 solo si
`to_regclass('groups_used_draw_member')` no es nulo, ejecutados con `execute` para que PL/pgSQL no prepare sentencias
sobre objetos inexistentes; compatible con `ON_ERROR_STOP`:

1. `update community_member set spouse_id = null where spouse_id = <hermano> or id = <hermano>`;
2. `delete from groups_used_draw_member where member_id = <hermano>`;
3. borrar los `groups_used_draw` que quedan con menos de 2 integrantes.

Así la rama «anonimizado, sigue referenciado» tampoco deja vínculo ni rastro. `deploy/tests/test-restore.sh` añade un
matrimonio con el hermano borrado y dos repartos usados, y comprueba tras restaurar: 0 filas del hermano en
`groups_used_draw_member`, el cónyuge con `spouse_id` nulo y el resto de integrantes intactos; el casado se cubre en las dos ramas (borrado y anonimizado, siendo responsable); y un caso con una copia anterior
a `V9` en el que la restauración termina sin error y reaplica las supresiones de siempre. Para ese caso,
`deploy/tests/backup-lib.sh` gana una variante de `load_schema` que carga las migraciones hasta una versión dada (V8)
en orden numérico de versión; `load_schema` también pasa a orden numérico, porque el glob ordena `V10` antes de `V2`. Se propone ampliar la
regla 13 de `AGENTS.md` con `groups` al cerrar la feature.

Traslados: no se reaplican en la restauración, como hoy (no son supresiones; la copia devuelve al hermano a su
comunidad de entonces con su historial de entonces). Un reparto borrado a mano puede volver con una restauración: no es
una supresión de datos personales.

## R11. Aviso de datos (FR-028)

**Estado actual**: el aviso de FR-022 de la 003 vive en el cliente, `app/src/i18n/es/members.ts` →
`members.contact.notice` («Aviso sobre tus datos de contacto»), y se muestra al registrar consentimiento. El aviso de
identidad (`privacy-notice.ts`, versionado en servidor) sigue siendo un texto pendiente de redactar.

**Decisión**: ampliar `members.contact.notice` con un párrafo sobre el matrimonio y otro sobre los repartos usados (qué,
para qué, quién lo ve: moderador y administradores; cuánto: como mucho los 60 repartos más recientes;
base legal art. 9.2.d) y renombrar el título a «Aviso sobre tus datos en la comunidad». Sin cambio de contrato ni de
versión del aviso de identidad: la base legal no es el consentimiento y los registros de consentimiento existentes no
cambian de alcance.

**Alternativa descartada**: subir la versión del aviso de identidad para forzar una nueva aceptación: su texto aún es
provisional y obligaría a todos los usuarios a aceptar de nuevo sin ganancia.

## R12. Cliente

**Decisión**: cambios mínimos sobre pantallas existentes.

- Ficha de gestión (`gestion/hermanos/[memberId].tsx`): fila «Matrimonio» con el cónyuge o «Soltero»; acción
  «Registrar matrimonio» → ruta nueva `gestion/hermanos/conyuge.tsx` (selector de hermanos de la comunidad sin
  matrimonio, como `vincular.tsx`), registrada en `gestion/_layout.tsx` como hoja de formulario
  (`formSheetOptions`) y «Deshacer matrimonio» con `AlertDialog`.
- Grupos (`screens/groups`): `SwitchRow` «No separar matrimonios» (activado al montar, sin persistir); aviso de
  tamaños si `unevenSizes`; la pareja como «Nombre y Nombre (matrimonio)»; botón «Marcar como usado» solo si hay
  `drawToken`, deshabilitado tras el éxito; acceso a «Historial» para moderador y administrador.
- Historial: ruta nueva `comunidad/historial.tsx` con tarjetas por reparto (fecha, grupos) y borrar con confirmación.
- Copia de datos (`gestion/hermanos/copia.tsx`): añade el matrimonio y los repartos usados.
- Directorio: no muestra el matrimonio (FR-004).
- Tokens de `design-system`, 48 px, etiquetas, matrimonio por texto y no por color (FR-012, FR-026).
