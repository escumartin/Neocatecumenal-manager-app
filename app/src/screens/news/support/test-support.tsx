import type { NewsApi, NewsDetail, NewsSummary } from '@/lib/api/news-api';

export const parishNews: NewsSummary = {
  id: '6f1c1f1e-0000-4000-8000-000000000081',
  title: 'Misa de fin de curso',
  excerpt: 'El sábado celebramos la misa de fin de curso en el templo.',
  publishedAt: '2030-05-13T16:30:00Z',
  author: { kind: 'PARISH' },
  canManage: false,
};

export const communityNews: NewsSummary = {
  id: '6f1c1f1e-0000-4000-8000-000000000082',
  title: 'Convivencia de la comunidad',
  excerpt: 'Traed comida para compartir.',
  publishedAt: '2030-05-12T09:00:00Z',
  editedAt: '2030-05-12T10:15:00Z',
  author: { kind: 'COMMUNITY', communityId: '6f1c1f1e-0000-4000-8000-000000000011', communityNumber: 3 },
  canManage: false,
};

export const markupNews: NewsSummary = {
  id: '6f1c1f1e-0000-4000-8000-000000000083',
  title: '<script>alert(1)</script>',
  excerpt: '**negrita** [x](javascript:alert(1)) https://example.test/ruta',
  publishedAt: '2030-05-11T12:00:00Z',
  author: { kind: 'PARISH' },
  canManage: false,
};

export const parishDetail: NewsDetail = {
  id: parishNews.id,
  title: parishNews.title,
  body: 'El sábado celebramos la misa de fin de curso.\nLlegad con tiempo.',
  publishedAt: parishNews.publishedAt,
  author: parishNews.author,
  version: 0,
  canManage: false,
};

export const editedDetail: NewsDetail = {
  id: communityNews.id,
  title: communityNews.title,
  body: 'Traed comida para compartir.',
  publishedAt: communityNews.publishedAt,
  editedAt: communityNews.editedAt,
  author: communityNews.author,
  version: 1,
  canManage: false,
};

export const markupDetail: NewsDetail = {
  id: markupNews.id,
  title: markupNews.title,
  body: '<script>alert(1)</script>\n**negrita**\n[x](javascript:alert(1))\nhttps://example.test/ruta',
  publishedAt: markupNews.publishedAt,
  author: markupNews.author,
  version: 0,
  canManage: false,
};

export function newsPage(items: NewsSummary[], page = 0, totalItems = items.length) {
  return { ok: true as const, page: { items, page, size: 20, totalItems } };
}

export function fakeNewsApi(overrides: Partial<NewsApi> = {}): NewsApi {
  return {
    list: jest.fn().mockResolvedValue(newsPage([parishNews, communityNews])),
    get: jest.fn().mockResolvedValue({ ok: true, news: parishDetail }),
    publish: jest.fn().mockResolvedValue({ ok: true, news: { ...parishDetail, canManage: true } }),
    update: jest.fn().mockResolvedValue({ ok: true, news: { ...parishDetail, version: 1, canManage: true } }),
    remove: jest.fn().mockResolvedValue({ ok: true }),
    ...overrides,
  };
}

export const managedDetail: NewsDetail = { ...editedDetail, canManage: true };
