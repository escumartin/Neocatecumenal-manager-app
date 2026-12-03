Verificado: 2026-12-02 (fuentes: TFG, capítulos 1 y 4, specs/003-comunidades-hermanos/spec.md, specs/006-grupos-matrimonios-historial/spec.md y specs/008-noticias/spec.md)
Flujo de solicitud y aprobación de salones (línea 57): fuente `specs/001-reservas-salones/spec.md` FR-005, no el TFG.

# Dominio

## Contexto

Parroquia San Bartolomé (Murcia): unas 25 comunidades de hasta 80 hermanos, unos 1200 en total. Usuarios de 14 a 90 años;
uso principal en móvil. Hoy el ostiario principal reparte los salones parroquiales por WhatsApp; el objetivo es evitar que
dos grupos coincidan en el mismo salón y franja.

## Glosario ubicuo

| Término | Significado |
|---|---|
| Comunidad | grupo de hermanos identificado por un número; nace en el estado explícito «sin responsable» y, una vez designado, siempre tiene uno |
| Carga inicial | definición canónica: modo de un solo uso (perfil `bootstrap`, solo con consola interactiva) que crea solo la comunidad del primer administrador, si falta, y a este; sin lista de comunidades, el resto se crea desde la app; con un administrador existente aborta sin cambios y con código distinto de 0; la contraseña inicial solo sale por la consola |
| Hermano → `Member` | persona de una comunidad: nombre, apellidos opcionales, móvil, teléfono fijo y email, cada contacto con su consentimiento; sin dirección ni sexo; puede no tener usuario |
| Usuario | cuenta de acceso de Identidad y acceso; puede vincularse a un hermano (uno a uno, misma comunidad) sin compartir datos |
| Lugar | salón parroquial, hotel o restaurante |
| Reserva | ocupación de un lugar: de un salón, por franja; de un hotel o restaurante, por días completos |
| Reserva por días completos | reserva de hotel o restaurante para un evento: nace en el estado «confirmada», sin aprobación, y solapa con otra del mismo lugar si comparten algún día |
| Reserva confirmada | estado de la reserva de hotel o restaurante; se cancela al editar fecha o lugar del evento o al borrarlo |
| Comunidad titular | comunidad participante de una Eucaristía a cuyo nombre queda la reserva de salón; pasa a la primera participante restante si la titular deja la Eucaristía |
| Serie | Palabras semanales con fecha fin obligatoria (máximo un año); se borra entera o por ocurrencia, y de la serie solo se editan título y lecturas |
| Evento | actividad con fecha y lugar; se especializa en Eucaristía, Palabra, Convivencia y Paso |
| Eucaristía | evento de una o varias comunidades participantes, en sábado, con lugar opcional |
| Palabra | evento de una comunidad en un salón, entre semana; título «palabra» o «penitencial», con lecturas |
| Convivencia | evento mensual de una comunidad en domingo o de fin de semana (hotel o restaurante); título, cuerpo, precio |
| Paso | fin de semana en hotel de una comunidad, de viernes o sábado al domingo siguiente |
| Peregrinación | viaje con título, cuerpo, precio y fecha de salida; no guarda asistentes |
| Noticia | aviso de ámbito general y público |
| Ostiario | encargado de los salones; el principal reparte los salones de la parroquia |
| Responsable | hermano designado de la comunidad; no es un rol de la app y puede no ser moderador |
| Salmistas, acólita | roles dentro de una comunidad |
| Matrimonio | vínculo entre dos hermanos de la misma comunidad, uno como mucho por hermano; se deshace a mano, al borrar a uno o al moverlo de comunidad |
| Soltero | hermano sin matrimonio registrado, sea cual sea su estado civil real |
| Unidad de reparto | un matrimonio o un soltero: lo que se reparte cuando no se separan los matrimonios |
| Reparto usado | reparto de grupos que el moderador o el administrador marca como usado; entra en el historial de la comunidad, que se purga según `specs/006-grupos-matrimonios-historial/spec.md` FR-020 |
| Ciclo | por hermano, los repartos usados desde que coincidió con todos los demás; se deriva del historial |

## Roles de la app

Herencia: no identificado < registrado < moderador < administrador.

| Rol | Equivale a | Puede |
|---|---|---|
| No identificado | visitante | ver noticias e iniciar sesión |
| Registrado | hermano | ver su comunidad (directorio de contactos, Palabras, Eucaristías, Convivencias, Pasos, Peregrinaciones), generar grupos, editar su teléfono fijo, móvil y email |
| Moderador | moderador de su comunidad | CRUD de noticias, eventos y usuarios solo de su comunidad; genera grupos aleatorios de ella |
| Administrador | ostiario jefe | todo, en cualquier comunidad (genera grupos tras elegirla), más CRUD de comunidades y lugares |

