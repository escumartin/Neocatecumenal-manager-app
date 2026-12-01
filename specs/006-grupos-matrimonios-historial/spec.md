# Feature Specification: Grupos aleatorios con matrimonios, mezcla e historial

**Feature Branch**: `feat/006-grupos-matrimonios-historial`

**Created**: 2026-12-01

**Status**: Draft

**Input**: User description: "Grupos aleatorios con matrimonios, mezcla e historial (evoluciona la 005): 1) los matrimonios son unidades indivisibles al repartir, con una opción al generar para permitir o no dividirlos; hay que poder registrar qué hermanos forman matrimonio; 2) los grupos deben ser lo más mixtos posible entre matrimonios y solteros (p. ej. dos matrimonios y dos solteros, o tres matrimonios y un soltero), además de uniformes en tamaño; 3) historial de los repartos que se han usado de verdad, para que el siguiente reparto evite repetir compañeros: si hoy me tocó con Pepito, que no me vuelva a tocar con él, en la medida de lo posible, hasta haber coincidido con el resto de la comunidad."

## Clarifications

### Session 2026-12-01

- Q: ¿Quién puede marcar un reparto como usado? → A: solo el moderador de la comunidad y el administrador; el registrado no.
- Q: Con «No separar matrimonios» desactivada, ¿qué se hace con los cónyuges? → A: separarlos siempre que se pueda, cada cónyuge en un grupo distinto; solo si no es posible se permite que caigan juntos.
- Q: ¿Cuánto se conserva el historial? → A: mientras sirva para evitar repetir compañeros, que se aproxima con un tope de los 60 repartos usados más recientes por comunidad (purgar por ciclo cambiaba la reproducción de los ciclos de lo retenido); sin caducidad por tiempo.
- Q: ¿Cómo se trata a los ausentes en un reparto usado? → A: el reparto cuenta para todos sus integrantes; excluir ausentes queda fuera de alcance.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Registrar qué hermanos forman matrimonio (Priority: P1)

El moderador, al gestionar los hermanos de su comunidad, indica que dos hermanos forman matrimonio, y puede deshacer ese vínculo. El administrador hace lo mismo en la comunidad que elige. Solo se guarda que esos dos hermanos forman matrimonio; no se guarda sexo, estado civil ni ningún otro dato.

**Why this priority**: sin saber quién forma matrimonio no se puede repartir respetándolos ni mezclar matrimonios y solteros.

**Independent Test**: el moderador de A vincula como matrimonio a dos hermanos de A, comprueba que ambos lo muestran en su ficha de gestión, intenta vincular a uno de ellos con un tercero y se rechaza; después deshace el vínculo y ambos quedan como solteros.

**Acceptance Scenarios**:

1. **Given** un moderador y dos hermanos de su comunidad sin matrimonio, **When** los vincula como matrimonio, **Then** queda registrado y ambos aparecen como matrimonio en las pantallas de gestión de hermanos.
2. **Given** un hermano que ya forma matrimonio, **When** se intenta vincularlo con otro hermano, **Then** se rechaza con un mensaje claro y no cambia nada.
3. **Given** dos hermanos de comunidades distintas, o un hermano consigo mismo, **When** se intenta vincularlos, **Then** se rechaza.
4. **Given** un matrimonio registrado, **When** el moderador de esa comunidad o un administrador lo deshace y confirma, **Then** ambos hermanos pasan a contar como solteros en los repartos siguientes.
5. **Given** un moderador de A, **When** intenta registrar o deshacer un matrimonio de hermanos de B, **Then** se deniega sin revelar si B existe ni quiénes son sus hermanos.
6. **Given** un registrado, **When** intenta registrar o deshacer un matrimonio, incluido el suyo, **Then** se deniega.
7. **Given** un hermano con matrimonio, **When** se le borra o un administrador lo mueve a otra comunidad, **Then** el matrimonio se deshace y el otro hermano queda como soltero.

---

### User Story 2 - Generar grupos sin separar matrimonios, mixtos y uniformes (Priority: P1)

Quien genera grupos de una comunidad (registrado, moderador o administrador, como en la 005) ve la opción «No separar matrimonios», activada por defecto. Con ella activada, cada matrimonio cae entero en un grupo; los matrimonios se reparten entre los grupos lo más parejo posible y los solteros compensan los tamaños, de modo que salen grupos como «dos matrimonios y dos solteros» o «tres matrimonios y un soltero».

