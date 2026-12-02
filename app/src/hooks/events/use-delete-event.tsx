import { useCallback } from 'react';
import { useSingleFlight } from '@/hooks/use-single-flight';
import { eventsApi } from '@/lib/api';
import type { EditScope, EventDeletionResult, EventsApi } from '@/lib/api/events-api';

export function useDeleteEvent(api: EventsApi = eventsApi) {
  const { pending, run } = useSingleFlight();

  const remove = useCallback(
    (eventId: string, scope?: EditScope): Promise<EventDeletionResult | null> => run(() => api.remove(eventId, scope)),
    [api, run],
  );

  return { deleting: pending, remove };
}
