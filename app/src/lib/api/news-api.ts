import type { components } from '@/api/schema';
import type { ApiClient } from './client';

export type NewsSummary = components['schemas']['NewsSummary'];
export type NewsDetail = components['schemas']['News'];
export type NewsAuthor = components['schemas']['NewsAuthor'];
export type NewsPage = components['schemas']['NewsPage'];

export type CreateNewsInput = components['schemas']['CreateNews'];
export type UpdateNewsInput = components['schemas']['UpdateNews'];
export type NewsFieldError = components['schemas']['ValidationProblem']['errors'][number];

export type NewsFailure = { ok: false; status: number; code?: string; fieldErrors?: NewsFieldError[] };

export type NewsPageResult = { ok: true; page: NewsPage } | NewsFailure;
export type NewsResult = { ok: true; news: NewsDetail } | NewsFailure;

export type NewsDeletionResult = { ok: true } | NewsFailure;

export type ListNewsQuery = {
  page?: number;
  size?: number;
  authorKind?: components['schemas']['NewsAuthorKind'];
  authorCommunityId?: string;
};

export type NewsApi = {
  list: (query: ListNewsQuery) => Promise<NewsPageResult>;
  get: (newsId: string) => Promise<NewsResult>;
  publish: (input: CreateNewsInput) => Promise<NewsResult>;
  update: (newsId: string, input: UpdateNewsInput) => Promise<NewsResult>;
  remove: (newsId: string) => Promise<NewsDeletionResult>;
};

function failure(error: unknown, response: Response): NewsFailure {
  const problem = error as { code?: string; errors?: NewsFieldError[] } | undefined;
  return {
    ok: false,
    status: response.status,
    ...(problem?.code ? { code: problem.code } : {}),
    ...(problem?.errors ? { fieldErrors: problem.errors } : {}),
  };
}

export function createNewsApi(client: ApiClient): NewsApi {
  return {
    async list(query) {
      const { data, error, response } = await client.GET('/api/news', { params: { query } });
      return data ? { ok: true, page: data } : failure(error, response);
    },
    async get(newsId) {
      const { data, error, response } = await client.GET('/api/news/{newsId}', {
        params: { path: { newsId } },
      });
      return data ? { ok: true, news: data } : failure(error, response);
    },
    async publish(input) {
      const { data, error, response } = await client.POST('/api/news', { body: input });
      return data ? { ok: true, news: data } : failure(error, response);
    },
    async update(newsId, input) {
      const { data, error, response } = await client.PUT('/api/news/{newsId}', {
        params: { path: { newsId } },
        body: input,
      });
      return data ? { ok: true, news: data } : failure(error, response);
    },
    async remove(newsId) {
      const { error, response } = await client.DELETE('/api/news/{newsId}', {
        params: { path: { newsId } },
      });
      return response.ok ? { ok: true } : failure(error, response);
    },
  };
}