**Why this priority**: es el cambio principal sobre el sorteo de la 005 y el que se usa en cada convivencia.

**Independent Test**: con una comunidad de 8 matrimonios y 8 solteros (24 hermanos) y 4 grupos, generar y comprobar que cada grupo tiene exactamente 2 matrimonios y 2 solteros (6 personas), que ningún matrimonio está separado y que no falta ni se repite nadie.

**Acceptance Scenarios**:

1. **Given** la opción «No separar matrimonios» activada, **When** se genera, **Then** los dos hermanos de cada matrimonio están en el mismo grupo.
2. **Given** la opción activada, **When** se genera, **Then** el número de matrimonios de dos grupos cualesquiera difiere como mucho en 1.
3. **Given** la opción activada y solteros suficientes para igualar, **When** se genera, **Then** el tamaño en personas de dos grupos cualesquiera difiere como mucho en 1.
4. **Given** la opción activada y pocos solteros para igualar (p. ej. 3 matrimonios y ningún soltero en 2 grupos), **When** se genera, **Then** la diferencia de tamaño es la mínima posible sin separar matrimonios, nunca mayor que 2, y se indica que no se ha podido igualar más.
5. **Given** más matrimonios que grupos, **When** se genera, **Then** todos los grupos tienen al menos un matrimonio y los matrimonios por grupo difieren como mucho en 1.
6. **Given** menos matrimonios que grupos, **When** se genera, **Then** los grupos sin matrimonio reciben más solteros, de modo que se cumplen las reglas de tamaño anteriores.
7. **Given** menos unidades (matrimonios más solteros) que grupos, **When** se genera, **Then** cada unidad va a un grupo distinto y los grupos sobrantes se muestran vacíos, sin error.
8. **Given** un resultado, **When** se muestra, copia o comparte, **Then** los dos hermanos de cada matrimonio aparecen seguidos e identificados como matrimonio con texto, no solo con color.

---

### User Story 3 - Marcar un reparto como usado y no repetir compañeros (Priority: P1)

Cuando un reparto se va a usar de verdad (p. ej. en la convivencia de hoy), el moderador o el administrador pulsa «Marcar como usado». Desde entonces ese reparto cuenta en el historial de la comunidad, y los siguientes repartos procuran que nadie vuelva a coincidir con quien ya ha coincidido hasta haber coincidido con el resto de la comunidad. Los repartos generados y no marcados no cuentan y no se guardan, como en la 005.

**Why this priority**: es lo que pide la comunidad para que los grupos roten; sin historial, cada sorteo es independiente y se repiten compañeros.

**Independent Test**: con 9 hermanos sin matrimonios y 3 grupos, generar y marcar como usados 4 repartos seguidos y comprobar que cada pareja de hermanos ha coincidido exactamente una vez.

**Acceptance Scenarios**:

1. **Given** un resultado en pantalla, **When** el moderador de esa comunidad o el administrador pulsa «Marcar como usado», **Then** el reparto queda guardado en el historial de la comunidad con su fecha y se confirma con un mensaje.
2. **Given** un reparto ya marcado, **When** se vuelve a pulsar «Marcar como usado» sobre el mismo resultado, **Then** no se duplica en el historial.
3. **Given** un reparto generado y no marcado, **When** se sale de la pantalla o se vuelve a sortear, **Then** desaparece, no se guarda y no influye en repartos posteriores.
4. **Given** Ana y Pepe coincidieron en un reparto usado de su ciclo vigente, **When** se genera el siguiente reparto, **Then** que vuelvan a coincidir cuenta como una coincidencia repetida en el coste (FR-017), y el reparto devuelto no tiene más coste que un sorteo uniforme sobre los mismos datos.
5. **Given** un hermano que, en los repartos usados retenidos, ya ha coincidido con todos los demás hermanos actuales de su comunidad (salvo su cónyuge), **When** se genera el siguiente reparto, **Then** su ciclo se ha reiniciado: coincidir con otro hermano Y ya no es repetida por el ciclo de él, pero sigue siéndolo si esa coincidencia está en el ciclo vigente de Y (FR-017 a); si no lo está en ninguno de los dos, solo pesa en el desempate por recencia.
6. **Given** el único hermano con el que alguien aún no había coincidido se borra o se traslada a otra comunidad, **When** se genera, **Then** el ciclo de ese alguien cuenta como completo y reiniciado.
7. **Given** un historial con el que no se pueden evitar todas las coincidencias repetidas, **When** se genera, **Then** se devuelve el reparto de menor coste encontrado en el tiempo de SC-005; la calidad se verifica con SC-002 a SC-004 y SC-012.
8. **Given** un hermano dado de alta después de varios repartos usados, **When** se genera, **Then** no ha coincidido con nadie y todos los demás tienen pendiente coincidir con él.
9. **Given** el mismo historial y la misma comunidad, **When** se genera dos veces, **Then** los repartos pueden ser distintos: entre repartos igual de buenos, la elección es aleatoria.

