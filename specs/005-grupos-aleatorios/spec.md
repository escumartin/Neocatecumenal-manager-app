# Feature Specification: Grupos aleatorios

**Feature Branch**: `feat/005-grupos-aleatorios`

**Created**: 2026-11-30

**Status**: Draft

**Input**: User description: "Grupos aleatorios: el registrado genera grupos aleatorios de su comunidad, entre 2 y 20 grupos, reparto lo más uniforme posible; si hay más grupos que miembros quedan grupos vacíos; efímeros, no se persisten."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Generar grupos aleatorios de mi comunidad (Priority: P1)

Un registrado abre «Grupos», indica en cuántos grupos quiere dividir a su comunidad (de 2 a 20) y pulsa «Generar». El sistema reparte al azar a los hermanos de su comunidad entre ese número de grupos, lo más parejo posible, y muestra cada grupo con los nombres de sus integrantes. Sirve, por ejemplo, para formar equipos en una convivencia o repartir tareas.

**Why this priority**: es la feature entera; sin este flujo no hay valor que entregar.

**Independent Test**: con una comunidad de 23 hermanos, pedir 5 grupos y comprobar que salen 5 grupos de 5, 5, 5, 4 y 4 personas, que cada hermano está en uno solo y que no falta ninguno.

**Acceptance Scenarios**:

1. **Given** un registrado con sesión y una comunidad con hermanos, **When** pide N grupos con N entre 2 y 20, **Then** ve exactamente N grupos numerados y cada hermano de su comunidad aparece en uno y solo uno.
2. **Given** M hermanos y N grupos con M mayor o igual que N, **When** se genera, **Then** el tamaño de dos grupos cualesquiera difiere como mucho en 1 y ningún grupo queda vacío.
3. **Given** M hermanos y N grupos con N mayor que M, **When** se genera, **Then** M grupos tienen un solo hermano y los N−M restantes se muestran vacíos, indicados como tales.
4. **Given** el mismo número de grupos pedido dos veces, **When** se genera cada vez, **Then** el reparto puede ser distinto, y todos los repartos posibles tienen la misma probabilidad.
5. **Given** un resultado en pantalla, **When** el registrado sale de la pantalla, cierra la app o cierra sesión, **Then** el resultado desaparece y el sistema no lo conserva en ningún sitio.
6. **Given** un número de grupos menor que 2, mayor que 20, vacío o no entero, **When** se intenta generar, **Then** se rechaza con un mensaje claro que indica el rango válido y no se genera nada.
7. **Given** una comunidad sin hermanos, **When** se intenta generar, **Then** se informa de que no hay hermanos que repartir y no se muestran grupos.

---

### User Story 2 - Volver a sortear (Priority: P2)

Si el reparto no convence, el registrado pulsa «Volver a sortear» y obtiene otro reparto con el mismo número de grupos, o cambia el número de grupos y genera de nuevo. El reparto anterior se sustituye y no se puede recuperar.

**Why this priority**: es habitual repetir hasta que el reparto es aceptable, pero el primer sorteo ya entrega valor por sí solo.

**Independent Test**: generar 4 grupos, pulsar «Volver a sortear» y comprobar que se muestra un reparto nuevo completo y válido, sustituyendo al anterior.

**Acceptance Scenarios**:

1. **Given** un resultado en pantalla, **When** pulsa «Volver a sortear», **Then** se muestra un reparto nuevo con el mismo número de grupos que sustituye al anterior.
2. **Given** un resultado en pantalla, **When** cambia el número de grupos y genera, **Then** el resultado nuevo sustituye al anterior.
3. **Given** un nuevo sorteo, **When** se muestra, **Then** no hay forma de volver al reparto anterior.

---

### User Story 3 - Copiar o compartir el resultado (Priority: P2)

El registrado copia el resultado como texto o lo comparte con las opciones de compartir del dispositivo, para enviarlo por mensajería sin tener que transcribirlo. El texto lleva un grupo por bloque, con su número y los nombres de sus integrantes.

