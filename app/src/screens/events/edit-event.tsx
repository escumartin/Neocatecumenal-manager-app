import { View } from 'react-native';
import { StateView } from '@/components/ui/state-view';
import { useEvent } from '@/hooks/events/use-event';
import { useCurrentUser } from '@/hooks/session/use-current-user';
import { eventsText } from '@/i18n/es/events';
import { eventsApi } from '@/lib/api';
import type { AgendaEvent, EventsApi } from '@/lib/api/events-api';
import type { RoomsApi } from '@/lib/api/rooms-api';
import { EventFormScreen } from './event-form';

type Props = {
  eventId: string;
  api?: EventsApi;
  roomsApi?: RoomsApi;
  onSaved?: (event: AgendaEvent) => void;
  onOpenEvent?: (eventId: string) => void;
};

export function EditEventScreen({ eventId, api = eventsApi, roomsApi, onSaved, onOpenEvent }: Props) {
  const { user } = useCurrentUser();
  const { status, event, reload } = useEvent(eventId, api, user !== null);

  if (event !== null && status === 'ready') {
    return <EventFormScreen api={api} roomsApi={roomsApi} event={event} onSaved={onSaved} onOpenEvent={onOpenEvent} />;
  }

  return (
    <View className="flex-1 bg-background p-4">
      {status === 'notFound' ? (
        <StateView kind="error" message={eventsText.detail.notFound} />
      ) : status === 'forbidden' ? (
        <StateView kind="error" message={eventsText.detail.forbidden} />
      ) : status === 'error' ? (
        <StateView
          kind="error"
          message={eventsText.detail.loadError}
          retryLabel={eventsText.detail.retry}
          onRetry={() => void reload()}
        />
      ) : (
        <StateView kind="loading" message={eventsText.detail.loading} />
      )}
    </View>
  );
}