---

### User Story 4 - Separar a los matrimonios (Priority: P2)

Para una actividad concreta, quien genera desactiva «No separar matrimonios». Entonces cada hermano se reparte por separado, con los tamaños de la 005 (diferencia como mucho 1), y los dos cónyuges de cada matrimonio van a grupos distintos siempre que se pueda.

**Why this priority**: es una excepción; el uso habitual es no separarlos.

**Independent Test**: con 3 matrimonios y ningún soltero en 2 grupos, desactivar la opción y comprobar que salen 2 grupos de 3 personas y que ningún matrimonio comparte grupo.

**Acceptance Scenarios**:

1. **Given** la opción desactivada, **When** se genera, **Then** el tamaño de dos grupos cualesquiera difiere como mucho en 1, como en la 005.
2. **Given** la opción desactivada y al menos 2 grupos, **When** se genera, **Then** los dos cónyuges de cada matrimonio quedan en grupos distintos.
3. **Given** la opción desactivada, **When** se genera, **Then** el número de hermanos casados por grupo difiere como mucho en 1.
4. **Given** la opción desactivada y un historial, **When** se genera, **Then** se aplica igual la regla de no repetir compañeros, después de separar a los cónyuges.
5. **Given** que se vuelve a abrir «Grupos», **When** se muestra la opción, **Then** aparece otra vez activada.

---

### User Story 5 - Consultar y corregir el historial (Priority: P2)

El moderador consulta los repartos usados de su comunidad, con su fecha y sus grupos, y puede borrar uno marcado por error. El administrador hace lo mismo en la comunidad que elige.

**Why this priority**: permite comprobar con quién tocó cada uno y deshacer un marcado equivocado; el historial ya funciona sin esta pantalla.

**Independent Test**: marcar dos repartos, borrar el segundo tras confirmar y comprobar que el siguiente sorteo solo tiene en cuenta el primero.

**Acceptance Scenarios**:

1. **Given** un moderador, **When** abre el historial, **Then** ve los repartos usados de su comunidad del más reciente al más antiguo, con fecha, grupos y nombres.
2. **Given** un reparto del historial, **When** el moderador lo borra y confirma, **Then** desaparece de forma definitiva y deja de contar para los repartos siguientes.
3. **Given** un registrado, **When** intenta ver o modificar el historial, **Then** se deniega.
4. **Given** un moderador de A, **When** intenta ver o borrar el historial de B, **Then** se deniega sin revelar si B existe.

---

### User Story 6 - Privacidad del vínculo y del historial (Priority: P1)

El matrimonio y la participación en repartos usados son datos personales del hermano: se borran con él, se incluyen en la copia de sus datos y nunca aparecen en registros técnicos.

**Why this priority**: es obligación legal y principio de la constitución (privacidad por diseño); sin ello no se puede publicar.

**Independent Test**: borrar a un hermano casado que figura en varios repartos usados y comprobar que el otro cónyuge queda soltero, que el hermano no aparece en ningún reparto del historial y que el resto de cada reparto se conserva.

**Acceptance Scenarios**:

