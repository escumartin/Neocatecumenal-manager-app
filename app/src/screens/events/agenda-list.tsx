import { useState } from 'react';
import { FlatList, RefreshControl, View } from 'react-native';
import { Button } from '@/components/ui/button';
import { ListRow } from '@/components/ui/list-row';
import { StateView } from '@/components/ui/state-view';
import { Text } from '@/components/ui/text';
import { useUpcomingEvents } from '@/hooks/events/use-upcoming-events';
import { usePullToRefresh } from '@/hooks/navigation/use-pull-to-refresh';
import { useReloadOnFocus } from '@/hooks/navigation/use-reload-on-focus';
import { useCurrentUser } from '@/hooks/session/use-current-user';
import { bookingsText } from '@/i18n/es/bookings';
import { eventsText } from '@/i18n/es/events';
import { navigationText } from '@/i18n/es/navigation';
import { eventsApi } from '@/lib/api';
import { formatMoment } from '@/lib/events/format-moment';
import type { AgendaEvent, EventsApi } from '@/lib/api/events-api';
import type { CommunitiesApi } from '@/lib/api/communities-api';
import { BookingStatusBadge } from '@/screens/bookings/booking-status-badge';
import { CommunityPicker } from '@/screens/users/community-picker';

type Props = {
  api?: EventsApi;
  communitiesApi?: CommunitiesApi;
  onOpen?: (eventId: string) => void;
  onCreate?: () => void;
};

function rowLabel(event: AgendaEvent): string {
  return eventsText.list.rowLabel({
    type: eventsText.types[event.type],
    title: event.title,
    moment: formatMoment(event),
    place: event.place?.name,
    status: event.bookingStatus ? bookingsText.status[event.bookingStatus] : undefined,
  });
}

export function AgendaListScreen({ api = eventsApi, communitiesApi, onOpen, onCreate }: Props) {
  const { user, isModerator, canChooseCommunity } = useCurrentUser();
  const [communityId, setCommunityId] = useState<string | null>(null);
  const needsCommunity = canChooseCommunity && communityId === null;
  const { status, events, hasMore, reload, refresh, loadMore, loadingMore, loadMoreError } = useUpcomingEvents(api, {
    enabled: user !== null && !needsCommunity,
    communityId,
  });
  useReloadOnFocus(refresh);
  const { refreshing, onRefresh } = usePullToRefresh(reload);

  if (user === null) {
    return (
      <View className="flex-1 bg-background p-4">
        <StateView kind="loading" message={eventsText.list.loading} />
      </View>
    );
  }

  const header = (
    <View className="gap-4">
      <CommunityPicker selectedId={communityId} onSelect={setCommunityId} api={communitiesApi} />
      {needsCommunity ? <StateView kind="empty" icon="calendar" message={eventsText.list.chooseCommunity} /> : null}
      {status === 'loading' && !refreshing ? <StateView kind="loading" message={eventsText.list.loading} /> : null}
      {status === 'error' ? (
        <StateView
          kind="error"
          message={eventsText.list.loadError}
          retryLabel={eventsText.list.retry}
          onRetry={() => void reload()}
        />
      ) : null}
    </View>
  );

  const empty =
    status === 'ready' ? (
      <StateView kind="empty" icon="calendar" message={eventsText.list.empty}>
        {isModerator && onCreate ? (
          <Button accessibilityLabel={navigationText.newEvent} onPress={onCreate}>
            <Text>{navigationText.newEvent}</Text>
          </Button>
        ) : null}
      </StateView>
    ) : undefined;

  const footer = loadingMore ? (
    <StateView kind="loading" message={eventsText.list.loadingMore} />
  ) : loadMoreError ? (
    <StateView
      kind="error"
      message={eventsText.list.loadMoreError}
      retryLabel={eventsText.list.retry}
      onRetry={() => void loadMore()}
    />
  ) : hasMore ? (
    <Button variant="outline" accessibilityLabel={eventsText.list.loadMore} onPress={() => void loadMore()}>
      <Text>{eventsText.list.loadMore}</Text>
    </Button>
  ) : undefined;

  return (
    <FlatList
      testID="agenda-list"
      className="flex-1 bg-background"
      contentContainerClassName="gap-4 p-4"
      contentInsetAdjustmentBehavior="automatic"
      refreshControl={<RefreshControl refreshing={refreshing} onRefresh={() => void onRefresh()} />}
      data={events}
      keyExtractor={(event) => event.id}
      ListHeaderComponent={header}
      ListEmptyComponent={empty}
      ListFooterComponent={footer}
      renderItem={({ item: event }) => (
        <ListRow
          position="only"
          title={event.title}
          accessibilityLabel={rowLabel(event)}
          onPress={() => onOpen?.(event.id)}
        >
          <Text className="text-muted-foreground">{eventsText.types[event.type]}</Text>
          <Text>{formatMoment(event)}</Text>
          {event.place ? <Text>{event.place.name}</Text> : null}
          {event.bookingStatus ? <BookingStatusBadge status={event.bookingStatus} /> : null}
        </ListRow>
      )}
    />
  );
}
