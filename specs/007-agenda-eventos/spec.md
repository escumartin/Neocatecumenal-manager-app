# Feature Specification: Agenda de eventos

**Feature Branch**: `feat/007-agenda-eventos`

**Created**: 2026-12-02

**Status**: Draft

**Input**: User description: "007 Agenda de eventos: completar el bounded context Agenda (hoy parcial, agenda mínima de la 001). El moderador (su comunidad) y el administrador (cualquiera) crean, editan y borran eventos de los tipos Eucaristía (varias comunidades, en sábado), Palabra (una comunidad, salón, entre semana, título «palabra» o «penitencial», con lecturas), Convivencia (mensual en domingo o fin de semana; título, cuerpo, precio) y Paso (fin de semana en hotel de una comunidad), con reserva de lugar integrada con Espacios y reservas; el registrado los consulta en su comunidad."

## Clarifications

### Session 2026-12-02

- Q: ¿La reserva de un hotel o restaurante necesita aprobación del administrador? → A: no; queda confirmada al crear el evento y se rechaza si se solapa con otra del mismo lugar.
- Q: ¿Puede un moderador editar o borrar una Eucaristía que incluye a otras comunidades? → A: sí, cualquier moderador de una comunidad participante, además del administrador.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Consultar la agenda de mi comunidad (Priority: P1)

El hermano registrado abre la agenda y ve, ordenados por fecha, los próximos eventos de su comunidad: Eucaristías en las que participa su comunidad, Palabras, Convivencias y Pasos. Cada evento muestra tipo, título, fecha y hora, lugar y, según el tipo, lecturas, cuerpo o precio. No ve eventos de otras comunidades salvo las Eucaristías en las que participa la suya.

**Why this priority**: es el valor para el público principal (hermanos de 14 a 90 años) y sustituye a los avisos por WhatsApp.

**Independent Test**: con eventos de dos comunidades, un registrado de la comunidad A ve solo los de A y las Eucaristías que incluyen a A, ordenados por fecha.

**Acceptance Scenarios**:

1. **Given** un registrado de la comunidad A y eventos futuros de A y de B, **When** abre la agenda, **Then** ve solo los de A y las Eucaristías que incluyen a A, ordenados por fecha de inicio.
2. **Given** un registrado, **When** abre un evento, **Then** ve sus datos completos según su tipo y, si tiene lugar reservado, el lugar y el estado de su reserva.
3. **Given** un registrado, **When** intenta crear, editar o borrar un evento, **Then** el sistema lo impide.
4. **Given** una comunidad sin eventos futuros, **When** el registrado abre la agenda, **Then** ve un mensaje claro de que no hay eventos.
5. **Given** un evento ya terminado, **When** el registrado abre la agenda, **Then** no aparece en la lista de próximos eventos.

---

### User Story 2 - Gestionar Palabras (Priority: P1)

El moderador (para su comunidad) y el administrador (para la comunidad que elija) crean una Palabra: un evento de una comunidad en un salón, de lunes a viernes, con título «palabra» o «penitencial» y lecturas. Pueden editarla y borrarla. La Palabra reserva el salón con el flujo de solicitud y aprobación de la 001.

**Why this priority**: es el evento más frecuente de la comunidad y ya tiene la reserva de salón de la 001; completa su ciclo (editar y borrar).

**Independent Test**: un moderador crea una Palabra un martes en un salón libre, edita sus lecturas y la borra tras confirmar; la franja queda libre.

**Acceptance Scenarios**:

