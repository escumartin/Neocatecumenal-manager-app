import { createApiClient } from '../client';
import { createMembersApi, createMyMemberApi } from '../members-api';

const ID = '6f1c1f1e-0000-4000-8000-000000000041';
const COMMUNITY = '6f1c1f1e-0000-4000-8000-000000000031';

function jsonResponse(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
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
  return { api: createMembersApi(client), fetch };
}

function sentRequest(fetch: jest.Mock) {
  return fetch.mock.calls[0][0] as Request;
}

const member = { id: ID, communityId: COMMUNITY, givenName: 'Ana', isResponsible: false };
const contact = { mobile: { shared: true, value: '600000001' }, landline: { shared: false }, email: { shared: false } };

describe('members api', () => {
  it('lists the members of the own community without a query', async () => {
    const { api, fetch } = apiWith(jsonResponse(200, [member]));

    expect(await api.list()).toEqual({ ok: true, members: [member] });
    expect(sentRequest(fetch).url).toBe('http://localhost/api/members');
  });

  it('lists the members of the community an administrator asks for', async () => {
    const { api, fetch } = apiWith(jsonResponse(200, []));

    await api.list(COMMUNITY);

    expect(sentRequest(fetch).url).toBe(`http://localhost/api/members?communityId=${COMMUNITY}`);
  });

  it('reports the status and code of a refused list', async () => {
    const { api } = apiWith(jsonResponse(403, { code: 'FORBIDDEN' }));

    expect(await api.list()).toEqual({ ok: false, status: 403, code: 'FORBIDDEN' });
  });

  it('gets one member', async () => {
    const { api, fetch } = apiWith(jsonResponse(200, member));

    expect(await api.get(ID)).toEqual({ ok: true, member });
    expect(sentRequest(fetch).url).toBe(`http://localhost/api/members/${ID}`);
  });

  it('reports a missing member', async () => {
    const { api } = apiWith(jsonResponse(404, { code: 'NOT_FOUND' }));

    expect(await api.get(ID)).toEqual({ ok: false, status: 404, code: 'NOT_FOUND' });
  });

  it('creates a member with POST /api/members', async () => {
    const { api, fetch } = apiWith(jsonResponse(201, member));
    const input = {
      communityId: COMMUNITY,
      givenName: 'Ana',
      contact,
      onBehalfConsent: { channel: 'VERBAL' as const, noticeGiven: true },
    };

    expect(await api.create(input)).toEqual({ ok: true, member });
    expect(sentRequest(fetch).method).toBe('POST');
    expect(await sentRequest(fetch).json()).toEqual(input);
  });

  it('reports the field errors of a refused creation', async () => {
    const errors = [{ field: 'mobile', code: 'PHONE_INVALID' }];
    const { api } = apiWith(jsonResponse(422, { code: 'VALIDATION_FAILED', errors }));

    expect(await api.create({ communityId: COMMUNITY, givenName: 'Ana' })).toEqual({
      ok: false,
      status: 422,
      code: 'VALIDATION_FAILED',
      fieldErrors: errors,
    });
  });

  it('renames a member with PUT', async () => {
    const { api, fetch } = apiWith(jsonResponse(200, member));

    expect(await api.rename(ID, { givenName: 'Ana', surnames: 'Pérez' })).toEqual({ ok: true, member });
    expect(sentRequest(fetch).method).toBe('PUT');
    expect(sentRequest(fetch).url).toBe(`http://localhost/api/members/${ID}`);
    expect(await sentRequest(fetch).json()).toEqual({ givenName: 'Ana', surnames: 'Pérez' });
  });

  it('changes the contact of a member with PUT .../contact', async () => {
    const { api, fetch } = apiWith(jsonResponse(200, member));

    expect(await api.changeContact(ID, contact)).toEqual({ ok: true, member });
    expect(sentRequest(fetch).method).toBe('PUT');
    expect(sentRequest(fetch).url).toBe(`http://localhost/api/members/${ID}/contact`);
    expect(await sentRequest(fetch).json()).toEqual(contact);
  });
  it('links a member to a user with PUT .../link', async () => {
    const { api, fetch } = apiWith(jsonResponse(200, member));
    const userId = '6f1c1f1e-0000-4000-8000-000000000051';

    expect(await api.link(ID, userId)).toEqual({ ok: true, member });
    expect(sentRequest(fetch).method).toBe('PUT');
    expect(sentRequest(fetch).url).toBe(`http://localhost/api/members/${ID}/link`);
    expect(await sentRequest(fetch).json()).toEqual({ userId });
  });

  it('reports the code of a refused link', async () => {
    const { api } = apiWith(jsonResponse(409, { code: 'USER_ALREADY_LINKED' }));

    expect(await api.link(ID, COMMUNITY)).toEqual({ ok: false, status: 409, code: 'USER_ALREADY_LINKED' });
  });

  it('reports the field errors of a refused link', async () => {
    const errors = [{ field: 'userId', code: 'USER_NOT_IN_COMMUNITY' }];
    const { api } = apiWith(jsonResponse(422, { code: 'VALIDATION_FAILED', errors }));

    expect(await api.link(ID, COMMUNITY)).toEqual({
      ok: false,
      status: 422,
      code: 'VALIDATION_FAILED',
      fieldErrors: errors,
    });
  });

  it('unlinks a member with DELETE .../link', async () => {
    const { api, fetch } = apiWith(new Response(null, { status: 204 }));

    expect(await api.unlink(ID)).toEqual({ ok: true });
    expect(sentRequest(fetch).method).toBe('DELETE');
    expect(sentRequest(fetch).url).toBe(`http://localhost/api/members/${ID}/link`);
  });

  it('reports a refused unlink', async () => {
    const { api } = apiWith(jsonResponse(403, { code: 'FORBIDDEN' }));

    expect(await api.unlink(ID)).toEqual({ ok: false, status: 403, code: 'FORBIDDEN' });
  });

  it('transfers a member with POST .../transfer', async () => {
    const { api, fetch } = apiWith(jsonResponse(200, member));

    expect(await api.transfer(ID, COMMUNITY)).toEqual({ ok: true, member });
    expect(sentRequest(fetch).method).toBe('POST');
    expect(sentRequest(fetch).url).toBe(`http://localhost/api/members/${ID}/transfer`);
    expect(await sentRequest(fetch).json()).toEqual({ communityId: COMMUNITY });
  });

  it('reports the code of a refused transfer', async () => {
    const { api } = apiWith(jsonResponse(409, { code: 'RESPONSIBLE_REQUIRED' }));

    expect(await api.transfer(ID, COMMUNITY)).toEqual({ ok: false, status: 409, code: 'RESPONSIBLE_REQUIRED' });
  });
});

