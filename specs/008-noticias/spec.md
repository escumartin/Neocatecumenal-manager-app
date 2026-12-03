# Feature Specification: Noticias

**Feature Branch**: `feat/008-noticias`

**Created**: 2026-12-02

**Status**: Draft

**Input**: User description: "008 Noticias: avisos de ámbito general y público de la parroquia. El visitante no identificado consulta las noticias publicadas (lista y detalle) desde la pantalla de inicio sin iniciar sesión; el registrado también las ve. El moderador crea, edita y borra las noticias de su comunidad; el administrador gestiona todas. Cada noticia tiene título, cuerpo, fecha de publicación y comunidad autora."

## Clarifications

### Session 2026-12-02

- Q: ¿Cuánto tiempo se conservan las noticias antes de borrarse solas? → A: un año desde su publicación (FR-011).
- Q: ¿Quién puede publicar en nombre de «Parroquia»? → A: solo el administrador; el moderador publica siempre como su comunidad (FR-005, FR-006).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Consultar noticias sin iniciar sesión (Priority: P1)

Cualquier persona que abre la app, sin iniciar sesión, ve en la pantalla de inicio la lista de noticias publicadas de la parroquia, de la más reciente a la más antigua, y puede abrir cada una para leerla entera. Desde esa misma pantalla puede ir a iniciar sesión. El hermano registrado ve las mismas noticias.

**Why this priority**: es la única función pública de la app y da contenido a la pantalla del visitante, hoy vacía salvo el inicio de sesión.

**Independent Test**: con noticias publicadas por dos comunidades y por la parroquia, un visitante sin sesión ve todas, ordenadas de la más reciente a la más antigua, y abre el detalle de una.

**Acceptance Scenarios**:

1. **Given** un visitante sin sesión y noticias publicadas, **When** abre la app, **Then** ve la lista de noticias con título, fecha de publicación, autor («Comunidad N», con su número, o «Parroquia») y el inicio del cuerpo, de la más reciente a la más antigua.
2. **Given** un visitante sin sesión, **When** abre una noticia, **Then** ve su título, fecha de publicación, autor y cuerpo completo.
3. **Given** un registrado de cualquier comunidad, **When** abre las noticias, **Then** ve las mismas que el visitante, de todas las comunidades.
4. **Given** que no hay noticias publicadas, **When** el visitante abre la app, **Then** ve un mensaje claro de que no hay noticias y el acceso a iniciar sesión.
5. **Given** más noticias de las que caben en una página, **When** el visitante llega al final de la lista, **Then** puede cargar las siguientes.
6. **Given** un visitante sin sesión, **When** intenta crear, editar o borrar una noticia, **Then** el sistema lo impide.

---

### User Story 2 - Gestionar las noticias de mi comunidad (Priority: P1)

El moderador crea una noticia con título y cuerpo en nombre de su comunidad; queda publicada al guardarla, con la fecha y hora de ese momento. Puede editar y borrar las noticias de su comunidad, pero no las de otras ni las de la parroquia.

**Why this priority**: sin alta no hay noticias que consultar; el moderador es quien hoy avisa a su comunidad.

**Independent Test**: un moderador de la comunidad A publica una noticia, la ve en la lista pública, corrige su cuerpo y la borra tras confirmar; no puede editar una de la comunidad B.

**Acceptance Scenarios**:

1. **Given** un moderador de la comunidad A, **When** crea una noticia con título y cuerpo válidos, **Then** queda publicada con autor A y la fecha y hora actuales, y aparece la primera en la lista pública.
2. **Given** un moderador, **When** intenta guardar una noticia sin título, sin cuerpo o con textos más largos que el máximo, **Then** el sistema la rechaza con un mensaje claro por campo.
3. **Given** una noticia de la comunidad A, **When** su moderador cambia el título o el cuerpo, **Then** se guarda, conserva su fecha de publicación y muestra que fue editada.
4. **Given** un moderador de la comunidad A, **When** intenta editar o borrar una noticia de la comunidad B o de la parroquia, **Then** el sistema lo impide.
5. **Given** una noticia de su comunidad, **When** el moderador la borra y confirma, **Then** desaparece de la lista pública.
6. **Given** un registrado que no es moderador, **When** intenta crear, editar o borrar una noticia, **Then** el sistema lo impide.