1. **Given** un moderador y un salón libre, **When** crea una Palabra un día de lunes a viernes con título «palabra», franja, salón y lecturas, **Then** se registra el evento y su solicitud de reserva pendiente, o ninguno de los dos.
2. **Given** un moderador, **When** crea una Palabra un sábado o domingo, o con un título distinto de «palabra» y «penitencial», **Then** el sistema la rechaza con un mensaje claro.
3. **Given** un salón ocupado en la franja, **When** el moderador crea la Palabra, **Then** no se registra ni el evento ni la solicitud y se informa de la franja en conflicto.
4. **Given** una Palabra futura, **When** el moderador cambia solo las lecturas o el título, **Then** se guarda y la reserva no cambia.
5. **Given** una Palabra con reserva, **When** el moderador cambia la fecha, la franja o el salón, **Then** la reserva anterior queda cancelada, se crea una solicitud nueva pendiente para los datos nuevos y, si estos solapan con otra reserva activa, no se cambia nada.
6. **Given** un moderador de la comunidad A, **When** intenta editar o borrar una Palabra de la comunidad B, **Then** el sistema lo impide.
7. **Given** una Palabra futura, **When** el moderador la borra y confirma, **Then** desaparece y su reserva activa se cancela, liberando la franja.

---

### User Story 3 - Gestionar Eucaristías (Priority: P2)

El moderador y el administrador crean una Eucaristía, un evento en sábado en el que participan una o varias comunidades. Pueden editarla y borrarla.

**Why this priority**: es el segundo evento recurrente de la parroquia, pero su alta no depende de reservas de salón.

**Independent Test**: un administrador crea una Eucaristía un sábado con tres comunidades; un registrado de cada una la ve en su agenda.

**Acceptance Scenarios**:

1. **Given** un administrador, **When** crea una Eucaristía un sábado con una o varias comunidades, fecha, hora y lugar, **Then** se registra y la ven los registrados de esas comunidades.
2. **Given** un usuario que crea una Eucaristía, **When** la fecha no es sábado o no indica ninguna comunidad, **Then** el sistema la rechaza con un mensaje claro.
3. **Given** un moderador de la comunidad A, **When** crea una Eucaristía, **Then** su comunidad A figura siempre entre las participantes.
4. **Given** una Eucaristía de las comunidades A y B, **When** el moderador de A la edita y quita la B, **Then** los registrados de B dejan de verla.
5. **Given** una Eucaristía de A y B, **When** el moderador de B la edita o la borra, **Then** se permite, igual que a un administrador.
6. **Given** el moderador de A que edita una Eucaristía de A y B, **When** intenta quitar su propia comunidad A, **Then** el sistema lo impide; sí puede añadir otras comunidades.
7. **Given** un moderador de la comunidad C que no participa, **When** intenta editar o borrar esa Eucaristía, **Then** el sistema lo impide.

---

### User Story 4 - Gestionar Convivencias (Priority: P2)

El moderador y el administrador crean una Convivencia mensual en domingo o de fin de semana (sábado y domingo), con título, cuerpo y precio. Pueden editarla y borrarla. Un registrado la consulta con su precio.

**Why this priority**: informa a los hermanos de una actividad con coste; depende del lugar y no bloquea Palabras ni Eucaristías.

**Independent Test**: un moderador crea una Convivencia un domingo con título, cuerpo y precio de 15 €, y un registrado de su comunidad la ve con ese precio.

**Acceptance Scenarios**:

1. **Given** un moderador, **When** crea una Convivencia un domingo, o un fin de semana (sábado y domingo), con título, cuerpo y precio, **Then** se registra.
2. **Given** un moderador, **When** crea una Convivencia que empieza en un día entre lunes y viernes, o que abarca más de un fin de semana, **Then** el sistema la rechaza.
3. **Given** una Convivencia de la comunidad A en un mes natural, **When** se intenta crear otra de la misma comunidad en ese mes, **Then** el sistema lo impide e indica la existente.
4. **Given** una Convivencia, **When** el precio es negativo o tiene más de dos decimales, **Then** el sistema la rechaza.
5. **Given** una Convivencia de un solo día con un salón como lugar, **When** se crea, **Then** se aplica el flujo de reserva de la 001.
6. **Given** una Convivencia de fin de semana, **When** se indica un salón como lugar, **Then** el sistema la rechaza: exige un hotel o restaurante.
7. **Given** una Convivencia de fin de semana que empieza el sábado 31 de enero, **When** se crea, **Then** cuenta para enero, el mes de su inicio.

