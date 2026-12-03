import { createApiClient } from '../client';
import { createNewsApi } from '../news-api';

const summary = {
  id: '6f1c1f1e-0000-4000-8000-000000000081',
  title: 'Misa de fin de curso',
  excerpt: 'El sábado celebramos la misa.',
  publishedAt: '2030-05-13T16:30:00Z',
  author: { kind: 'PARISH' },
  canManage: false,
};

const detail = {
  id: summary.id,
  title: summary.title,
  body: 'El sábado celebramos la misa.',
  publishedAt: summary.publishedAt,
  author: summary.author,
  version: 0,
  canManage: false,
};

function json(status: number, body: unknown) {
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
  return { api: createNewsApi(client), sent: () => fetch.mock.calls[0][0] as Request };
}

describe('news api', () => {
  it('lists the news with GET /api/news and the page query', async () => {
    const page = { items: [summary], page: 1, size: 20, totalItems: 21 };
    const { api, sent } = apiWith(json(200, page));

    const result = await api.list({ page: 1, size: 20 });

    expect(result).toEqual({ ok: true, page });
    expect(sent().method).toBe('GET');
    expect(sent().url).toBe('http://localhost/api/news?page=1&size=20');
  });

  it('reports the status and code when the list fails', async () => {
    const { api } = apiWith(json(422, { code: 'VALIDATION_FAILED' }));

    expect(await api.list({ page: 0, size: 21 })).toEqual({ ok: false, status: 422, code: 'VALIDATION_FAILED' });
  });

  it('gets an item with GET /api/news/{newsId}', async () => {
    const { api, sent } = apiWith(json(200, detail));

    const result = await api.get(detail.id);

    expect(result).toEqual({ ok: true, news: detail });
    expect(sent().url).toBe(`http://localhost/api/news/${detail.id}`);
  });

  it('reports a missing item as 404 with its code', async () => {
    const { api } = apiWith(json(404, { code: 'NOT_FOUND' }));

    expect(await api.get(detail.id)).toEqual({ ok: false, status: 404, code: 'NOT_FOUND' });
  });
});