---

### User Story 3 - Administrar todas las noticias (Priority: P2)

El administrador publica noticias en nombre de la parroquia o de la comunidad que elija, y edita o borra cualquier noticia.

**Why this priority**: los avisos generales (horarios, celebraciones parroquiales) los da el ostiario jefe; además modera lo que publican las comunidades.

**Independent Test**: un administrador publica una noticia de la parroquia, edita una de la comunidad A y borra una de la comunidad B.

**Acceptance Scenarios**:

1. **Given** un administrador, **When** crea una noticia y elige como autor «Parroquia» o una comunidad, **Then** queda publicada con ese autor.
2. **Given** un administrador, **When** edita o borra cualquier noticia, **Then** el sistema lo permite y el autor no cambia.
3. **Given** un administrador, **When** abre la gestión de noticias, **Then** ve todas, con su autor, y puede filtrarlas por autor.

---

### Edge Cases

- Dos usuarios editan la misma noticia a la vez: gana el primero; el segundo recibe un aviso de que cambió.
- Un moderador que deja de serlo o cambia de comunidad ya no gestiona las noticias de su comunidad anterior; las gestionan los moderadores actuales de esa comunidad.
- Se borra una comunidad con noticias: sus noticias se borran con ella.
- Alta en una comunidad desactivada: se rechaza con un mensaje claro, también para su moderador; sus noticias existentes siguen visibles, editables y borrables.
- Al borrar un usuario, sus noticias se conservan con la comunidad autora o la parroquia: la noticia no guarda qué usuario la creó ni la editó.
- Editar o borrar una noticia que ya no existe (borrada o purgada) se rechaza indicando que ya no existe.
- El administrador crea una noticia con una comunidad autora que no existe: se rechaza con un mensaje claro.
- El cuerpo admite saltos de línea; cualquier otro formato o código que se escriba se muestra como texto, sin interpretarse.
- Los textos libres no deben contener datos personales; la pantalla lo avisa.
- Una noticia borrada que alguien tenía abierta: al recargar, se informa de que ya no existe.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Cualquier persona, con o sin sesión, MUST poder consultar la lista de noticias publicadas y el detalle de cada una.
- **FR-002**: La lista MUST ordenarse por fecha de publicación, de la más reciente a la más antigua, y servirse por páginas de 20 noticias como máximo.
- **FR-003**: Una noticia MUST tener título (obligatorio, de 1 a 120 caracteres), cuerpo (obligatorio, de 1 a 4000 caracteres, texto plano con saltos de línea), fecha y hora de publicación, autor (una comunidad o la parroquia) y fecha de última edición si se editó. Título y cuerpo se guardan sin los espacios de los extremos y las longitudes se miden después de quitarlos; un campo hecho solo de espacios cuenta como vacío. El detalle muestra la fecha de última edición si existe.
- **FR-004**: Una noticia MUST quedar publicada al crearse, con la fecha y hora de ese momento; no hay borradores ni publicación programada.
- **FR-005**: El moderador MUST poder crear noticias con su comunidad como autor y editar o borrar las noticias cuyo autor es su comunidad; MUST NOT gestionar las de otras comunidades ni las de la parroquia.
- **FR-006**: El administrador MUST poder crear noticias con autor «Parroquia» o cualquier comunidad existente, y editar o borrar cualquier noticia; si la comunidad autora elegida no existe, el alta MUST rechazarse con un mensaje claro; el alta en una comunidad desactivada MUST rechazarse también con un mensaje claro (administrador o moderador), y sus noticias siguen visibles, editables y borrables.
- **FR-007**: El registrado que no es moderador y el visitante sin sesión MUST NOT poder crear, editar ni borrar noticias.
- **FR-008**: Editar una noticia MUST cambiar solo su título y cuerpo; el autor y la fecha de publicación MUST conservarse. La edición MUST rechazarse si la noticia cambió desde que se leyó. Editar o borrar una noticia que ya no existe MUST rechazarse indicando que ya no existe.
- **FR-009**: Borrar una noticia MUST ser definitivo y pedir confirmación.
- **FR-010**: Las noticias MUST guardar solo los datos necesarios: el autor es la comunidad (mostrada como «Comunidad N», con su número) o «Parroquia» y MUST NOT guardarse ni mostrarse qué usuario la creó o la editó, porque los permisos dependen solo de la comunidad autora; la pantalla de edición MUST avisar de no incluir datos personales en título ni cuerpo, y ningún registro técnico contiene esos textos.
- **FR-011**: Base legal: interés legítimo de la parroquia en informar a sus fieles. Las noticias MUST borrarse automáticamente un año después de su fecha de publicación; al borrar una comunidad, sus noticias MUST borrarse; borrar un usuario no afecta a las noticias.
- **FR-012**: Los textos de una noticia MUST mostrarse siempre como texto, sin interpretar marcas, enlaces ejecutables ni código.
- **FR-013**: Las pantallas MUST cumplir la accesibilidad y el uso móvil del proyecto para un público de 14 a 90 años (texto de al menos 18 px, objetivos táctiles de al menos 48 px, contraste AA, etiquetas en todos los controles, escalado de fuente y movimiento reducido).
- **FR-014**: La pantalla de inicio del visitante sin sesión MUST mostrar las noticias y un acceso visible a iniciar sesión; el registrado MUST tener acceso a las noticias desde su navegación principal. El moderador y el administrador MUST ver en esa misma lista una acción para crear noticia y, en el detalle de cada noticia que pueden gestionar, acciones para editarla y borrarla.
- **FR-015**: El administrador MUST poder filtrar la lista de noticias por autor («Parroquia» o una comunidad concreta); sin filtro ve todas.