---

### User Story 5 - Gestionar Pasos en un hotel (Priority: P3)

El moderador y el administrador crean un Paso: un fin de semana de una comunidad en un hotel, con reserva de lugar. Pueden editarlo y borrarlo.

**Why this priority**: es poco frecuente y exige reservar lugares que no son salones, algo que la 001 dejó fuera.

**Independent Test**: un moderador crea un Paso de sábado a domingo en un hotel libre; otro Paso de otra comunidad en el mismo hotel y fechas se rechaza.

**Acceptance Scenarios**:

1. **Given** un moderador y un hotel libre, **When** crea un Paso de fin de semana con título, fechas y hotel, **Then** se registra el evento y el hotel queda reservado y confirmado esas fechas, sin aprobación.
2. **Given** un hotel ya reservado cualquier día del fin de semana elegido, **When** se crea el Paso, **Then** no se registra y se informa de los días en conflicto.
3. **Given** un Paso futuro, **When** el moderador lo borra y confirma, **Then** desaparece y el hotel queda libre.
4. **Given** una fecha de inicio que no es viernes ni sábado, o una de fin distinta del domingo siguiente, **When** se crea el Paso, **Then** el sistema lo rechaza.

---

### User Story 6 - Palabras semanales (Priority: P3)

El moderador crea una Palabra que se repite cada semana hasta una fecha fin, con la regla de repetición de la 001 (semanal, fecha fin obligatoria, máximo un año). Cada ocurrencia es un evento que se puede borrar por separado o toda la serie, y editar su título y lecturas en una ocurrencia o en todas las futuras (FR-015).

**Why this priority**: evita repetir el alta cada semana, pero el flujo funciona sin ella.

**Independent Test**: una Palabra semanal de 8 semanas con una ocurrencia en conflicto se rechaza listando esa fecha; sin conflicto se crean 8 eventos y se borra uno sin afectar al resto.

**Acceptance Scenarios**:

1. **Given** una Palabra semanal con fecha fin sin conflictos, **When** se crea, **Then** se registran todas las ocurrencias y su serie de reservas pendiente.
2. **Given** una ocurrencia que choca con una reserva activa, **When** se crea la serie, **Then** se rechaza entera y se informa de las fechas en conflicto.
3. **Given** una serie, **When** el moderador borra una ocurrencia futura, **Then** solo esa desaparece y su franja queda libre.
4. **Given** una serie, **When** el moderador borra la serie y confirma, **Then** se borran todas las ocurrencias futuras y se conservan las ya empezadas.
5. **Given** una serie, **When** el moderador edita las lecturas en una ocurrencia, **Then** solo cambia esa; si elige aplicarlo a la serie, cambian todas las ocurrencias futuras.
6. **Given** una serie, **When** el moderador intenta cambiar la fecha, la franja o el salón de una ocurrencia o de la serie, **Then** el sistema lo impide e indica borrar y volver a crear.
7. **Given** una serie sin fecha fin o con fecha fin a más de un año de la primera ocurrencia, **When** se crea, **Then** el sistema la rechaza.

---

### Edge Cases

