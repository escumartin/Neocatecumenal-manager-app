import type { AgendaEvent, EventsApi } from '@/lib/api/events-api';
import type { Venue, VenuesApi } from '@/lib/api/venues-api';
import { communities, hall } from '@/screens/bookings/support/test-support';

export const wordEvent: AgendaEvent = {
  id: '6f1c1f1e-0000-4000-8000-000000000051',
  type: 'WORD',
  title: 'Penitencial',
  communityId: communities[0].id,
  participantCommunityIds: [communities[0].id],
  roomId: hall.id,
  place: { kind: 'ROOM', id: hall.id, name: hall.name },
  date: '2030-05-13',
  startTime: '18:00',
  endTime: '20:00',
  readings: 'Salmo 1',
  bookingRequestId: '6f1c1f1e-0000-4000-8000-000000000041',
  bookingStatus: 'PENDING',
  bookingCommunityId: communities[0].id,
  version: 0,
  canManage: true,
};

export const convivenceEvent: AgendaEvent = {
  id: '6f1c1f1e-0000-4000-8000-000000000052',
  type: 'CONVIVENCE',
  title: 'Convivencia de inicio de curso',
  communityId: communities[0].id,
  participantCommunityIds: [communities[0].id],
  roomId: hall.id,
  place: { kind: 'ROOM', id: hall.id, name: hall.name },
  date: '2030-05-19',
  startTime: '09:00',
  endTime: '18:00',
  body: 'Traer comida para compartir',
  price: '15.00',
  bookingStatus: 'APPROVED',
  version: 2,
  canManage: false,
};

export const eucharistEvent: AgendaEvent = {
  id: '6f1c1f1e-0000-4000-8000-000000000053',
  type: 'EUCHARIST',
  title: 'Eucaristía de las comunidades',
  communityId: communities[1].id,
  participantCommunityIds: [communities[0].id, communities[1].id],
  date: '2030-05-18',
  startTime: '19:00',
  endTime: '21:00',
  version: 0,
  canManage: false,
};

export const passageEvent: AgendaEvent = {
  id: '6f1c1f1e-0000-4000-8000-000000000054',
  type: 'PASSAGE',
  title: 'Paso de comunidades',
  communityId: communities[0].id,
  participantCommunityIds: [communities[0].id],
  place: { kind: 'HOTEL', id: '6f1c1f1e-0000-4000-8000-000000000061', name: 'Hotel ficticio' },
  date: '2030-06-07',
  endDate: '2030-06-09',
  bookingStatus: 'CONFIRMED',
  version: 0,
  canManage: true,
};

export const seriesWordEvent: AgendaEvent = {
  ...wordEvent,
  id: '6f1c1f1e-0000-4000-8000-000000000055',
  seriesId: '6f1c1f1e-0000-4000-8000-000000000056',
};

export const rejectedWord: AgendaEvent = {
  ...wordEvent,
  bookingStatus: 'REJECTED',
  bookingRejectionReason: 'Salón en obras',
};

export function eventPage(items: AgendaEvent[], page = 0, totalItems = items.length) {
  return { ok: true as const, page: { items, page, size: 100, totalItems } };
}

export function fakeEventsApi(overrides: Partial<EventsApi> = {}): EventsApi {
  return {
    create: jest.fn().mockResolvedValue({ ok: true, event: wordEvent }),
    get: jest.fn().mockResolvedValue({ ok: true, event: wordEvent }),
    list: jest.fn().mockResolvedValue(eventPage([wordEvent, convivenceEvent])),
    update: jest.fn().mockResolvedValue({ ok: true, event: { ...wordEvent, version: 1 } }),
    remove: jest.fn().mockResolvedValue({ ok: true }),
    ...overrides,
  };
}

export const hotel: Venue = {
  id: '6f1c1f1e-0000-4000-8000-000000000061',
  kind: 'HOTEL',
  name: 'Hotel ficticio',
  active: true,
};

export const restaurant: Venue = {
  id: '6f1c1f1e-0000-4000-8000-000000000062',
  kind: 'RESTAURANT',
  name: 'Restaurante ficticio',
  active: true,
};

export function fakeVenuesApi(overrides: Partial<VenuesApi> = {}): VenuesApi {
  return {
    list: jest.fn().mockResolvedValue({ ok: true, venues: [hotel, restaurant] }),
    create: jest.fn(),
    rename: jest.fn(),
    deactivate: jest.fn(),
    ...overrides,
  };
}