1. **Given** un hermano que figura en repartos usados, **When** se le borra, **Then** desaparece de todos ellos de forma definitiva y los demás integrantes siguen en sus grupos.
2. **Given** un hermano movido a otra comunidad, **When** se completa el movimiento, **Then** sale del historial de la comunidad de origen, se deshace su matrimonio y empieza sin historial en la de destino.
3. **Given** un hermano que pide una copia de sus datos, **When** el moderador la prepara, **Then** incluye con quién forma matrimonio, si lo hay, y los repartos usados en los que figura, con su fecha y los compañeros de su grupo.
4. **Given** una copia de seguridad restaurada tras borrar a un hermano, **When** termina la restauración, **Then** ni su matrimonio ni su rastro en el historial vuelven a aparecer.
5. **Given** el aviso de datos, **When** un hermano o el moderador lo consulta, **Then** informa del matrimonio y de la presencia en repartos usados, para qué se guardan, quién los ve y cuánto se conservan.

---

### Edge Cases

- Comunidad formada solo por matrimonios: con la opción activada, los tamaños difieren en 0 o 2 según el reparto de matrimonios; se indica que no se ha podido igualar más.
- Comunidad con un único matrimonio y 2 grupos, opción activada: un grupo con el matrimonio y otro vacío; con la opción desactivada, un cónyuge en cada grupo.
- Un reparto usado y después se registra un matrimonio entre dos hermanos que ya coincidieron: el vínculo no altera el historial; desde entonces su coincidencia no cuenta como repetición.
- Se deshace un matrimonio: desde entonces cuentan como dos solteros y sus coincidencias retenidas, también las anteriores, cuentan para el coste (FR-018).
- Hermano borrado o movido entre la generación y el marcado: el reparto se guarda sin él.
- Hermano dado de alta entre la generación y el marcado: no figura en ese reparto.
- Dos moderadores o un moderador y un administrador marcan a la vez repartos distintos de la misma comunidad: ambos se guardan y cuentan.
- Repartos usados con distinto número de grupos: todos cuentan igual; una coincidencia es estar en el mismo grupo, sea cual sea su tamaño.
- Comunidad de 2 grupos de 40 hermanos: cada uno coincide con 39 por reparto y los ciclos se reinician enseguida; el coste sigue aplicándose igual.
- Menos o tantos matrimonios como grupos (p. ej. 5 matrimonios y 6 grupos, opción activada): dos matrimonios nunca comparten grupo, los casados nunca completan su ciclo y el historial solo se purga por el tope; no bloquea nada, porque esas parejas nunca están juntas y no suman coste, y el tope de 60 repartos limita el historial.
- Se borra un reparto del historial: los ciclos se recalculan reproduciendo los que quedan; su ficha deja de valer.
- Pulsar «Marcar como usado» con fallo de red: se informa y el reparto sigue en pantalla para reintentar; no queda un reparto a medias en el historial.
- Comunidad desactivada: se puede consultar su historial; sus matrimonios, según las reglas de lectura de hermanos vigentes de la 003 (solo el administrador); no se puede generar, marcar como usado, registrar o deshacer matrimonios ni borrar repartos. Borrar a un hermano por supresión (US7 de la 003) sigue siendo posible y deshace su matrimonio y lo quita del historial.
- Administrador que cambia de comunidad con un resultado en pantalla: el resultado desaparece sin marcarse.
- Historial muy largo (p. ej. 80 hermanos, decenas de repartos usados): generar sigue respondiendo en el tiempo del SC-005.

## Requirements *(mandatory)*

### Functional Requirements

**Matrimonios**

- **FR-001**: El sistema MUST permitir registrar un matrimonio como vínculo entre dos hermanos distintos de la misma comunidad; cada hermano MUST formar parte de un matrimonio como mucho.
- **FR-002**: Registrar y deshacer matrimonios MUST poder hacerlo el moderador en su comunidad y el administrador en la comunidad que elige; un registrado MUST NOT poder, ni sobre sí mismo. Deshacer pide confirmación.
- **FR-003**: Del matrimonio MUST guardarse solo qué dos hermanos lo forman; el sistema MUST NOT guardar sexo, estado civil, fecha de boda ni ningún otro dato.
- **FR-004**: El matrimonio MUST mostrarse en las pantallas de gestión de hermanos de moderador y administrador y, como agrupación, en el resultado de los repartos; MUST NOT mostrarse en el directorio de la 003.
- **FR-005**: Borrar a un hermano o moverlo a otra comunidad MUST deshacer su matrimonio; el otro hermano MUST quedar como soltero.

**Generación con matrimonios y mezcla**