- Eventos de la agenda mínima de la 001 que no cumplen los campos o reglas nuevos (por ejemplo, una Convivencia sin cuerpo ni precio o un día no válido): se muestran tal cual, sin precio ni cuerpo, y al editarlos se exige cumplir todas las reglas actuales (FR-020).
- Un evento solo se crea o se edita con fecha de inicio posterior al momento actual; un evento ya empezado no se edita y solo puede borrarse.
- Borrar un evento es definitivo, pide confirmación y cancela su reserva activa futura; el historial de la reserva se conserva según el plazo de la 001 (FR-022).
- Si la solicitud de reserva de un evento se rechaza o se cancela, el evento sigue existiendo y muestra el estado de su reserva (como en la 001).
- Dos usuarios editan el mismo evento a la vez: gana el primero; el segundo recibe un aviso de que cambió.
- Un hotel o restaurante dado de baja no admite eventos nuevos; la baja se bloquea mientras tenga reservas activas futuras (FR-021).
- Un evento de fin de semana nunca cruza la medianoche en un salón: los salones siguen siendo de un solo día (001 FR-002).
- Un moderador que deja de serlo o cambia de comunidad conserva sus eventos en la comunidad que los creó, pero ya no los gestiona.
- Los textos libres (cuerpo, lecturas, título) no deben contener datos personales; la pantalla lo avisa.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Los moderadores, para su comunidad, y los administradores, para la comunidad que elijan antes de operar, MUST poder crear, editar y borrar eventos de los tipos Eucaristía, Palabra, Convivencia y Paso; el registrado no.
- **FR-002**: Todo evento MUST tener tipo, título (obligatorio, hasta 120 caracteres), comunidad o comunidades, y su momento: los de un solo día, fecha, hora de inicio y hora de fin del mismo día; la Convivencia de fin de semana y el Paso, fecha de inicio y fecha de fin (días completos, sin horas).
- **FR-002b**: El lugar MUST seguir estas reglas: la Palabra exige un salón; el Paso exige un hotel; la Convivencia de fin de semana exige un hotel o restaurante y no admite salón; la Eucaristía y la Convivencia de un solo día lo tienen opcional (salón, hotel o restaurante). Un salón se reserva por franja con el flujo de la 001; un hotel o restaurante, por días completos (FR-013).
- **FR-003**: Una Eucaristía MUST caer en sábado y tener una o varias comunidades participantes; si la crea un moderador, su comunidad MUST figurar entre ellas. Si tiene salón, la reserva MUST tener siempre una comunidad titular que sea participante.
- **FR-004**: Una Palabra MUST pertenecer a una sola comunidad, caer de lunes a viernes, tener un salón como lugar, título «palabra» o «penitencial» y lecturas (texto de hasta 1000 caracteres).
- **FR-005**: Una Convivencia MUST pertenecer a una sola comunidad, ser de un solo día en domingo o de fin de semana (inicio en sábado y fin en domingo), y tener título, cuerpo (hasta 2000 caracteres) y precio en euros (cero o más, con dos decimales como máximo); una comunidad MUST tener como mucho una Convivencia por mes natural, contando la de fin de semana que cruza meses en el mes de su inicio.
- **FR-006**: Un Paso MUST pertenecer a una sola comunidad, empezar en viernes o sábado, terminar el domingo siguiente y tener un hotel como lugar.
- **FR-007**: Un evento solo se MUST crear o editar con inicio posterior al momento actual; un evento ya empezado MUST no poder editarse. Un evento de días completos empieza a las 00:00 del día de inicio y termina al final del día de fin.
- **FR-008**: Al crear un evento con salón, el sistema MUST crear su solicitud de reserva con el flujo de la 001 (pendiente, bloquea la franja, el administrador aprueba o rechaza, solape rechazado); el alta del evento y la de su solicitud MUST ser una sola operación. En una Eucaristía de varias comunidades, la solicitud MUST quedar asociada a una comunidad titular participante: la del creador si es moderador; si es administrador, la que elija entre las participantes (por defecto la elegida antes de operar, que debe participar).
- **FR-009**: Al editar la fecha, la franja o el lugar de un evento con reserva, el sistema MUST sustituirla en una sola operación: la anterior se cancela y se crea la nueva (pendiente si es un salón; confirmada si es un hotel o restaurante, como en el Paso); la comprobación de solape MUST excluir la reserva del propio evento y, si la nueva reserva solapa con otra, MUST no cambiar nada. Si la edición de una Eucaristía quita a la comunidad titular de la reserva, la titularidad MUST pasar a la primera participante restante en esa misma operación. Cambiar solo textos no toca la reserva.
- **FR-010**: Al borrar un evento el sistema MUST pedir confirmación, cancelar su reserva activa futura y liberar el lugar. En una Eucaristía con salón, el moderador de cualquier comunidad participante MUST poder cancelar así la reserva, como excepción expresa a 001 FR-007 (que la limita a la comunidad de la solicitud); no hay otra vía para que lo cancelen.
- **FR-011**: El registrado MUST poder consultar la lista de próximos eventos de su comunidad, ordenada por fecha, y el detalle de cada uno; MUST NOT ver los de otras comunidades salvo Eucaristías en las que participa la suya.
- **FR-012**: El moderador MUST operar solo sobre eventos de su comunidad, con la excepción de FR-014 (Eucaristías en las que participa); el administrador, sobre los de la comunidad que elige y sobre cualquier Eucaristía en las que participa esa comunidad. La lista del administrador MUST mostrar los eventos de la comunidad elegida, incluidas sus Eucaristías.
- **FR-013**: El administrador MUST poder dar de alta, editar y dar de baja hoteles y restaurantes, como los salones (001 FR-017); la baja es definitiva y se bloquea mientras tengan reservas activas futuras (001 FR-018). «Reserva activa» es la pendiente, aprobada o confirmada (extensión de 001 FR-018). Los hoteles y restaurantes MUST reservarse para eventos por días completos: la reserva queda confirmada al crear el evento, sin aprobación, y se rechaza si solapa con otra del mismo lugar; es una extensión a la 001, que solo reservaba salones por franja y solo conocía los estados pendiente, aprobada, rechazada y cancelada (se añade «confirmada»). Dos reservas por días completos solapan si comparten algún día; una por días completos y una por franja en el mismo lugar solapan si la franja cae en alguno de esos días.
- **FR-014**: Una Eucaristía MUST poder editarse o borrarse por el moderador de cualquiera de sus comunidades participantes, o por un administrador. Un moderador MUST poder añadir comunidades, pero no quitar la suya: si quiere dejar de participar, otro moderador de otra comunidad participante o un administrador la quita; la Eucaristía MUST conservar siempre al menos una comunidad. La reserva de salón de una Eucaristía MUST estar siempre asociada a una comunidad participante (FR-003, FR-009): el moderador de cualquier comunidad participante la ve en el detalle y solo la cancela al editar o borrar el evento (FR-010); ningún moderador no participante puede cancelarla. Un administrador edita una Eucaristía de varias comunidades sin restricciones, pero ha de dejar al menos una.
- **FR-015**: Las Palabras MUST admitir una regla de repetición semanal con fecha fin obligatoria (máximo un año), con las reglas de la 001 FR-015 y FR-016 para solapes y para cancelar una ocurrencia o la serie. Borrar una ocurrencia borra solo ese evento; borrar la serie, esa ocurrencia y las posteriores no empezadas, y las anteriores se conservan. Se puede editar el título y las lecturas de una ocurrencia o, a elección, de esa ocurrencia y las posteriores no empezadas; al editar una serie solo son obligatorios la versión y el título, y las lecturas, si faltan, se conservan; cambiar la fecha, la franja o el salón no se admite en una serie (hay que borrarla y volver a crearla).
- **FR-016**: Los eventos MUST guardar solo los datos necesarios y MUST NOT incluir datos personales; la pantalla MUST avisar de no incluirlos en título, cuerpo ni lecturas, y ningún registro técnico los contiene.
- **FR-017**: Base legal: interés legítimo de la parroquia en organizar su agenda y sus espacios (001 FR-022). Los eventos MUST borrarse un año después de su fecha de fin (la de inicio, si es de un día) y, al borrar un usuario, su identidad como creador MUST pasar a «usuario eliminado».
- **FR-018**: Las pantallas MUST cumplir la accesibilidad y el uso móvil del proyecto para un público de 14 a 90 años (texto de al menos 18 px, objetivos táctiles de al menos 48 px, contraste AA, etiquetas en todos los controles, escalado de fuente y movimiento reducido).
- **FR-019**: El detalle del evento MUST mostrar, si tiene reserva, el estado de su reserva (pendiente, aprobada, rechazada, cancelada o, en hotel o restaurante, confirmada) y, si se rechazó, el motivo.
- **FR-020**: Los eventos creados por la agenda mínima de la 001 MUST seguir visibles tal cual; al editarlos, el sistema MUST exigir todos los campos y reglas actuales de su tipo.
- **FR-021**: Un hotel o restaurante con reservas activas futuras (pendientes, aprobadas o confirmadas) MUST no poder darse de baja; el sistema MUST informar de cuántas debe resolver el administrador antes.