**Why this priority**: como el resultado no se guarda, sin esta salida habría que copiarlo a mano; no es imprescindible para probar el sorteo.

**Independent Test**: generar 3 grupos, copiar el resultado, pegarlo en un editor de texto y comprobar que contiene los 3 grupos con todos sus nombres y nada más.

**Acceptance Scenarios**:

1. **Given** un resultado en pantalla, **When** el registrado pulsa «Copiar», **Then** el texto del reparto queda en el portapapeles y se confirma con un mensaje.
2. **Given** un resultado en pantalla, **When** pulsa «Compartir», **Then** se abre el menú de compartir del dispositivo con el mismo texto.
3. **Given** un texto copiado o compartido, **When** se lee, **Then** contiene solo los números de grupo y los nombres y apellidos de los hermanos, sin datos de contacto, y los grupos vacíos figuran como vacíos.
4. **Given** un dispositivo sin menú de compartir, **When** se abre la pantalla, **Then** «Copiar» sigue disponible.

---

### User Story 4 - Moderador y administrador generan grupos (Priority: P3)

El moderador genera grupos de su comunidad igual que un registrado. El administrador elige antes sobre qué comunidad opera y entonces genera los grupos de esa comunidad.

**Why this priority**: es la herencia de roles ya definida; el caso principal es el del registrado.

**Independent Test**: un moderador de la comunidad A genera grupos y ve solo hermanos de A; un administrador elige la comunidad B y genera grupos con los hermanos de B.

**Acceptance Scenarios**:

1. **Given** un moderador, **When** genera grupos, **Then** se reparten los hermanos de su comunidad y no puede elegir otra.
2. **Given** un administrador que aún no ha elegido comunidad, **When** abre «Grupos», **Then** se le pide elegir una comunidad antes de generar.
3. **Given** un administrador que ha elegido una comunidad, **When** genera grupos, **Then** se reparten los hermanos de esa comunidad.
4. **Given** un administrador que cambia de comunidad, **When** vuelve a «Grupos», **Then** el resultado anterior ya no se muestra.

---

### User Story 5 - Acceso restringido a la propia comunidad (Priority: P1)

Solo quien tiene sesión y pertenece a la comunidad (o es administrador operando sobre ella) puede generar sus grupos. Un visitante no ve nada. Una sesión restringida, a la espera de aceptar el aviso de datos o cambiar la contraseña inicial, no puede generar grupos.

**Why this priority**: los grupos exponen nombres de personas; el aislamiento por comunidad es una condición de la feature.

**Independent Test**: un registrado de A intenta pedir grupos de B y es denegado sin saber si B existe; un visitante es llevado a iniciar sesión.

**Acceptance Scenarios**:

1. **Given** un visitante sin sesión, **When** intenta abrir «Grupos» o generar, **Then** se le lleva a iniciar sesión y no ve ningún dato.
2. **Given** un registrado o moderador de la comunidad A, **When** intenta generar grupos de la comunidad B, **Then** el sistema lo deniega sin revelar si B existe ni cuántos hermanos tiene.
3. **Given** un usuario con sesión restringida (aviso de datos pendiente o contraseña inicial sin cambiar), **When** intenta generar, **Then** se le deniega y se le lleva a completar el paso pendiente; con la sesión caducada o el usuario borrado, se le lleva a iniciar sesión.
4. **Given** un administrador que no ha elegido comunidad, **When** intenta generar, **Then** se le pide elegir una comunidad.
5. **Given** una comunidad desactivada, **When** un usuario de ella intenta generar grupos, **Then** se le informa de que la comunidad está desactivada y no se genera nada.

---

### Edge Cases

