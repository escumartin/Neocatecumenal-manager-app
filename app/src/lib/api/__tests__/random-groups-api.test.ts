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

    expect(result).toEqual({ ok: true, groups, unevenSizes: false });
    expect(request().method).toBe('POST');
    expect(request().url).toBe('http://localhost/api/random-groups');
    expect(await request().clone().json()).toEqual({ groupCount: 2, keepCouplesTogether: true });
  });

  it('sends the community when one is given', async () => {
    const { api, request } = apiWith(json(200, { groups }));

    await api.draw(3, 'community-a');

    expect(await request().clone().json()).toEqual({ groupCount: 3, communityId: 'community-a', keepCouplesTogether: true });
  });

  it('keeps couples together unless told otherwise', async () => {
    const { api, request } = apiWith(json(200, { groups }));

    await api.draw(2, undefined, false);

    expect(await request().clone().json()).toEqual({ groupCount: 2, keepCouplesTogether: false });
  });

  it('reports uneven sizes, the draw token and the couples of the answer', async () => {
    const coupled = [{ number: 1, members: [{ givenName: 'Ana', marriedWithNext: true }, { givenName: 'Luis' }] }];
    const { api } = apiWith(json(200, { groups: coupled, unevenSizes: true, drawToken: 'token-1' }));

    expect(await api.draw(2)).toEqual({ ok: true, groups: coupled, unevenSizes: true, drawToken: 'token-1' });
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

  describe('mark as used', () => {
    it.each([201, 200])('posts the token to /api/random-groups/used and accepts %s', async (status) => {
      const { api, request } = apiWith(json(status, { id: 'used-1', markedAt: '2026-11-30T10:00:00Z', groups }));

      expect(await api.markUsed('token-1')).toEqual({ ok: true });
      expect(request().method).toBe('POST');
      expect(request().url).toBe('http://localhost/api/random-groups/used');
      expect(await request().clone().json()).toEqual({ drawToken: 'token-1' });
    });

    it('reports the stable code of an expired token', async () => {
      const { api } = apiWith(json(409, { code: 'DRAW_EXPIRED' }, 'application/problem+json'));

      expect(await api.markUsed('token-1')).toEqual({ ok: false, status: 409, code: 'DRAW_EXPIRED' });
    });

    it('reports the status of a refusal without a code', async () => {
      const { api } = apiWith(json(403, {}));

      expect(await api.markUsed('token-1')).toEqual({ ok: false, status: 403 });
    });
  });
  describe('used draws', () => {
    const used = [{ id: 'used-1', markedAt: '2026-11-30T10:00:00Z', groups }];

    it('lists GET /api/random-groups/used without a community for a moderator', async () => {
      const { api, request } = apiWith(json(200, used));

      expect(await api.listUsed()).toEqual({ ok: true, draws: used });
      expect(request().method).toBe('GET');
      expect(request().url).toBe('http://localhost/api/random-groups/used');
    });

    it('sends the community when one is given', async () => {
      const { api, request } = apiWith(json(200, used));

      await api.listUsed('community-a');

      expect(request().url).toBe('http://localhost/api/random-groups/used?communityId=community-a');
    });

    it('reports the status and code of a refused list', async () => {
      const { api } = apiWith(json(403, {}));

      expect(await api.listUsed()).toEqual({ ok: false, status: 403 });
    });

    it('deletes DELETE /api/random-groups/used/{id}', async () => {
      const { api, request } = apiWith(new Response(null, { status: 204 }));

      expect(await api.deleteUsed('used-1')).toEqual({ ok: true });
      expect(request().method).toBe('DELETE');
      expect(request().url).toBe('http://localhost/api/random-groups/used/used-1');
    });

    it('reports the stable code of a refused delete', async () => {
      const { api } = apiWith(json(409, { code: 'COMMUNITY_DEACTIVATED' }, 'application/problem+json'));

      expect(await api.deleteUsed('used-1')).toEqual({ ok: false, status: 409, code: 'COMMUNITY_DEACTIVATED' });
    });
  });

  describe('member used draws', () => {
    const memberDraws = [{ markedAt: '2026-11-30T10:00:00Z', groupNumber: 2, companions: [{ givenName: 'Ana' }] }];

    it('reads GET /api/members/{memberId}/used-random-groups', async () => {
      const { api, request } = apiWith(json(200, memberDraws));

      expect(await api.exportMemberUsed('member-1')).toEqual({ ok: true, draws: memberDraws });
      expect(request().method).toBe('GET');
      expect(request().url).toBe('http://localhost/api/members/member-1/used-random-groups');
    });

    it('reports the stable code of a refusal', async () => {
      const { api } = apiWith(json(409, { code: 'COMMUNITY_DEACTIVATED' }, 'application/problem+json'));

      expect(await api.exportMemberUsed('member-1')).toEqual({ ok: false, status: 409, code: 'COMMUNITY_DEACTIVATED' });
    });
  });
});