### Key Entities *(include if feature involves data)*

- **Evento**: actividad con tipo, título, comunidad o comunidades, fecha y hora de inicio, fecha de fin si abarca varios días, lugar y reserva asociada (opcional); sus datos propios dependen del tipo.
- **Eucaristía**: evento de varias comunidades, en sábado.
- **Palabra**: evento de una comunidad en un salón, entre semana, con título «palabra» o «penitencial» y lecturas.
- **Convivencia**: evento mensual de una comunidad con título, cuerpo y precio.
- **Paso**: fin de semana de una comunidad en un hotel.
- **Serie de Palabras**: conjunto de ocurrencias de una Palabra semanal con su serie de reservas.
- **Lugar**: salón (reserva por franja, 001), hotel o restaurante (reserva por días completos).
- **Reserva**: ocupación de un lugar; para salones, solicitud de la 001.
- **Comunidad / Usuario**: propietaria del evento y quien lo gestiona, según identidad y comunidades.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Un moderador crea una Palabra con su reserva en menos de 2 minutos desde el móvil.
- **SC-002**: Un registrado encuentra el próximo evento de su comunidad en menos de 10 segundos desde que abre la agenda.
- **SC-003**: 0 casos de dos reservas activas solapadas en el mismo lugar entre eventos, en el 100 % de las pruebas de solape (inicio dentro, fin dentro, envolvente, contiguas).
- **SC-004**: El 100 % de las pruebas de reglas de día (sábado, entre semana, domingo o fin de semana, viernes a domingo) rechaza las fechas inválidas y acepta las válidas.
- **SC-005**: El 90 % de los moderadores completa su primer evento sin ayuda.
- **SC-006**: Un registrado nunca ve un evento de otra comunidad, salvo Eucaristías que incluyen la suya, en el 100 % de las pruebas de acceso.