- Más grupos que hermanos: quedan grupos vacíos y el resultado lo indica sin tratarlo como error.
- Un solo hermano en la comunidad: se genera el reparto con un grupo de uno y los demás vacíos.
- Hermanos con el mismo nombre y apellidos: aparecen ambos, cada uno una vez.
- Hermano sin apellidos: se muestra solo con su nombre.
- Hermano sin usuario en la app, o usuario sin hermano vinculado (p. ej. el primer administrador): los primeros entran en el sorteo; los segundos no, porque el reparto es de hermanos.
- Hermano dado de baja o movido de comunidad mientras otro tiene el resultado en pantalla: el resultado ya mostrado no cambia; un nuevo sorteo usa los hermanos vigentes en ese momento.
- Sesión caducada o rol revocado antes de generar: se deniega la acción y se lleva a iniciar sesión.
- Pulsar «Generar» varias veces seguidas: cada pulsación produce un reparto completo y válido, y solo se muestra el último.
- Fallo de red al generar: se muestra un mensaje claro, sin datos personales ni resultado parcial.
- Usuario de 90 años con poca práctica: número de grupos con control grande y valor inicial razonable, resultado legible con texto grande y acciones con objetivos táctiles amplios.
- Pantalla con 20 grupos y 80 hermanos: el resultado se recorre con desplazamiento vertical sin perder legibilidad.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: El usuario con rol registrado o superior MUST poder generar grupos aleatorios con los hermanos de su comunidad; un visitante MUST NOT poder.
- **FR-002**: El número de grupos MUST ser un entero entre 2 y 20, ambos incluidos; cualquier otro valor MUST rechazarse con un mensaje que indique el rango y sin generar nada.
- **FR-003**: El sistema MUST repartir a todos los hermanos de la comunidad, cada uno en un único grupo, sin omitir ni repetir a ninguno.
- **FR-004**: El reparto MUST ser lo más uniforme posible: con M hermanos y N grupos, cada grupo tiene M÷N redondeado hacia abajo o hacia arriba, y dos grupos cualesquiera difieren como mucho en 1.
- **FR-005**: Si N es mayor que M, el sistema MUST dar un hermano a cada uno de M grupos y dejar N−M grupos vacíos, mostrados como vacíos y sin error.
- **FR-006**: La asignación de hermanos a grupos MUST ser aleatoria: cada reparto válido posible MUST tener la misma probabilidad, y cuáles son los grupos de mayor tamaño MUST ser también aleatorio.
- **FR-007**: Los grupos son efímeros: el sistema MUST NOT guardar el resultado, ni el número de grupos pedido, ni quién lo pidió, en ningún almacenamiento persistente, ni en copias de seguridad, ni en registros técnicos.
- **FR-008**: Al salir de la pantalla, cerrar la app o cerrar sesión, el resultado MUST desaparecer y no poder recuperarse desde la app.
- **FR-009**: El resultado MUST mostrar, de cada grupo, su número y el nombre y apellidos de sus integrantes ordenados por apellidos y después por nombre (los que no tengan apellidos, por nombre), y MUST NOT mostrar datos de contacto ni ningún otro dato del hermano.
- **FR-010**: El usuario MUST poder volver a sortear con el mismo número de grupos, o cambiar el número y generar, y el resultado nuevo MUST sustituir al anterior.
- **FR-011**: El usuario MUST poder copiar el resultado como texto y compartirlo con las opciones de compartir del dispositivo cuando existan; el texto MUST contener solo los números de grupo y los nombres, e indicar los grupos vacíos.
- **FR-012**: El moderador MUST poder generar solo los grupos de su comunidad; el administrador MUST elegir una comunidad antes de generar y poder generar los de cualquiera.
- **FR-013**: El sistema MUST denegar la generación de grupos de otra comunidad a registrados y moderadores sin revelar si existe ni cuántos hermanos tiene.
- **FR-014**: El sistema MUST denegar la generación a una sesión restringida y llevar al usuario a completar el paso pendiente (aceptar el aviso de datos o cambiar la contraseña inicial); a una sesión caducada o a un usuario borrado MUST denegársela y llevarlo a iniciar sesión.
- **FR-015**: Una comunidad desactivada MUST NOT permitir generar grupos, con un mensaje que lo explique.
- **FR-016**: Una comunidad sin hermanos MUST informar de que no hay hermanos que repartir en lugar de mostrar grupos.
- **FR-017**: Los nombres de los hermanos MUST NOT aparecer en los registros técnicos ni en mensajes de error de esta feature.
- **FR-018**: Las pantallas MUST cumplir la accesibilidad y el uso móvil del proyecto: texto legible, objetivos táctiles de al menos 48 px, contraste AA, etiquetas en todos los controles, soporte de tamaño de fuente del sistema y de movimiento reducido, y que el resultado no dependa solo del color para distinguir grupos.
- **FR-019**: El número de grupos MUST elegirse con un selector de botones − y + (o una lista de valores) que no obliga a teclear, con valor inicial 2 y limitado al rango 2–20.

