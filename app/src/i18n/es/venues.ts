export const venuesText = {
  title: 'Hoteles y restaurantes',
  loading: 'Cargando hoteles y restaurantes…',
  loadError: 'No hemos podido cargar los hoteles y restaurantes.',
  retry: 'Reintentar',
  empty: 'Todavía no hay hoteles ni restaurantes. Añade el primero.',
  deactivateHint: 'Mantén pulsado para dar de baja.',
  deactivateTip: 'Para dar de baja un lugar, ábrelo y pulsa «Dar de baja», o mantén pulsado su nombre.',
  forbidden: 'Solo los administradores pueden gestionar los hoteles y los restaurantes.',
  kind: { HOTEL: 'Hotel', RESTAURANT: 'Restaurante' } as Record<string, string>,
  add: {
    title: 'Nuevo lugar',
    kind: 'Tipo de lugar',
    name: 'Nombre del lugar',
    submit: 'Añadir lugar',
    submitting: 'Añadiendo…',
  },
  rename: {
    name: 'Nuevo nombre',
    save: 'Guardar nombre',
    saving: 'Guardando…',
    cancel: 'Cancelar',
  },
  deactivate: {
    action: 'Dar de baja',
    actionFor(name: string) {
      return `Dar de baja ${name}`;
    },
    title(name: string) {
      return `¿Dar de baja ${name}?`;
    },
    warning:
      'La baja es definitiva y no se puede deshacer. El lugar dejará de poder reservarse y su historial se conserva.',
    confirm: 'Dar de baja definitivamente',
    cancel: 'Cancelar',
    deactivating: 'Dando de baja…',
  },
  activeBookings(count: number) {
    return count === 1
      ? 'No se puede dar de baja: el lugar tiene 1 reserva confirmada por venir.'
      : `No se puede dar de baja: el lugar tiene ${count} reservas confirmadas por venir.`;
  },
  fieldErrors: {
    REQUIRED: 'Escribe un nombre para el lugar.',
    TOO_LONG: 'El nombre es demasiado largo (máximo 80 caracteres).',
  } as Record<string, string>,
  errors: {
    VENUE_NAME_TAKEN: 'Ya existe un lugar activo del mismo tipo con ese nombre.',
    VENUE_INACTIVE: 'Este lugar ya está dado de baja.',
    CONCURRENT_MODIFICATION: 'El lugar ha cambiado mientras lo editabas; recarga y vuelve a intentarlo.',
    FORBIDDEN: 'No tienes permiso para hacer esto.',
    NOT_FOUND: 'El lugar ya no existe.',
    VALIDATION_FAILED: 'Revisa el nombre del lugar.',
    UNKNOWN: 'No hemos podido completar la operación. Inténtalo de nuevo en unos minutos.',
  } as Record<string, string>,
};

export function messageForVenuesFailure(failure: {
  code?: string;
  fieldErrors?: { code: string }[];
  activeBookings?: number;
}): string {
  if (failure.code === 'VENUE_HAS_ACTIVE_BOOKINGS' && failure.activeBookings !== undefined) {
    return venuesText.activeBookings(failure.activeBookings);
  }
  const fieldCode = failure.fieldErrors?.[0]?.code;
  if (fieldCode && venuesText.fieldErrors[fieldCode]) {
    return venuesText.fieldErrors[fieldCode];
  }
  return venuesText.errors[failure.code ?? 'UNKNOWN'] ?? venuesText.errors.UNKNOWN;
}
