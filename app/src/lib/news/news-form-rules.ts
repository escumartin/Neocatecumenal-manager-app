import { newsText } from '@/i18n/es/news';
import type { CreateNewsInput, NewsFieldError, UpdateNewsInput } from '@/lib/api/news-api';

export const NEWS_TITLE_MAX_LENGTH = 120;
export const NEWS_BODY_MAX_LENGTH = 4000;
export const PARISH_AUTHOR = 'PARISH';

export type NewsFormField = 'title' | 'body';
export type NewsFormProblemField = NewsFormField | 'author';

export type NewsFormValues = { title: string; body: string; author?: string | null };

export type NewsFormProblem = { field: NewsFormField; code: 'REQUIRED' | 'TOO_LONG' };

export type NewsFailureProblem = { field: NewsFormProblemField | null; message: string };

type FailureLike = { status: number; code?: string; fieldErrors?: NewsFieldError[] };

const AUTHOR_CODES = ['COMMUNITY_REQUIRED', 'COMMUNITY_NOT_FOUND', 'COMMUNITY_DEACTIVATED', 'FIELD_NOT_ALLOWED'];

const FIELD_MESSAGES: Record<NewsFormField, Record<string, string>> = {
  title: { REQUIRED: 'TITLE_REQUIRED', TOO_LONG: 'TITLE_TOO_LONG', INVALID_FORMAT: 'TITLE_INVALID' },
  body: { REQUIRED: 'BODY_REQUIRED', TOO_LONG: 'BODY_TOO_LONG', INVALID_FORMAT: 'BODY_INVALID' },
};

function cleanTitle(value: string): string {
  return value.normalize('NFC').trim();
}

function cleanBody(value: string): string {
  return value.normalize('NFC').replace(/\r\n?/g, '\n').trim();
}

function length(value: string): number {
  return [...value].length;
}

function textProblem(field: NewsFormField, value: string, max: number): NewsFormProblem | null {
  if (value.length === 0) {
    return { field, code: 'REQUIRED' };
  }
  return length(value) > max ? { field, code: 'TOO_LONG' } : null;
}

export function validateNewsForm({ title, body }: NewsFormValues): NewsFormProblem | null {
  return (
    textProblem('title', cleanTitle(title), NEWS_TITLE_MAX_LENGTH) ??
    textProblem('body', cleanBody(body), NEWS_BODY_MAX_LENGTH)
  );
}

function authorFields(author: string | null | undefined): Pick<CreateNewsInput, 'authorKind' | 'communityId'> {
  if (!author) {
    return {};
  }
  return author === PARISH_AUTHOR ? { authorKind: 'PARISH' } : { authorKind: 'COMMUNITY', communityId: author };
}

export function toPublishInput(values: NewsFormValues): CreateNewsInput {
  return { title: cleanTitle(values.title), body: cleanBody(values.body), ...authorFields(values.author) };
}

export function toUpdateInput(values: NewsFormValues, version: number): UpdateNewsInput {
  return { version, title: cleanTitle(values.title), body: cleanBody(values.body) };
}

export function newsFailureProblem(failure: FailureLike): NewsFailureProblem {
  if (failure.code && AUTHOR_CODES.includes(failure.code)) {
    return { field: 'author', message: newsText.form.fieldErrors[failure.code] };
  }
  const first = failure.fieldErrors?.[0];
  if (first?.field === 'title' || first?.field === 'body') {
    const key = FIELD_MESSAGES[first.field][first.code];
    if (key && newsText.form.fieldErrors[key]) {
      return { field: first.field, message: newsText.form.fieldErrors[key] };
    }
  }
  return { field: null, message: newsText.errors[failure.code ?? 'UNKNOWN'] ?? newsText.errors.UNKNOWN };
}

export function problemMessage(problem: NewsFormProblem): string {
  const key = FIELD_MESSAGES[problem.field][problem.code];
  return newsText.form.fieldErrors[key];
}