### Key Entities *(include if feature involves data)*

- **Reparto**: resultado de un sorteo; existe solo mientras se muestra y no se guarda. Contiene el número de grupos pedido y los grupos resultantes.
- **Grupo**: subconjunto numerado del reparto; contiene cero o más hermanos de la comunidad; los tamaños de todos los grupos de un reparto difieren como mucho en 1.
- **Hermano**: persona de una comunidad definida en `003-comunidades-hermanos`; esta feature solo lee su nombre y apellidos, nunca sus datos de contacto ni su consentimiento.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Un registrado obtiene un reparto en menos de 30 segundos desde que abre «Grupos», incluso sin experiencia previa.
- **SC-002**: En el 100 % de las pruebas con cualquier combinación de M de 0 a 80 hermanos y N de 2 a 20 grupos, el reparto cumple las reglas de cobertura, unicidad, uniformidad y grupos vacíos.
- **SC-003**: En pruebas repetidas, con N = 4 grupos y M = 12 hermanos, en 100 000 sorteos la frecuencia con que cada hermano cae en cada grupo no se desvía más de un 3 % relativo de 1/N (unas 5 desviaciones típicas).
- **SC-004**: 0 casos de datos de reparto recuperables tras salir de la pantalla, comprobado en almacenamiento y registros.
- **SC-005**: 0 casos en que un registrado o un moderador obtiene hermanos de otra comunidad en las pruebas de aislamiento.
- **SC-006**: Un resultado de 20 grupos y 80 hermanos se lee de principio a fin en el móvil con el tamaño de fuente del sistema al máximo, sin texto cortado.
- **SC-007**: El 90 % de las personas probadas copia o comparte el resultado a la primera, sin ayuda.

## Assumptions

- Depende de `002-identity-access` (sesión, roles, sesión restringida, elección de comunidad del administrador) y de `003-comunidades-hermanos` (comunidades y hermanos); no redefine ninguno.
- El modelo de la 003 no distingue hermanos activos e inactivos: entran en el sorteo todos los hermanos de la comunidad, tengan o no usuario en la app. Los usuarios sin hermano vinculado no entran. Quitar a ausentes del sorteo queda fuera de alcance.
- Se muestran el nombre y los apellidos del hermano, los mismos datos que ya ve en el directorio un registrado de esa comunidad. Nunca se muestran ni se copian datos de contacto, que dependen de su consentimiento.
- Quien genera, si es hermano de la comunidad, entra en el reparto como cualquier otro.
- Los grupos se llaman «Grupo 1», «Grupo 2», etc.; no admiten nombre ni edición a mano.
- El resultado no se persiste. Compartirlo o copiarlo es una decisión del usuario y queda fuera del control del sistema, que no guarda ni envía nada.
- Los datos de base son los de la 003: unos 80 hermanos por comunidad como máximo, usuarios de 14 a 90 años, uso principal en móvil, textos de la interfaz en castellano.
- Volver a sortear no excluye repartos ya vistos: cada sorteo es independiente y puede repetir un reparto anterior.
- Fuera de alcance: guardar o recuperar repartos, historial, grupos con nombre, tamaños distintos de los uniformes, restricciones (juntar o separar a personas concretas), excluir ausentes y repartos que mezclan comunidades.