- **FR-006**: Al generar, el sistema MUST ofrecer la opción «No separar matrimonios», activada por defecto cada vez que se abre «Grupos».
- **FR-007**: Con la opción activada, los dos hermanos de un matrimonio MUST quedar en el mismo grupo.
- **FR-008**: Con la opción activada, el número de matrimonios de dos grupos cualesquiera MUST diferir como mucho en 1.
- **FR-009**: Con la opción activada, la diferencia de tamaño en personas entre dos grupos cualesquiera MUST ser la mínima posible respetando FR-007 y FR-008: como mucho 1 cuando los solteros permiten igualar y como mucho 2 en otro caso; cuando sea 2, el resultado MUST indicarlo.
- **FR-010**: Con la opción activada, si hay menos unidades (matrimonios más solteros) que grupos, cada unidad MUST ir a un grupo distinto y los grupos sobrantes MUST mostrarse vacíos, sin error.
- **FR-011**: Con la opción desactivada, cada hermano MUST repartirse por separado; el tamaño de dos grupos cualesquiera MUST diferir como mucho en 1, el número de hermanos casados por grupo MUST diferir como mucho en 1 y los dos cónyuges de cada matrimonio MUST quedar en grupos distintos. Salvaguarda sin escenario de aceptación: con 2 grupos o más separar siempre es posible; si una implementación no pudiera, MAY dejar juntos matrimonios indicándolo en el resultado.
- **FR-012**: El resultado, la copia y el texto compartido MUST mostrar a los dos hermanos de cada matrimonio que comparten grupo seguidos e identificados como matrimonio con texto: la pareja ocupa la posición del cónyuge que va antes en el orden de FR-009 de la 005 y el otro va inmediatamente detrás; el resto de FR-009 y FR-011 de la 005 (orden, solo nombre y apellidos, sin contacto, grupos vacíos indicados) se mantiene.

**Historial**

- **FR-013**: El moderador de la comunidad y el administrador que opera sobre ella MUST poder marcar como usado el reparto que tienen en pantalla; un registrado MUST NOT poder.
- **FR-014**: Marcar como usado MUST guardar en el historial de la comunidad la fecha y hora del marcado y los grupos con sus integrantes vigentes en ese momento, una sola vez por resultado, y de forma completa o nada. Al marcar se aplica la purga de FR-020; el reparto recién marcado, por ser el más reciente, queda dentro del tope y no se purga. La ficha va ligada al usuario que generó el reparto y no sirve a otro; una ficha vacía o en blanco es un error de validación sobre `drawToken`; marcar de nuevo una ficha cuyo reparto se borró o purgó responde `DRAW_EXPIRED` mientras la ficha siga vigente (12 h).
- **FR-015**: Un reparto generado y no marcado MUST seguir siendo efímero, como en FR-007 y FR-008 de la 005, y MUST NOT influir en los repartos siguientes.
- **FR-016**: Dos hermanos coinciden en un reparto usado si están en el mismo grupo. Los ciclos MUST derivarse siempre, al generar, reproduciendo los repartos usados retenidos en orden de fecha y hora de marcado, del más antiguo al más reciente y, si coinciden, por su identificador: el ciclo de un hermano son los repartos desde su último reinicio, y se completa tras el reparto en el que ha coincidido con todos los hermanos actuales de la comunidad salvo su cónyuge; ese reparto no cuenta en el ciclo nuevo. Como se evalúa con los hermanos actuales, borrar o trasladar al único que faltaba también completa el ciclo.
- **FR-017**: Toda generación MUST tener en cuenta el historial con un coste lexicográfico: (a) número de coincidencias repetidas, siendo coincidencia repetida cada pareja que queda en el mismo grupo y ya coincidió en algún reparto del ciclo vigente de uno de los dos (cada vez que una pareja coincide más allá de la primera en el ciclo cuenta una, no se cuentan parejas distintas); (b) a igualdad, la suma, para cada pareja junta que ya coincidió en algún reparto retenido, de la posición de su coincidencia más reciente contada desde el reparto retenido más antiguo (1), de modo que repetir con quien se coincidió hace menos pesa más. Respetando antes FR-007 a FR-011, el reparto es heurístico: MUST devolver el de menor coste encontrado en el tiempo de SC-005 y MUST NOT tener más coste que un sorteo uniforme con las mismas reglas sobre los mismos datos hecho en esa misma generación; entre repartos de igual coste, la elección MUST ser aleatoria.
- **FR-018**: Coincidir con el propio cónyuge MUST NOT contar como coincidencia ni como repetición. Se evalúa con los matrimonios actuales al generar, porque el historial no guarda el vínculo: un matrimonio deshecho vuelve a contar sus coincidencias pasadas y uno nuevo deja de contarlas.
- **FR-019**: El moderador MUST poder consultar el historial de su comunidad (fecha, grupos y nombres, del más reciente al más antiguo) y borrar un reparto con confirmación; el administrador, el de la comunidad que elige. Un reparto borrado MUST dejar de contar de inmediato: la reproducción de FR-016 se hace sin él. Un registrado MUST NOT ver ni modificar el historial.
- **FR-020**: Cada comunidad MUST retener como mucho los 60 repartos usados más recientes; al marcar el 61.º se borra el más antiguo. Además, un reparto con menos de 2 integrantes actuales MUST borrarse. No se purga por ciclo: purgar repartos de ciclos completados cambiaría la reproducción de los ciclos de lo retenido y haría repetidas parejas que no lo eran. Un reparto marcado, borrado o purgado no puede volver a marcarse con su ficha (FR-014).

