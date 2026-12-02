import { createApiClient } from '../client';
import { createEventsApi } from '../events-api';

const event = {
  id: '6f1c1f1e-0000-4000-8000-000000000051',
  type: 'WORD',
  title: 'Palabra de apertura',
  communityId: '6f1c1f1e-0000-4000-8000-000000000011',
  roomId: '6f1c1f1e-0000-4000-8000-000000000031',
  date: '2030-05-11',
  startTime: '18:00',
  endTime: '20:00',
  bookingRequestId: '6f1c1f1e-0000-4000-8000-000000000041',
  bookingStatus: 'PENDING',
  participantCommunityIds: ['6f1c1f1e-0000-4000-8000-000000000011'],
  version: 0,
  canManage: true,
};

const input = {
  type: 'WORD' as const,
  title: event.title,
  roomId: event.roomId,
  date: event.date,
  startTime: event.startTime,
  endTime: event.endTime,
};

function json(status: number, body: unknown, type = 'application/json') {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': type },
  });
}

function apiWith(response: Response) {
  const fetch = jest.fn().mockResolvedValue(response);
  const client = createApiClient({
    baseUrl: 'http://localhost',
    readToken: async () => null,
    onUnauthorized: jest.fn(),
    onPendingStep: jest.fn(),
    fetch,
  });
  return {
    api: createEventsApi(client),
    sent: () => fetch.mock.calls[0][0] as Request,
  };
}