### Key Entities *(include if feature involves data)*

- **Noticia**: aviso público con título, cuerpo, fecha de publicación, fecha de última edición, autor y versión para detectar ediciones simultáneas.
- **Autor**: la comunidad en cuyo nombre se publica o la parroquia; no es una persona.
- **Usuario**: quien opera, según Identidad y acceso; su rol y comunidad deciden los permisos y no se guarda en la noticia.
- **Comunidad**: autora de la noticia y referencia para los permisos del moderador.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Un visitante ve la noticia más reciente en menos de 5 segundos desde que abre la app, sin iniciar sesión, en red móvil 4G con 200 noticias publicadas.
- **SC-002**: Un moderador publica una noticia en menos de 1 minuto desde el móvil.
- **SC-003**: El 100 % de las pruebas de acceso impide que un moderador gestione noticias ajenas a su comunidad y que un registrado o visitante cree, edite o borre ninguna.
- **SC-004**: El 100 % de las pruebas de contenido muestra como texto plano cualquier marca o código escrito en título o cuerpo.
- **SC-005**: Ninguna respuesta incluye el identificador ni el nombre del usuario que creó o editó la noticia, en el 100 % de las pruebas.

## Assumptions

- Las noticias son todas públicas y de ámbito general: no hay noticias privadas de una comunidad ni filtradas por comunidad para el registrado.
- El autor es la comunidad o la parroquia, nunca la persona; no se guarda qué usuario creó o editó la noticia.
- Sin imágenes, adjuntos, enlaces enriquecidos, comentarios ni reacciones.
- Sin notificaciones por email o push al publicar (futuro, según el dominio).
- Retención de un año desde la publicación, como los eventos de la 007.
- Zona horaria única de la parroquia (Murcia) para mostrar fechas.
- Dependencias: Identidad y acceso (rol y comunidad del usuario) y Comunidades y hermanos (número de la comunidad, estado y borrado), ya implementadas.
