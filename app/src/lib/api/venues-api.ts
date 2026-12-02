import type { components } from '@/api/schema';
import type { ApiClient } from './client';

export type Venue = components['schemas']['Venue'];
export type VenueKind = components['schemas']['VenueKind'];
export type VenueFieldError = components['schemas']['ValidationProblem']['errors'][number];

export type VenuesFailure = {
  ok: false;
  status: number;
  code?: string;
  fieldErrors?: VenueFieldError[];
  activeBookings?: number;
};

export type ListVenuesResult = { ok: true; venues: Venue[] } | { ok: false; status: number };
export type VenueResult = { ok: true; venue: Venue } | VenuesFailure;
export type DeactivateVenueResult = { ok: true } | VenuesFailure;

export type VenuesApi = {
  list: () => Promise<ListVenuesResult>;
  create: (kind: VenueKind, name: string) => Promise<VenueResult>;
  rename: (venueId: string, name: string) => Promise<VenueResult>;
  deactivate: (venueId: string) => Promise<DeactivateVenueResult>;
};

function failure(error: unknown, response: Response): VenuesFailure {
  const problem = error as { code?: string; errors?: VenueFieldError[]; activeBookings?: number } | undefined;
  return {
    ok: false,
    status: response.status,
    ...(problem?.code ? { code: problem.code } : {}),
    ...(problem?.errors ? { fieldErrors: problem.errors } : {}),
    ...(problem?.activeBookings !== undefined ? { activeBookings: problem.activeBookings } : {}),
  };
}

export function createVenuesApi(client: ApiClient): VenuesApi {
  return {
    async list() {
      const { data, response } = await client.GET('/api/venues');
      return data ? { ok: true, venues: data } : { ok: false, status: response.status };
    },
    async create(kind, name) {
      const { data, error, response } = await client.POST('/api/venues', { body: { kind, name } });
      return data ? { ok: true, venue: data } : failure(error, response);
    },
    async rename(venueId, name) {
      const { data, error, response } = await client.PUT('/api/venues/{venueId}', {
        params: { path: { venueId } },
        body: { name },
      });
      return data ? { ok: true, venue: data } : failure(error, response);
    },
    async deactivate(venueId) {
      const { error, response } = await client.POST('/api/venues/{venueId}/deactivation', {
        params: { path: { venueId } },
      });
      return response.ok ? { ok: true } : failure(error, response);
    },
  };
}