**Acceso, privacidad y comunidad**

- **FR-021**: Las reglas de acceso de la 005 (FR-001, FR-012 a FR-015) MUST aplicarse también a matrimonios e historial: aislamiento por comunidad sin revelar si otra existe y sesión restringida o caducada denegada. En una comunidad desactivada MUST poder consultarse el historial; los matrimonios se consultan según las reglas de lectura de hermanos vigentes de la 003 (solo el administrador); y MUST rechazarse con un mensaje, como el resto de escrituras, generar, marcar como usado, registrar o deshacer matrimonios y borrar repartos.
- **FR-022**: Borrar a un hermano MUST eliminar de forma definitiva su matrimonio y su presencia en todos los repartos del historial, conservando el resto de cada reparto; una restauración de copia de seguridad MUST NOT devolverlos.
- **FR-023**: Mover a un hermano a otra comunidad MUST sacarlo del historial de la comunidad de origen y deshacer su matrimonio; en la de destino empieza sin historial.
- **FR-024**: La copia de datos de un hermano (FR-020 de la 003) MUST incluir su matrimonio y los repartos usados en los que figura, con fecha y compañeros de grupo.
- **FR-025**: Ni los nombres de hermanos ni los vínculos de matrimonio MUST aparecer en registros técnicos ni en mensajes de error.
- **FR-026**: Las pantallas nuevas (opción, marcado, historial, registro de matrimonio) MUST cumplir la accesibilidad del proyecto como FR-018 de la 005.
- **FR-027**: Se mantienen sin cambios de la 005: FR-001 a FR-003 (quién genera, rango de 2 a 20 grupos, cobertura y unicidad), FR-010 y FR-012 a FR-019; FR-012 a FR-015 se extienden a matrimonios e historial por FR-021.
- **FR-028**: El aviso de datos de FR-022 de la 003 MUST actualizarse para informar del vínculo de matrimonio y de la presencia en repartos usados (qué se guarda, para qué, quién lo ve y cuánto se conserva), con la misma base legal que el resto de datos de la comunidad (art. 9.2.d RGPD).

### Cambios respecto a 005-grupos-aleatorios

- **FR-004 (uniformidad)**: con «No separar matrimonios» activada, la diferencia de tamaño puede ser 2 (FR-009); con la opción desactivada sigue siendo como mucho 1.
- **FR-005 (grupos vacíos)**: con la opción activada se cuentan unidades, no hermanos (FR-010).
- **FR-006 (equiprobabilidad)**: solo se mantiene sin matrimonios registrados y con el historial vacío; en otro caso manda FR-017 y la aleatoriedad es entre repartos igual de buenos.
- **FR-007 y FR-008 (efímeros)**: dejan de cumplirse para los repartos marcados como usados, que se guardan en el historial (FR-014); siguen vigentes para los no marcados.
- **FR-009 y FR-011 (presentación y texto)**: se añade la agrupación de matrimonios (FR-012).
- **Suposiciones de la 005**: «volver a sortear no excluye repartos ya vistos» sigue para los no usados; salen del «fuera de alcance» el historial, guardar repartos y juntar o separar a personas concretas (solo matrimonios: juntarlos con la opción activada, separarlos con la desactivada).

