import { useCallback } from 'react';
import { useSingleFlight } from '@/hooks/use-single-flight';
import { eventsApi } from '@/lib/api';
import type { EditScope, EventResult, EventsApi, UpdateEventInput } from '@/lib/api/events-api';

export function useUpdateEvent(api: EventsApi = eventsApi) {
  const { pending, run } = useSingleFlight();

  const update = useCallback(
    (eventId: string, input: UpdateEventInput, scope?: EditScope): Promise<EventResult | null> =>
      run(() => api.update(eventId, input, scope)),
    [api, run],
  );

  return { submitting: pending, update };
}
