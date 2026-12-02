import type { EventType } from '@/lib/api/events-api';
import { bookingsText, type BookingStatusName } from './bookings';

type ConflictLike = { date: string; startTime: string; endTime: string };

function formatDate(date: string): string {
  const [year, month, day] = date.split('-');
  return `${day}/${month}/${year}`;
}

export const eventsText = {
  forbidden: 'Solo los moderadores y los administradores pueden dar de alta eventos.',
  types: {
    WORD: 'Palabra',
    CONVIVENCE: 'Convivencia',
    EUCHARIST: 'Eucaristía',
    PASSAGE: 'Paso',
  } as Record<string, string>,
  moment: {
    singleDay(date: string, startTime: string, endTime: string) {
      return `${formatDate(date)}, de ${startTime} a ${endTime}`;
    },
    fullDays(date: string, endDate: string) {
      return `Del ${formatDate(date)} al ${formatDate(endDate)}`;
    },
    dayOnly(date: string) {
      return formatDate(date);
    },
  },
  list: {
    loading: 'Cargando eventos…',
    loadError: 'No hemos podido cargar los eventos.',
    retry: 'Reintentar',
    empty: 'No hay eventos próximos.',
    loadMore: 'Ver más eventos',
    loadingMore: 'Cargando más eventos…',
    loadMoreError: 'No hemos podido cargar más eventos.',
    chooseCommunity: 'Elige una comunidad para ver su agenda.',
    rowLabel(parts: { type: string; title: string; moment: string; place?: string; status?: string }) {
      return [parts.type, parts.title, parts.moment, parts.place, parts.status].filter(Boolean).join(', ');
    },
  },
  create: {
    title: 'Dar de alta un evento',
    type: 'Tipo de evento',
    eventTitle: 'Título',
    titleWarning: 'No incluyas datos personales en el título.',
    readings: 'Lecturas',
    readingsWarning: 'No incluyas datos personales en las lecturas.',
    body: 'Detalles',
    bodyWarning: 'No incluyas datos personales en los detalles.',
    price: 'Precio en euros',
    priceHint: 'Por ejemplo 15 o 15,50. Pon 0 si es gratis.',
    participants: 'Comunidades participantes',
    ownCommunityLocked: 'Tu comunidad participa siempre',
    noCommunities: 'No hay comunidades entre las que elegir.',
    holder: 'Comunidad titular de la reserva',
    place: 'Lugar',
    placeNone: 'Sin lugar',
    placeRoom: 'Salón',
    placeVenue: 'Hotel o restaurante',
    venue: 'Hotel o restaurante',
    room: 'Salón',
    when: 'Cuándo',
    date: 'Fecha',
    startTime: 'Hora de inicio',
    endTime: 'Hora de fin',
    loadingForm: 'Cargando el formulario del evento…',
    loadingRooms: 'Cargando salones…',
    roomsError: 'No hemos podido cargar los salones.',
    retry: 'Reintentar',
    noRooms: 'No hay salones disponibles.',
    submit: 'Dar de alta el evento',
    submitting: 'Guardando…',
    weekendStart: 'Sábado de inicio',
    passageStart: 'Primer día (viernes o sábado)',
    sent(status: BookingStatusName | undefined) {
      return status
        ? `Evento registrado. La reserva de su lugar está: ${bookingsText.status[status]}.`
        : 'Evento registrado.';
    },
  },
  modality: {
    title: 'Modalidad',
    ONE_DAY: 'Un día (domingo)',
    WEEKEND: 'Fin de semana (de sábado a domingo)',
  },
  venues: {
    loading: 'Cargando hoteles y restaurantes…',
    loadError: 'No hemos podido cargar los hoteles y restaurantes.',
    retry: 'Reintentar',
    none: 'No hay hoteles ni restaurantes disponibles.',
    kind: { HOTEL: 'Hotel', RESTAURANT: 'Restaurante' } as Record<string, string>,
  },
  monthTaken: {
    message: 'Tu comunidad ya tiene una Convivencia ese mes.',
    open: 'Ver la Convivencia de ese mes',
  },
  venueOccupied: {
    withDays(days: string[]) {
      return `El lugar ya está ocupado los días: ${days.map(formatDate).join(', ')}. Elige otras fechas u otro lugar.`;
    },
    withoutDays: 'El lugar se ha ocupado mientras lo reservabas. Elige otras fechas u otro lugar.',
  },
  dayNotAllowed: {
    WORD: 'Una Palabra se celebra de lunes a viernes. Elige otro día.',
    EUCHARIST: 'Una Eucaristía se celebra en sábado. Elige otro día.',
    CONVIVENCE: 'Una Convivencia de un día se celebra en domingo. Elige otro día.',
    WEEKEND: 'Una Convivencia de fin de semana empieza en sábado y acaba el domingo. Elige un sábado.',
    PASSAGE: 'Un Paso empieza en viernes o sábado y acaba el domingo siguiente. Elige otro día.',
  } satisfies Record<EventType | 'WEEKEND', string>,
  series: {
    repeat: 'Repetir cada semana',
    until: 'Repetir hasta',
    untilHint: 'Último día posible; como máximo un año después del primer día.',
    locked:
      'Esta Palabra forma parte de una serie. La fecha, la franja y el salón no se pueden cambiar: borra la serie y créala de nuevo.',
    lockedMoment(date: string, startTime: string, endTime: string) {
      return eventsText.moment.singleDay(date, startTime, endTime);
    },
    scope: {
      title: 'Qué ocurrencias cambias',
      OCCURRENCE: 'Solo esta',
      SERIES: 'Esta y todas las futuras',
    } as Record<string, string>,
    deleteScope: {
      title: 'Qué ocurrencias borras',
      OCCURRENCE: 'Solo esta',
      SERIES: 'Esta y todas las futuras',
    } as Record<string, string>,
  },
  edit: {
    title: 'Editar evento',
    submit: 'Guardar los cambios',
    saved: 'Cambios guardados.',
  },
  delete: {
    title(eventTitle: string) {
      return `¿Borrar «${eventTitle}»?`;
    },
    warning: 'El evento se borra para siempre y se libera su reserva si aún no ha empezado.',
    keep: 'Conservar el evento',
    confirm: 'Borrar el evento',
    deleting: 'Borrando…',
  },
  detail: {
    title: 'Evento',
    loading: 'Cargando evento…',
    loadError: 'No hemos podido cargar el evento.',
    retry: 'Reintentar',
    notFound: 'El evento ya no existe.',
    forbidden: 'No tienes permiso para ver este evento.',
    type: 'Tipo',
    place: 'Lugar',
    noPlace: 'Sin lugar',
    placeUnavailable: 'Lugar no disponible',
    whenLabel: 'Cuándo',
    statusLabel: 'Estado de la reserva',
    rejectionReason: 'Motivo del rechazo',
    readings: 'Lecturas',
    body: 'Detalles',
    price: 'Precio',
    edit: 'Editar evento',
    delete: 'Borrar evento',
  },
  fieldErrors: {
    TITLE_REQUIRED: 'Escribe el título del evento.',
    TITLE_TOO_LONG: 'El título es demasiado largo (máximo 120 caracteres).',
    TITLE_INVALID: 'El título contiene caracteres no válidos.',
    TITLE_NOT_ALLOWED: 'El título de una Palabra solo puede ser «Palabra» o «Penitencial».',
    TYPE_REQUIRED: 'Elige el tipo de evento.',
    TYPE_INVALID: 'El tipo de evento no es válido.',
    ROOM_REQUIRED: 'Elige un salón.',
    COMMUNITY_REQUIRED: 'Elige la comunidad para la que das de alta el evento.',
    COMMUNITY_NOT_FOUND: 'La comunidad elegida no existe.',
    START_NOT_IN_FUTURE: 'La franja ya ha empezado. Elige una fecha y una hora de inicio futuras.',
    END_NOT_AFTER_START: 'La hora de fin debe ser posterior a la de inicio.',
    INVALID_FORMAT: 'Revisa la fecha y las horas: usa AAAA-MM-DD y HH:MM.',
    DAY_NOT_ALLOWED: 'Ese día no está permitido para este tipo de evento. Elige otro.',
    READINGS_REQUIRED: 'Escribe las lecturas.',
    READINGS_TOO_LONG: 'Las lecturas son demasiado largas (máximo 1000 caracteres).',
    BODY_REQUIRED: 'Escribe los detalles de la Convivencia.',
    BODY_TOO_LONG: 'Los detalles son demasiado largos (máximo 2000 caracteres).',
    PRICE_REQUIRED: 'Escribe el precio en euros. Pon 0 si es gratis.',
    PRICE_INVALID: 'El precio debe ser de 0 a 99999,99 euros, con dos decimales como máximo.',
    PARTICIPANTS_REQUIRED: 'Elige al menos una comunidad participante.',
    OWN_COMMUNITY_REQUIRED: 'Tu comunidad debe seguir entre las participantes.',
    HOLDER_NOT_PARTICIPANT: 'La comunidad titular de la reserva debe ser una de las participantes.',
    COMMUNITY_DEACTIVATED: 'Una de las comunidades elegidas está desactivada.',
    FIELD_NOT_ALLOWED: 'Hay un dato que no corresponde a este tipo de evento.',
    PLACE_REQUIRED: 'Elige un lugar.',
    PLACE_NOT_ALLOWED: 'Este tipo de evento no admite ese lugar.',
    RECURRENCE_NOT_ALLOWED: 'Este evento no forma parte de una serie.',
    RECURRENCE_UNTIL_REQUIRED: 'Elige hasta qué día se repite.',
    RECURRENCE_UNTIL_BEFORE_DATE: 'El último día no puede ser anterior al primero.',
    RECURRENCE_TOO_LONG: 'Una serie puede durar como máximo un año.',
  } as Record<string, string>,
  errors: {
    ROOM_INACTIVE: 'Este salón ya está dado de baja.',
    FORBIDDEN: 'No tienes permiso para hacer esto.',
    NOT_FOUND: 'El salón o el evento ya no existen.',
    VALIDATION_FAILED: 'Revisa los datos del evento.',
    VENUE_INACTIVE: 'Este lugar ya está dado de baja.',
    CONVIVENCE_MONTH_TAKEN: 'Tu comunidad ya tiene una Convivencia ese mes.',
    EVENT_ALREADY_STARTED: 'El evento ya ha empezado y no se puede editar.',
    CONCURRENT_MODIFICATION: 'Alguien ha cambiado este evento mientras lo editabas. Ábrelo de nuevo para ver los cambios.',
    SERIES_SCHEDULE_LOCKED: 'La fecha, la franja y el salón de una serie no se cambian. Borra la serie y créala de nuevo.',
    UNKNOWN: 'No hemos podido completar la operación. Inténtalo de nuevo en unos minutos.',
  } as Record<string, string>,
};

