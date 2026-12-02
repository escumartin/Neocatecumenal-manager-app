import { useState } from 'react';
import { RefreshControl, ScrollView, View } from 'react-native';
import { Button } from '@/components/ui/button';
import { ListRow } from '@/components/ui/list-row';
import { ListSection } from '@/components/ui/list-section';
import { StateView } from '@/components/ui/state-view';
import { Text } from '@/components/ui/text';
import { useDeleteEvent } from '@/hooks/events/use-delete-event';
import { useEvent } from '@/hooks/events/use-event';
import { usePullToRefresh } from '@/hooks/navigation/use-pull-to-refresh';
import { useCurrentUser } from '@/hooks/session/use-current-user';
import { eventsText, messageForEventFailure } from '@/i18n/es/events';
import { eventsApi } from '@/lib/api';
import { formatMoment } from '@/lib/events/format-moment';
import { formatPrice } from '@/lib/events/format-price';
import type { AgendaEvent, EditScope, EventsApi } from '@/lib/api/events-api';
import { BookingStatusBadge } from '@/screens/bookings/booking-status-badge';
import { DeleteEventDialog } from './delete-event-dialog';

type Props = {
  eventId: string;
  api?: EventsApi;
  onEdit?: (event: AgendaEvent) => void;
  onDeleted?: () => void;
};

function Problem({ message }: { message: string }) {
  return (
    <View className="flex-1 bg-background p-4">
      <StateView kind="error" message={message} />
    </View>
  );
}

function placeLabel(event: AgendaEvent): string {
  if (event.place) {
    return event.place.name;
  }
  return event.roomId ? eventsText.detail.placeUnavailable : eventsText.detail.noPlace;
}

export function EventScreen({ eventId, api = eventsApi, onEdit, onDeleted }: Props) {
  const { user } = useCurrentUser();
  const { status, event, reload } = useEvent(eventId, api, user !== null);
  const { refreshing, onRefresh } = usePullToRefresh(reload);
  const { deleting, remove } = useDeleteEvent(api);
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [deleteProblem, setDeleteProblem] = useState<string | null>(null);
  const [deleteScope, setDeleteScope] = useState<EditScope>('OCCURRENCE');

  async function confirmDelete() {
    setDeleteProblem(null);
    try {
      const result = await remove(eventId, deleteScope);
      if (result === null) {
        return;
      }
      if (result.ok) {
        setConfirmingDelete(false);
        onDeleted?.();
      } else {
        setDeleteProblem(messageForEventFailure(result));
      }
    } catch {
      setDeleteProblem(eventsText.errors.UNKNOWN);
    }
  }

  if (user === null || (status === 'loading' && event === null)) {
    return (
      <View className="flex-1 bg-background p-4">
        <StateView kind="loading" message={eventsText.detail.loading} />
      </View>
    );
  }

  if (status === 'forbidden') {
    return <Problem message={eventsText.detail.forbidden} />;
  }

  if (status === 'notFound') {
    return <Problem message={eventsText.detail.notFound} />;
  }

  if (status === 'error' || event === null) {
    return (
      <View className="flex-1 bg-background p-4">
        <StateView
          kind="error"
          message={eventsText.detail.loadError}
          retryLabel={eventsText.detail.retry}
          onRetry={() => void reload()}
        />
      </View>
    );
  }

  return (
    <>
      <ScrollView
        testID="event-scroll"
        className="flex-1 bg-background"
        contentContainerClassName="gap-6 p-4"
        contentInsetAdjustmentBehavior="automatic"
        refreshControl={<RefreshControl refreshing={refreshing} onRefresh={() => void onRefresh()} />}
      >
        <Text variant="title">{event.title}</Text>
        <ListSection>
          <ListRow title={eventsText.detail.type} subtitle={eventsText.types[event.type]} />
          <ListRow title={eventsText.detail.whenLabel} subtitle={formatMoment(event)} />
          <ListRow title={eventsText.detail.place} subtitle={placeLabel(event)} />
          {event.bookingStatus ? (
            <ListRow title={eventsText.detail.statusLabel}>
              <BookingStatusBadge status={event.bookingStatus} />
            </ListRow>
          ) : null}
          {event.bookingRejectionReason ? (
            <ListRow title={eventsText.detail.rejectionReason} subtitle={event.bookingRejectionReason} />
          ) : null}
          {event.readings ? <ListRow title={eventsText.detail.readings} subtitle={event.readings} /> : null}
          {event.body ? <ListRow title={eventsText.detail.body} subtitle={event.body} /> : null}
          {event.price ? <ListRow title={eventsText.detail.price} subtitle={formatPrice(event.price)} /> : null}
        </ListSection>
        {event.canManage ? (
          <View className="gap-3">
            {onEdit ? (
              <Button accessibilityLabel={eventsText.detail.edit} onPress={() => onEdit(event)}>
                <Text>{eventsText.detail.edit}</Text>
              </Button>
            ) : null}
            <Button
              variant="destructive"
              accessibilityLabel={eventsText.detail.delete}
              onPress={() => {
                setDeleteProblem(null);
                setConfirmingDelete(true);
              }}
            >
              <Text>{eventsText.detail.delete}</Text>
            </Button>
          </View>
        ) : null}
      </ScrollView>
      {confirmingDelete ? (
        <DeleteEventDialog
          eventTitle={event.title}
          busy={deleting}
          problem={deleteProblem}
          inSeries={event.seriesId !== undefined}
          scope={deleteScope}
          onScopeChange={setDeleteScope}
          onConfirm={() => void confirmDelete()}
          onDismiss={() => setConfirmingDelete(false)}
        />
      ) : null}
    </>
  );
}