### Cambios respecto a 003-comunidades-hermanos

- **FR-018 de la 003 (historial anonimizado)**: al borrar a un hermano, su rastro en el historial de repartos se elimina del todo (FR-022), no se conserva anonimizado.
- **FR-022 de la 003 (aviso de datos)**: se amplía con el matrimonio y los repartos usados (FR-028).
- **Gestión de hermanos**: se añade registrar y deshacer matrimonios (FR-001 a FR-005). La 003 solo restringe en una comunidad desactivada las altas (FR-005) y no regula las ediciones; esta feature bloquea ahí las escrituras propias (FR-021) y mantiene la supresión de hermanos.

### Al cerrar la feature

- Se actualiza `.agents/context/dominio.md`: glosario (Matrimonio, Soltero, Unidad de reparto, Reparto usado, Ciclo) y la regla de negocio de grupos, que deja de decir que todos los repartos son efímeros.

### Key Entities *(include if feature involves data)*

- **Soltero**: hermano que no forma parte de ningún matrimonio registrado, sea cual sea su estado civil real.
- **Matrimonio**: vínculo entre dos hermanos de la misma comunidad; cada hermano forma parte de uno como mucho. No tiene más atributos. Se deshace a mano, al borrar a uno de los dos o al moverlo de comunidad.
- **Unidad de reparto**: un matrimonio (dos personas) o un soltero (una); con «No separar matrimonios» activada, es lo que se reparte.
- **Reparto usado**: reparto marcado como usado; guarda comunidad, fecha y grupos con sus integrantes. Se borra a mano, automáticamente cuando sale del tope de 60 o se queda con menos de 2 integrantes, o parcialmente al borrar o mover a un integrante.
- **Ciclo**: por hermano, los repartos usados retenidos desde su último reinicio y los compañeros con los que coincidió en ellos; se deriva siempre reproduciendo el historial (FR-016), nunca se guarda ni se introduce a mano.
- **Reparto y Grupo**: como en la 005; el reparto añade si se separan o no los matrimonios.
- **Hermano**: como en la 003; esta feature lee nombre, apellidos, comunidad y matrimonio.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: En el 100 % de las pruebas con M de 0 a 80 hermanos, de 0 a M÷2 matrimonios y N de 2 a 20 grupos, con la opción activada, el reparto cumple cobertura, unicidad, matrimonios enteros, matrimonios por grupo con diferencia de 1 como mucho y la diferencia de tamaño mínima posible (1, o 2 cuando no hay solteros suficientes).
- **SC-002**: Con 9 hermanos sin matrimonios y 3 grupos, 4 repartos usados consecutivos hacen coincidir cada pareja exactamente una vez (0 repeticiones), en el 100 % de 100 ejecuciones de la prueba.
- **SC-003**: Con 24 hermanos sin matrimonios y 6 grupos, 5 repartos usados consecutivos suman como mucho 2 coincidencias repetidas (FR-017 a) en el 95 % de 100 ejecuciones, frente a unas 40 con el sorteo independiente de la 005.
- **SC-004**: Con 10 matrimonios y 10 solteros en 5 grupos, 4 repartos usados consecutivos dan siempre grupos de 2 matrimonios y 2 solteros y suman como mucho 4 coincidencias repetidas, sin contar cónyuges, en el 95 % de 100 ejecuciones; que dos matrimonios vuelvan a compartir grupo ya suma 4.
- **SC-005**: Con 80 hermanos, 20 grupos y 60 repartos en el historial, el resultado aparece en menos de 3 segundos desde que se pulsa «Generar».
- **SC-006**: 0 rastros de un hermano borrado (matrimonio o presencia en repartos) en el sistema y en una copia de seguridad restaurada después del borrado.
- **SC-007**: 0 repartos no marcados recuperables tras salir de la pantalla, comprobado en almacenamiento y registros.
- **SC-008**: 0 casos en que un registrado o moderador ve o modifica matrimonios o historial de otra comunidad en las pruebas de aislamiento.
- **SC-009**: Sin matrimonios ni historial, se mantiene el SC-003 de la 005 (frecuencia de cada hermano en cada grupo a menos de un 3 % relativo de 1/N en 100 000 sorteos).
- **SC-010**: El 90 % de los moderadores probados registra un matrimonio y marca un reparto como usado a la primera, sin ayuda y en menos de 1 minuto cada cosa.
- **SC-011**: En el 100 % de las pruebas con M de 0 a 80 hermanos, de 0 a M÷2 matrimonios y N de 2 a 20 grupos, con la opción desactivada, ningún matrimonio comparte grupo, los tamaños difieren como mucho en 1 y los casados por grupo como mucho en 1.
- **SC-012**: En 1 000 generaciones de prueba sobre historiales sintéticos, el 100 % de los repartos devueltos tiene un coste (FR-017) menor o igual que el sorteo uniforme de esa misma generación, y el coste medio es menor que el de 1 000 sorteos uniformes sobre los mismos datos.