describe('events api', () => {
  it('creates an event with POST /api/events', async () => {
    const { api, sent } = apiWith(json(201, event));

    const result = await api.create({ ...input, communityId: event.communityId });

    expect(result).toEqual({ ok: true, event });
    expect(sent().method).toBe('POST');
    expect(sent().url).toBe('http://localhost/api/events');
    expect(await sent().json()).toEqual({ ...input, communityId: event.communityId });
  });

  it('reports the field errors of a rejected event', async () => {
    const { api } = apiWith(
      json(
        422,
        { code: 'VALIDATION_FAILED', errors: [{ field: 'title', code: 'TOO_LONG' }] },
        'application/problem+json',
      ),
    );

    const result = await api.create({ ...input, title: 'x'.repeat(121) });

    expect(result).toEqual({
      ok: false,
      status: 422,
      code: 'VALIDATION_FAILED',
      fieldErrors: [{ field: 'title', code: 'TOO_LONG' }],
    });
  });

  it('reports every conflicting date of an occupied room', async () => {
    const conflicts = [{ date: '2030-05-11', startTime: '18:00', endTime: '20:00' }];
    const { api } = apiWith(json(409, { code: 'ROOM_OCCUPIED', conflicts }, 'application/problem+json'));

    const result = await api.create(input);

    expect(result).toEqual({ ok: false, status: 409, code: 'ROOM_OCCUPIED', conflicts });
  });

  it('reports the existing Convivence of a month already taken', async () => {
    const existingEventId = '6f1c1f1e-0000-4000-8000-000000000052';
    const { api } = apiWith(
      json(409, { code: 'CONVIVENCE_MONTH_TAKEN', existingEventId }, 'application/problem+json'),
    );

    expect(await api.create(input)).toEqual({ ok: false, status: 409, code: 'CONVIVENCE_MONTH_TAKEN', existingEventId });
  });

  it('reports the occupied days of a venue', async () => {
    const occupiedDays = ['2030-05-18', '2030-05-19'];
    const { api } = apiWith(json(409, { code: 'VENUE_OCCUPIED', occupiedDays }, 'application/problem+json'));

    expect(await api.create(input)).toEqual({ ok: false, status: 409, code: 'VENUE_OCCUPIED', occupiedDays });
  });

  it('reports a room that was deactivated', async () => {
    const { api } = apiWith(json(409, { code: 'ROOM_INACTIVE' }, 'application/problem+json'));

    expect(await api.create(input)).toEqual({ ok: false, status: 409, code: 'ROOM_INACTIVE' });
  });

  it('reports an unknown room as not found', async () => {
    const { api } = apiWith(json(404, { code: 'NOT_FOUND' }, 'application/problem+json'));

    expect(await api.create(input)).toEqual({ ok: false, status: 404, code: 'NOT_FOUND' });
  });

  it('gets an event with GET /api/events/{eventId}', async () => {
    const { api, sent } = apiWith(json(200, event));

    const result = await api.get(event.id);

    expect(result).toEqual({ ok: true, event });
    expect(sent().method).toBe('GET');
    expect(sent().url).toBe(`http://localhost/api/events/${event.id}`);
  });

  it('reports an event of another community as forbidden', async () => {
    const { api } = apiWith(json(403, { code: 'FORBIDDEN' }, 'application/problem+json'));

    expect(await api.get(event.id)).toEqual({ ok: false, status: 403, code: 'FORBIDDEN' });
  });

  it('reports an unknown event as not found', async () => {
    const { api } = apiWith(json(404, { code: 'NOT_FOUND' }, 'application/problem+json'));

    expect(await api.get(event.id)).toEqual({ ok: false, status: 404, code: 'NOT_FOUND' });
  });

  it('lists the upcoming events with GET /api/events and the paging and community parameters', async () => {
    const page = { items: [event], page: 1, size: 20, totalItems: 21 };
    const { api, sent } = apiWith(json(200, page));

    const result = await api.list({ communityId: event.communityId, page: 1, size: 20 });

    expect(result).toEqual({ ok: true, page });
    expect(sent().method).toBe('GET');
    expect(new URL(sent().url).pathname).toBe('/api/events');
    expect(new URL(sent().url).searchParams.get('communityId')).toBe(event.communityId);
    expect(new URL(sent().url).searchParams.get('page')).toBe('1');
    expect(new URL(sent().url).searchParams.get('size')).toBe('20');
  });

  it('lists without a community when none is given', async () => {
    const { api, sent } = apiWith(json(200, { items: [], page: 0, size: 50, totalItems: 0 }));

    await api.list({});

    expect(new URL(sent().url).searchParams.has('communityId')).toBe(false);
  });

  it('reports a community that is not the own one as forbidden when listing', async () => {
    const { api } = apiWith(json(403, { code: 'FORBIDDEN' }, 'application/problem+json'));

    expect(await api.list({ communityId: event.communityId })).toEqual({ ok: false, status: 403, code: 'FORBIDDEN' });
  });

  it('updates an event with PUT /api/events/{eventId} sending the version', async () => {
    const { api, sent } = apiWith(json(200, { ...event, version: 1 }));
    const update = { version: 0, title: 'Penitencial', roomId: event.roomId, date: event.date, readings: 'Salmo 51' };

    const result = await api.update(event.id, update);

    expect(result).toEqual({ ok: true, event: { ...event, version: 1 } });
    expect(sent().method).toBe('PUT');
    expect(new URL(sent().url).pathname).toBe(`/api/events/${event.id}`);
    expect(new URL(sent().url).searchParams.has('scope')).toBe(false);
    expect(await sent().json()).toEqual(update);
  });

  it('sends the scope of an update when given', async () => {
    const { api, sent } = apiWith(json(200, event));

    await api.update(event.id, { version: 0, title: 'Palabra' }, 'SERIES');

    expect(new URL(sent().url).searchParams.get('scope')).toBe('SERIES');
  });

  it('reports a concurrent modification of an update', async () => {
    const { api } = apiWith(json(409, { code: 'CONCURRENT_MODIFICATION' }, 'application/problem+json'));

    expect(await api.update(event.id, { version: 0, title: 'Palabra' })).toEqual({
      ok: false,
      status: 409,
      code: 'CONCURRENT_MODIFICATION',
    });
  });

  it('reports every field error of a rejected update', async () => {
    const { api } = apiWith(
      json(
        422,
        { code: 'VALIDATION_FAILED', errors: [{ field: 'date', code: 'DAY_NOT_ALLOWED' }] },
        'application/problem+json',
      ),
    );

    expect(await api.update(event.id, { version: 0, title: 'Palabra' })).toEqual({
      ok: false,
      status: 422,
      code: 'VALIDATION_FAILED',
      fieldErrors: [{ field: 'date', code: 'DAY_NOT_ALLOWED' }],
    });
  });

  it('deletes an event with DELETE /api/events/{eventId}', async () => {
    const { api, sent } = apiWith(new Response(null, { status: 204 }));

    const result = await api.remove(event.id);

    expect(result).toEqual({ ok: true });
    expect(sent().method).toBe('DELETE');
    expect(new URL(sent().url).pathname).toBe(`/api/events/${event.id}`);
  });

  it('sends the scope of a deletion when given', async () => {
    const { api, sent } = apiWith(new Response(null, { status: 204 }));

    await api.remove(event.id, 'SERIES');

    expect(new URL(sent().url).searchParams.get('scope')).toBe('SERIES');
  });

  it('reports an event that cannot be deleted by the caller', async () => {
    const { api } = apiWith(json(403, { code: 'FORBIDDEN' }, 'application/problem+json'));

    expect(await api.remove(event.id)).toEqual({ ok: false, status: 403, code: 'FORBIDDEN' });
  });

  it('reports an event that does not exist when deleting', async () => {
    const { api } = apiWith(json(404, { code: 'NOT_FOUND' }, 'application/problem+json'));

    expect(await api.remove(event.id)).toEqual({ ok: false, status: 404, code: 'NOT_FOUND' });
  });
});