describe('marriage api', () => {
  const SPOUSE = '6f1c1f1e-0000-4000-8000-000000000042';

  it('registers a marriage with PUT .../spouse', async () => {
    const married = { ...member, spouse: { id: SPOUSE, givenName: 'Luis' } };
    const { api, fetch } = apiWith(jsonResponse(200, married));

    expect(await api.registerMarriage(ID, SPOUSE)).toEqual({ ok: true, member: married });
    expect(sentRequest(fetch).method).toBe('PUT');
    expect(sentRequest(fetch).url).toBe(`http://localhost/api/members/${ID}/spouse`);
    expect(await sentRequest(fetch).json()).toEqual({ spouseId: SPOUSE });
  });

  it('reports the code of a refused registration', async () => {
    const { api } = apiWith(jsonResponse(409, { code: 'MEMBER_ALREADY_MARRIED' }));

    expect(await api.registerMarriage(ID, SPOUSE)).toEqual({ ok: false, status: 409, code: 'MEMBER_ALREADY_MARRIED' });
  });

  it('reports the field errors of an invalid spouse', async () => {
    const errors = [{ field: 'spouseId', code: 'SPOUSE_IS_SAME_MEMBER' }];
    const { api } = apiWith(jsonResponse(422, { code: 'VALIDATION_FAILED', errors }));

    expect(await api.registerMarriage(ID, ID)).toEqual({
      ok: false,
      status: 422,
      code: 'VALIDATION_FAILED',
      fieldErrors: errors,
    });
  });

  it('dissolves a marriage with DELETE .../spouse', async () => {
    const { api, fetch } = apiWith(new Response(null, { status: 204 }));

    expect(await api.dissolveMarriage(ID)).toEqual({ ok: true });
    expect(sentRequest(fetch).method).toBe('DELETE');
    expect(sentRequest(fetch).url).toBe(`http://localhost/api/members/${ID}/spouse`);
  });

  it('reports a refused dissolution', async () => {
    const { api } = apiWith(jsonResponse(409, { code: 'MEMBER_NOT_MARRIED' }));

    expect(await api.dissolveMarriage(ID)).toEqual({ ok: false, status: 409, code: 'MEMBER_NOT_MARRIED' });
  });
});

describe('my member api', () => {
  const mine = { member, currentConsents: [] };

  function myApiWith(response: Response) {
    const fetch = jest.fn().mockResolvedValue(response);
    const client = createApiClient({
      baseUrl: 'http://localhost',
      readToken: async () => null,
      onUnauthorized: jest.fn(),
      onPendingStep: jest.fn(),
      fetch,
    });
    return { api: createMyMemberApi(client), fetch };
  }

  it('gets the own member', async () => {
    const { api, fetch } = myApiWith(jsonResponse(200, mine));

    expect(await api.get()).toEqual({ ok: true, myMember: mine });
    expect(sentRequest(fetch).url).toBe('http://localhost/api/me/member');
    expect(sentRequest(fetch).method).toBe('GET');
  });

  it('reports a user without a linked member', async () => {
    const { api } = myApiWith(jsonResponse(409, { code: 'MEMBER_NOT_LINKED' }));

    expect(await api.get()).toEqual({ ok: false, status: 409, code: 'MEMBER_NOT_LINKED' });
  });

  it('replaces the own contact', async () => {
    const { api, fetch } = myApiWith(jsonResponse(200, mine));

    expect(await api.changeContact(contact)).toEqual({ ok: true, myMember: mine });
    expect(sentRequest(fetch).url).toBe('http://localhost/api/me/member/contact');
    expect(sentRequest(fetch).method).toBe('PUT');
    expect(await sentRequest(fetch).json()).toEqual(contact);
  });

  it('reports the field errors of a refused contact', async () => {
    const errors = [{ field: 'mobile', code: 'PHONE_INVALID' }];
    const { api } = myApiWith(jsonResponse(422, { code: 'VALIDATION_FAILED', errors }));

    expect(await api.changeContact(contact)).toEqual({
      ok: false,
      status: 422,
      code: 'VALIDATION_FAILED',
      fieldErrors: errors,
    });
  });
});