## Assumptions

- Depende de la 005 (generación, acceso, presentación), de la 003 (hermanos, gestión por moderador y administrador, borrado, movimiento, copia de datos) y de la 002 (sesión y roles); no las redefine salvo lo indicado en «Cambios respecto a 005-grupos-aleatorios».
- Matrimonio es un vínculo entre dos hermanos de la misma comunidad, uno como mucho por hermano; lo registra quien gestiona hermanos. Base legal la del resto de datos de la comunidad (art. 9.2.d RGPD) para el matrimonio y para la presencia en repartos usados, con el aviso ampliado (FR-028). No se pide consentimiento aparte.
- Solo el moderador y el administrador marcan repartos como usados y ven el historial; el registrado sigue generando (con el historial en cuenta) y compartiendo, pero no marca, para que nadie altere la rotación de la comunidad con sorteos de prueba.
- Se guarda el reparto usado con su fecha y composición, sin quién lo marcó (minimización).
- Un reparto usado cuenta para todos sus integrantes, hayan asistido o no; excluir ausentes sigue fuera de alcance.
- Con la opción desactivada se separa a los cónyuges siempre que se pueda. Con 2 grupos o más siempre es posible respetando los tamaños (se reparte a los casados de modo que cada cónyuge caiga en un grupo distinto), así que el caso de matrimonios juntos de FR-011 es solo una salvaguarda.
- Prioridad de reglas al generar: primero cobertura, matrimonios enteros con la opción activada o separados con la opción desactivada, y tamaños; después matrimonios (o casados) por grupo; después el coste de FR-017; y por último aleatoriedad. Las dos primeras nunca entran en conflicto: siempre existe un reparto con matrimonios por grupo a diferencia 1 como mucho y la diferencia de tamaño mínima.
- «En la medida de lo posible» significa el reparto de menor coste encontrado (FR-017) en cualquier tamaño de comunidad: la búsqueda es heurística, no se exige el óptimo y la calidad se verifica solo con SC-002 a SC-004 y SC-012. Los umbrales se contrastaron con una búsqueda local simple: 0 en SC-002; percentil 95 de 1 en SC-003 y de 4 en SC-004.
- Una pareja es repetida si ya coincidió en algún reparto del ciclo vigente de cualquiera de los dos (FR-017 a). Tras reiniciar el ciclo de X, coincidir con Y sigue contando como repetida si esa coincidencia está en el ciclo vigente de Y; si no está en ninguno de los dos, solo cuenta en el desempate (b) con lo que siga retenido.
- El historial no tiene caducidad por tiempo: un reparto se conserva mientras esté entre los 60 más recientes (FR-020); el moderador puede borrarlo y se quita a un integrante al borrarlo o trasladarlo. Como los ciclos se derivan de lo retenido, el tope puede alargar algún ciclo, lo que solo hace el reparto más prudente. El tope también cubre el caso de tantos o menos matrimonios que grupos, en el que los casados nunca completan su ciclo.
- La opción «No separar matrimonios» no se recuerda entre sesiones.
- Datos de base como en la 005: hasta unos 80 hermanos por comunidad, uso principal en móvil, usuarios de 14 a 90 años, textos en castellano.
- Fuera de alcance: excluir ausentes, otras restricciones de juntar o separar personas (familias, hijos, parejas no casadas), grupos con nombre, exportar el historial y repartos que mezclan comunidades.
