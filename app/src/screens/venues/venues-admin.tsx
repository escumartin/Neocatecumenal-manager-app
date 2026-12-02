import { useState } from 'react';
import { FlatList, RefreshControl, View } from 'react-native';
import { ListRow, rowPosition } from '@/components/ui/list-row';
import { ListSection, ListSectionFooter } from '@/components/ui/list-section';
import { StateView } from '@/components/ui/state-view';
import { Text } from '@/components/ui/text';
import { usePullToRefresh } from '@/hooks/navigation/use-pull-to-refresh';
import { useCurrentUser } from '@/hooks/session/use-current-user';
import { useVenues } from '@/hooks/venues/use-venues';
import { messageForVenuesFailure, venuesText } from '@/i18n/es/venues';
import type { Venue, VenuesApi } from '@/lib/api/venues-api';
import { confirmDestructive } from '@/lib/confirm';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';
import { DeactivateConfirmation } from './deactivate-confirmation';
import { VenueNameForm } from './venue-name-form';

type Props = {
  api?: VenuesApi;
};

export function VenuesAdminScreen({ api }: Props) {
  const { user, isAdministrator } = useCurrentUser();
  const { status, venues, reload, create, rename, deactivate } = useVenues(api, isAdministrator);
  const { refreshing, onRefresh } = usePullToRefresh(reload);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [pendingDeactivation, setPendingDeactivation] = useState<Venue | null>(null);
  const [deactivating, setDeactivating] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  if (user === null) {
    return (
      <View className="flex-1 bg-background p-4">
        <StateView kind="loading" message={venuesText.loading} />
      </View>
    );
  }

  if (!isAdministrator) {
    return (
      <View className="flex-1 bg-background p-4">
        <StateView kind="error" message={venuesText.forbidden} />
      </View>
    );
  }

  async function deactivateVenue(venue: Venue) {
    try {
      const result = await deactivate(venue.id);
      setMessage(result.ok ? null : messageForVenuesFailure(result));
      if (result.ok) {
        hapticSuccess();
      } else {
        hapticFailure();
      }
    } catch {
      hapticFailure();
      setMessage(venuesText.errors.UNKNOWN);
    }
  }

  async function confirmDeactivation() {
    if (!pendingDeactivation) {
      return;
    }
    setDeactivating(true);
    await deactivateVenue(pendingDeactivation);
    setDeactivating(false);
    setPendingDeactivation(null);
  }

  function requestDeactivation(venue: Venue) {
    const shownNatively = confirmDestructive({
      title: venuesText.deactivate.title(venue.name),
      message: venuesText.deactivate.warning,
      confirmLabel: venuesText.deactivate.confirm,
      cancelLabel: venuesText.deactivate.cancel,
      onConfirm: () => void deactivateVenue(venue),
    });
    if (!shownNatively) {
      setPendingDeactivation(venue);
    }
  }

  async function submitRename(venue: Venue, name: string) {
    const result = await rename(venue.id, name);
    if (result.ok) {
      setEditingId(null);
    }
    return result;
  }

  const header = (
    <View className="gap-4 pb-4">
      <VenueNameForm
        label={venuesText.add.name}
        submitLabel={venuesText.add.submit}
        submittingLabel={venuesText.add.submitting}
        chooseKind
        clearOnSuccess
        onSubmit={(name, kind) => create(kind, name)}
      />
      {message ? (
        <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
          {`⚠ ${message}`}
        </Text>
      ) : null}
      {status === 'loading' && !refreshing ? <StateView kind="loading" message={venuesText.loading} /> : null}
      {status === 'error' ? (
        <StateView kind="error" message={venuesText.loadError} retryLabel={venuesText.retry} onRetry={() => void reload()} />
      ) : null}
    </View>
  );

  return (
    <>
      <FlatList
        testID="venues-list"
        className="flex-1 bg-background"
        contentContainerClassName="p-4"
        contentInsetAdjustmentBehavior="automatic"
        keyboardShouldPersistTaps="handled"
        refreshControl={<RefreshControl refreshing={refreshing} onRefresh={() => void onRefresh()} />}
        data={venues}
        keyExtractor={(venue) => venue.id}
        ListHeaderComponent={header}
        ListEmptyComponent={
          status === 'ready' ? (
            <StateView kind="empty" icon="building.2" message={venuesText.empty} />
          ) : undefined
        }
        ListFooterComponent={
          venues.length > 0 ? <ListSectionFooter className="pt-2">{venuesText.deactivateTip}</ListSectionFooter> : undefined
        }
        renderItem={({ item: venue, index }) =>
          editingId === venue.id ? (
            <View className="my-2 gap-4">
              <View className="rounded-lg border-hairline border-border bg-card p-4">
                <VenueNameForm
                  label={venuesText.rename.name}
                  submitLabel={venuesText.rename.save}
                  submittingLabel={venuesText.rename.saving}
                  initialName={venue.name}
                  cancelLabel={venuesText.rename.cancel}
                  onCancel={() => setEditingId(null)}
                  onSubmit={(name) => submitRename(venue, name)}
                />
              </View>
              <ListSection>
                <ListRow destructive title={venuesText.deactivate.action} onPress={() => requestDeactivation(venue)} />
              </ListSection>
            </View>
          ) : (
            <ListRow
              title={venue.name}
              subtitle={venuesText.kind[venue.kind]}
              position={rowPosition(index, venues.length)}
              onPress={() => setEditingId(venue.id)}
              accessibilityHint={venuesText.deactivateHint}
              onLongPress={() => requestDeactivation(venue)}
              accessibilityActions={[{ name: 'deactivate', label: venuesText.deactivate.actionFor(venue.name) }]}
              onAccessibilityAction={(event) => {
                if (event.nativeEvent.actionName === 'deactivate') {
                  requestDeactivation(venue);
                }
              }}
            />
          )
        }
      />
      {pendingDeactivation ? (
        <DeactivateConfirmation
          name={pendingDeactivation.name}
          busy={deactivating}
          onConfirm={() => void confirmDeactivation()}
          onCancel={() => setPendingDeactivation(null)}
        />
      ) : null}
    </>
  );
}