## Assumptions

- Reutiliza de la 001, para salones, la solicitud pendiente que bloquea la franja, la aprobación por el administrador, el solape, las series semanales y la retención de un año; las extensiones están en FR-009, FR-010, FR-013 y FR-021.
- La agenda mínima de la 001 (alta y consulta de Palabra o Convivencia de un día con salón) se completa aquí con edición, borrado, listados, el resto de tipos y sus reglas de día.
- Los hoteles y restaurantes son Lugares que gestiona el administrador; la 001 los dejó fuera y esta feature añade su alta, baja y reserva (FR-013, FR-021).
- Un moderador no puede quitar su propia comunidad de una Eucaristía (un administrador sí, siempre que quede al menos una); puede añadir otras. Quitar una comunidad deja a sus registrados sin verla.
- Una Convivencia y un Paso pertenecen a una sola comunidad; «mensual» se interpreta como como mucho una por comunidad y mes natural.
- Un Paso empieza en viernes o sábado y termina el domingo siguiente; su reserva de hotel es por días completos.
- El precio se expresa en euros, sin pasarela de pago ni inscripciones: es solo informativo.
- Las lecturas, el cuerpo y el título son texto libre sin formato; no hay adjuntos ni imágenes.
- No se guardan asistentes; no hay inscripción a eventos.
- Las notificaciones por email o push al crear, cambiar o borrar eventos quedan fuera (futuro, según el dominio).
- Los eventos pasados no se editan; el borrado de un evento ya empezado es posible, pero no cancela reservas ya empezadas.
- Zona horaria única de la parroquia (Murcia).
- Dependencias: Identidad y acceso (rol y comunidad), Comunidades y hermanos y Espacios y reservas (001), ya implementadas.
