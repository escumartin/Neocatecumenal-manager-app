import { createApiClient } from '../client';
import { createVenuesApi } from '../venues-api';

const hotel = { id: '6f1c1f1e-0000-4000-8000-000000000061', kind: 'HOTEL', name: 'Hotel ficticio', active: true };
const restaurant = {
  id: '6f1c1f1e-0000-4000-8000-000000000062',
  kind: 'RESTAURANT',
  name: 'Restaurante ficticio',
  active: true,
};

function json(status: number, body: unknown, type = 'application/json') {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': type } });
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
  return { api: createVenuesApi(client), request: () => fetch.mock.calls[0][0] as Request };
}

describe('venues api', () => {
  it('lists the active hotels and restaurants from GET /api/venues', async () => {
    const { api, request } = apiWith(json(200, [hotel, restaurant]));

    const result = await api.list();

    expect(result).toEqual({ ok: true, venues: [hotel, restaurant] });
    expect(request().method).toBe('GET');
    expect(request().url).toBe('http://localhost/api/venues');
  });

  it('reports the status when the list is refused', async () => {
    const { api } = apiWith(json(500, {}, 'application/problem+json'));

    expect(await api.list()).toEqual({ ok: false, status: 500 });
  });

  it('creates a venue with POST /api/venues', async () => {
    const { api, request } = apiWith(json(201, hotel));

    const result = await api.create('HOTEL', 'Hotel ficticio');

    expect(result).toEqual({ ok: true, venue: hotel });
    expect(request().method).toBe('POST');
    expect(request().url).toBe('http://localhost/api/venues');
    expect(await request().json()).toEqual({ kind: 'HOTEL', name: 'Hotel ficticio' });
  });

  it('reports a repeated name when creating', async () => {
    const { api } = apiWith(json(409, { code: 'VENUE_NAME_TAKEN' }, 'application/problem+json'));

    expect(await api.create('HOTEL', 'Hotel ficticio')).toEqual({
      ok: false,
      status: 409,
      code: 'VENUE_NAME_TAKEN',
    });
  });

  it('reports the field errors of a rejected creation', async () => {
    const { api } = apiWith(
      json(
        422,
        { code: 'VALIDATION_FAILED', errors: [{ field: 'name', code: 'REQUIRED' }] },
        'application/problem+json',
      ),
    );

    expect(await api.create('RESTAURANT', '')).toEqual({
      ok: false,
      status: 422,
      code: 'VALIDATION_FAILED',
      fieldErrors: [{ field: 'name', code: 'REQUIRED' }],
    });
  });

  it('renames a venue with PUT /api/venues/{venueId}', async () => {
    const renamed = { ...hotel, name: 'Hotel nuevo' };
    const { api, request } = apiWith(json(200, renamed));

    const result = await api.rename(hotel.id, 'Hotel nuevo');

    expect(result).toEqual({ ok: true, venue: renamed });
    expect(request().method).toBe('PUT');
    expect(request().url).toBe(`http://localhost/api/venues/${hotel.id}`);
    expect(await request().json()).toEqual({ name: 'Hotel nuevo' });
  });

  it('reports a rename of a venue that is already deactivated', async () => {
    const { api } = apiWith(json(409, { code: 'VENUE_INACTIVE' }, 'application/problem+json'));

    expect(await api.rename(hotel.id, 'Otro')).toEqual({ ok: false, status: 409, code: 'VENUE_INACTIVE' });
  });

  it('deactivates a venue with POST /api/venues/{venueId}/deactivation', async () => {
    const { api, request } = apiWith(new Response(null, { status: 204 }));

    const result = await api.deactivate(hotel.id);

    expect(result).toEqual({ ok: true });
    expect(request().method).toBe('POST');
    expect(request().url).toBe(`http://localhost/api/venues/${hotel.id}/deactivation`);
  });

  it('reports how many active bookings keep a venue from being deactivated', async () => {
    const { api } = apiWith(
      json(409, { code: 'VENUE_HAS_ACTIVE_BOOKINGS', activeBookings: 3 }, 'application/problem+json'),
    );

    expect(await api.deactivate(hotel.id)).toEqual({
      ok: false,
      status: 409,
      code: 'VENUE_HAS_ACTIVE_BOOKINGS',
      activeBookings: 3,
    });
  });

  it('reports a refused deactivation', async () => {
    const { api } = apiWith(json(403, { code: 'FORBIDDEN' }, 'application/problem+json'));

    expect(await api.deactivate(hotel.id)).toEqual({ ok: false, status: 403, code: 'FORBIDDEN' });
  });
});