No hay autorregistro: el alta la hace un administrador o un moderador. Login con identificador numérico y contraseña.
El identificador de acceso es de 6 dígitos (100000–999999), lo genera el sistema y es inmutable. En el primer acceso la sesión queda restringida: primero se acepta el aviso de datos y después se cambia la contraseña inicial. No hay recuperación por email: la contraseña se reasigna por el moderador (registrados de su comunidad) o por un administrador.

## Bounded contexts

Implementados: 1, 2, 3, 4, 6 y 7. Propuesto: 5.

1. Identidad y acceso
2. Comunidades y hermanos
3. Espacios y reservas
4. Agenda de eventos
5. Peregrinaciones
6. Noticias
7. Grupos aleatorios

## Reglas de negocio

- Una reserva de lugar no puede solaparse con otra en el mismo lugar: cualquier solape (inicio dentro, fin dentro, envolvente).
- Generar grupos aleatorios de una comunidad: entre 2 y 20 grupos, reparto lo más uniforme posible; si hay más grupos que miembros, quedan grupos vacíos. Por defecto los matrimonios no se separan; si se permite, los cónyuges van a grupos distintos. Los grupos mezclan matrimonios y solteros.
- Un reparto generado no se guarda hasta que el moderador o el administrador lo marca como usado. El siguiente reparto evita repetir compañeros del ciclo de cada hermano. El historial conserva como mucho los 60 repartos más recientes de la comunidad y borra los que se quedan con menos de 2 integrantes ([FR-020](../../specs/006-grupos-matrimonios-historial/spec.md)); no se purga por ciclo. Un reparto borrado o purgado no puede volver a marcarse con su ficha; borrar a un hermano borra su rastro.
- El moderador solicita un salón; la solicitud queda pendiente y bloquea la franja; el administrador (ostiario jefe) la aprueba o la rechaza, con motivo opcional al rechazar.
- Agenda: cuatro tipos de evento con sus reglas de día, lugar y contenido ([spec 007](../../specs/007-agenda-eventos/spec.md) FR-002b a FR-006):
  - Eucaristía: sábado, una o varias comunidades participantes, lugar opcional (salón, hotel o restaurante);
  - Palabra: una comunidad, lunes a viernes, salón, título «palabra» o «penitencial» y lecturas, con serie semanal opcional;
  - Convivencia: una comunidad, domingo o fin de semana (hotel o restaurante), título, cuerpo y precio, una por comunidad y mes natural;
  - Paso: una comunidad, de viernes o sábado al domingo siguiente, en hotel.
- Un evento con salón crea su solicitud de reserva; con hotel o restaurante, una reserva confirmada por días completos. Editar fecha, franja o lugar sustituye la reserva; borrar el evento la cancela; los eventos se purgan un año después de su fin.
- Excepción de Eucaristía ([FR-014](../../specs/007-agenda-eventos/spec.md)): el moderador de cualquier comunidad participante la edita o borra y puede añadir comunidades, pero no quitar la suya; otro moderador participante o un administrador sí puede quitarla, siempre que quede al menos una.
- Noticias ([spec 008](../../specs/008-noticias/spec.md) FR-005, FR-006, FR-010 y FR-011): el autor es una comunidad o la parroquia y no se guarda qué usuario la creó o editó. El moderador publica, edita y borra solo las de su comunidad; el administrador publica como parroquia o como cualquier comunidad y gestiona todas. Se borran un año después de su publicación y al borrar su comunidad; borrar un usuario no las afecta.
- El moderador solo opera sobre su comunidad.
- El administrador elige comunidad antes de operar.
- Borrar es definitivo y pide confirmación.
- Cada comunidad admite hermanos desde que nace, sin responsable; el administrador designa uno de sus hermanos y desde entonces no puede quedarse sin él.
- Una comunidad no puede quedarse sin ningún moderador (por borrado, cambio de rol o cambio de comunidad).
- El último administrador no puede borrarse ni perder el rol.

## Casos de uso (resumen)

- Acceso: iniciar y cerrar sesión; el administrador o el moderador dan de alta, editan y borran usuarios.
- Hermanos: el moderador da de alta, edita y borra hermanos de su comunidad; el directorio se limita a la propia comunidad.
- Comunidades y lugares: el administrador gestiona comunidades y lugares; el registrado consulta el directorio y edita sus datos de contacto.
- Agenda: el moderador y el administrador gestionan eventos (Eucaristías, Palabras, Convivencias, Pasos) con reserva de lugar; el registrado los consulta.
- Peregrinaciones: consulta por el registrado; gestión por el administrador.
- Noticias: consulta pública; gestión por el moderador y el administrador.
- Grupos: el registrado y el moderador generan grupos aleatorios de su comunidad; el administrador, de la que elige. El moderador y el administrador registran matrimonios, marcan repartos como usados y consultan o borran el historial.

## Fuera de alcance y futuro

- Rol vocal: los sacerdotes publican su disponibilidad semanal.
- Notificaciones por email y push al crear, cambiar o borrar eventos.
- Datos personales: RGPD (minimizar, consentimiento, borrado).
