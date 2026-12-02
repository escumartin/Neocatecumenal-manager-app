import type { components } from '@/api/schema';
import type { ApiClient } from './client';

export type AgendaEvent = components['schemas']['Event'];
export type EventType = components['schemas']['EventType'];
export type EditScope = components['schemas']['EditScope'];
export type CreateEventInput = components['schemas']['CreateEvent'];
export type UpdateEventInput = components['schemas']['UpdateEvent'];
export type EventPage = components['schemas']['EventPage'];
export type EventFieldError = components['schemas']['ValidationProblem']['errors'][number];
export type EventConflict = NonNullable<components['schemas']['RoomOccupiedProblem']['conflicts']>[number];

export type EventFailure = {
  ok: false;
  status: number;
  code?: string;
  fieldErrors?: EventFieldError[];
  conflicts?: EventConflict[];
  existingEventId?: string;
  occupiedDays?: string[];
};

export type EventResult = { ok: true; event: AgendaEvent } | EventFailure;
export type EventPageResult = { ok: true; page: EventPage } | EventFailure;
export type EventDeletionResult = { ok: true } | EventFailure;

export type ListEventsQuery = { communityId?: string; page?: number; size?: number };

export type EventsApi = {
  create: (input: CreateEventInput) => Promise<EventResult>;
  get: (eventId: string) => Promise<EventResult>;
  list: (query: ListEventsQuery) => Promise<EventPageResult>;
  update: (eventId: string, input: UpdateEventInput, scope?: EditScope) => Promise<EventResult>;
  remove: (eventId: string, scope?: EditScope) => Promise<EventDeletionResult>;
};

function failure(error: unknown, response: Response): EventFailure {
  const problem = error as
    | {
        code?: string;
        errors?: EventFieldError[];
        conflicts?: EventConflict[];
        existingEventId?: string;
        occupiedDays?: string[];
      }
    | undefined;
  return {
    ok: false,
    status: response.status,
    ...(problem?.code ? { code: problem.code } : {}),
    ...(problem?.errors ? { fieldErrors: problem.errors } : {}),
    ...(problem?.conflicts ? { conflicts: problem.conflicts } : {}),
    ...(problem?.existingEventId ? { existingEventId: problem.existingEventId } : {}),
    ...(problem?.occupiedDays ? { occupiedDays: problem.occupiedDays } : {}),
  };
}

export function createEventsApi(client: ApiClient): EventsApi {
  return {
    async create(input) {
      const { data, error, response } = await client.POST('/api/events', { body: input });
      return data ? { ok: true, event: data } : failure(error, response);
    },
    async get(eventId) {
      const { data, error, response } = await client.GET('/api/events/{eventId}', {
        params: { path: { eventId } },
      });
      return data ? { ok: true, event: data } : failure(error, response);
    },
    async list(query) {
      const { data, error, response } = await client.GET('/api/events', { params: { query } });
      return data ? { ok: true, page: data } : failure(error, response);
    },
    async update(eventId, input, scope) {
      const { data, error, response } = await client.PUT('/api/events/{eventId}', {
        params: { path: { eventId }, query: scope ? { scope } : {} },
        body: input,
      });
      return data ? { ok: true, event: data } : failure(error, response);
    },
    async remove(eventId, scope) {
      const { error, response } = await client.DELETE('/api/events/{eventId}', {
        params: { path: { eventId }, query: scope ? { scope } : {} },
      });
      return response.ok ? { ok: true } : failure(error, response);
    },
  };
}
