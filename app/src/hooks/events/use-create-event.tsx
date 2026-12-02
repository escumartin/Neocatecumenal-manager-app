import { useCallback } from 'react';
import { useSingleFlight } from '@/hooks/use-single-flight';
import { eventsApi } from '@/lib/api';
import type { CreateEventInput, EventResult, EventsApi } from '@/lib/api/events-api';

export function useCreateEvent(api: EventsApi = eventsApi) {
  const { pending, run } = useSingleFlight();

  const create = useCallback(
    (input: CreateEventInput): Promise<EventResult | null> => run(() => api.create(input)),
    [api, run],
  );

  return { submitting: pending, create };
}