const FIELD_MESSAGES: Record<string, Record<string, string>> = {
  title: { REQUIRED: 'TITLE_REQUIRED', TOO_LONG: 'TITLE_TOO_LONG', INVALID_FORMAT: 'TITLE_INVALID' },
  type: { INVALID_FORMAT: 'TYPE_INVALID', REQUIRED: 'TYPE_REQUIRED' },
  readings: { REQUIRED: 'READINGS_REQUIRED', TOO_LONG: 'READINGS_TOO_LONG' },
  body: { REQUIRED: 'BODY_REQUIRED', TOO_LONG: 'BODY_TOO_LONG' },
  price: { REQUIRED: 'PRICE_REQUIRED', INVALID_FORMAT: 'PRICE_INVALID' },
  'recurrence.until': { REQUIRED: 'RECURRENCE_UNTIL_REQUIRED' },
};

export function messageForEventFailure(failure: {
  code?: string;
  fieldErrors?: { field?: string; code: string }[];
  conflicts?: ConflictLike[];
  occupiedDays?: string[];
}): string {
  if (failure.code === 'ROOM_OCCUPIED') {
    return failure.conflicts && failure.conflicts.length > 0
      ? bookingsText.occupied.withDates(failure.conflicts)
      : bookingsText.occupied.withoutDates;
  }
  if (failure.code === 'VENUE_OCCUPIED') {
    return failure.occupiedDays && failure.occupiedDays.length > 0
      ? eventsText.venueOccupied.withDays(failure.occupiedDays)
      : eventsText.venueOccupied.withoutDays;
  }
  const first = failure.fieldErrors?.[0];
  if (first) {
    const key = (first.field && FIELD_MESSAGES[first.field]?.[first.code]) || first.code;
    if (eventsText.fieldErrors[key]) {
      return eventsText.fieldErrors[key];
    }
  }
  return eventsText.errors[failure.code ?? 'UNKNOWN'] ?? eventsText.errors.UNKNOWN;
}
