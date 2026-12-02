import { useCallback, useEffect, useState } from 'react';
import { venuesApi } from '@/lib/api';
import type { ListVenuesResult, Venue, VenueKind, VenuesApi } from '@/lib/api/venues-api';

export type VenuesStatus = 'idle' | 'loading' | 'ready' | 'error';

type State = { status: VenuesStatus; venues: Venue[] };

function toState(result: ListVenuesResult): State {
  return result.ok ? { status: 'ready', venues: result.venues } : { status: 'error', venues: [] };
}

const FAILED: State = { status: 'error', venues: [] };

export function useVenues(api: VenuesApi = venuesApi, enabled = true) {
  const [state, setState] = useState<State>({ status: enabled ? 'loading' : 'idle', venues: [] });

  useEffect(() => {
    if (!enabled) {
      return;
    }
    let active = true;
    api
      .list()
      .then(toState, () => FAILED)
      .then((next) => {
        if (active) {
          setState(next);
        }
      });
    return () => {
      active = false;
    };
  }, [api, enabled]);

  const reload = useCallback(async () => {
    setState((current) => ({ ...current, status: 'loading' }));
    try {
      setState(toState(await api.list()));
    } catch {
      setState(FAILED);
    }
  }, [api]);

  const create = useCallback(
    async (kind: VenueKind, name: string) => {
      const result = await api.create(kind, name);
      if (result.ok) {
        setState((current) => ({ ...current, venues: [...current.venues, result.venue] }));
      }
      return result;
    },
    [api],
  );

  const rename = useCallback(
    async (venueId: string, name: string) => {
      const result = await api.rename(venueId, name);
      if (result.ok) {
        setState((current) => ({
          ...current,
          venues: current.venues.map((venue) => (venue.id === venueId ? result.venue : venue)),
        }));
      }
      return result;
    },
    [api],
  );

  const deactivate = useCallback(
    async (venueId: string) => {
      const result = await api.deactivate(venueId);
      if (result.ok) {
        setState((current) => ({ ...current, venues: current.venues.filter((venue) => venue.id !== venueId) }));
      }
      return result;
    },
    [api],
  );

  return { status: state.status, venues: state.venues, reload, create, rename, deactivate };
}
