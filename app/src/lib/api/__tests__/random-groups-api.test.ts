import { createApiClient } from '../client';
import { createRandomGroupsApi } from '../random-groups-api';

const groups = [
  { number: 2, members: [{ givenName: 'Ana', surnames: 'Pérez' }] },
  { number: 1, members: [] },
];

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
  return {
    api: createRandomGroupsApi(client),
    request: () => fetch.mock.calls[0][0] as Request,
  };
}

describe('random groups api', () => {
  it('draws from POST /api/random-groups with only the group count', async () => {
    const { api, request } = apiWith(json(200, { groups }));

    const result = await api.draw(2);

    expect(result).toEqual({ ok: true, groups });
    expect(request().method).toBe('POST');
    expect(request().url).toBe('http://localhost/api/random-groups');
    expect(await request().clone().json()).toEqual({ groupCount: 2 });
  });

  it('sends the community when one is given', async () => {
    const { api, request } = apiWith(json(200, { groups }));

    await api.draw(3, 'community-a');

    expect(await request().clone().json()).toEqual({ groupCount: 3, communityId: 'community-a' });
  });

  it('reports the status and the stable code of a refusal', async () => {
    const { api } = apiWith(json(409, { code: 'COMMUNITY_DEACTIVATED' }, 'application/problem+json'));

    expect(await api.draw(2)).toEqual({ ok: false, status: 409, code: 'COMMUNITY_DEACTIVATED' });
  });

  it('reports the field errors of a validation failure', async () => {
    const fieldErrors = [{ field: 'groupCount', code: 'INVALID_FORMAT' }];
    const { api } = apiWith(
      json(422, { code: 'VALIDATION_FAILED', errors: fieldErrors }, 'application/problem+json'),
    );

    expect(await api.draw(2)).toEqual({ ok: false, status: 422, code: 'VALIDATION_FAILED', fieldErrors });
  });
});
