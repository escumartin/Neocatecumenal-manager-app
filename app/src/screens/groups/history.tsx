import { useState } from 'react';
import { ScrollView } from 'react-native';
import { Button } from '@/components/ui/button';
import { StateView } from '@/components/ui/state-view';
import { Text } from '@/components/ui/text';
import { useUsedDraws } from '@/hooks/groups/use-used-draws';
import { useCurrentUser } from '@/hooks/session/use-current-user';
import { groupsText } from '@/i18n/es/groups';
import type { RandomGroupsApi, UsedRandomGroups } from '@/lib/api/random-groups-api';
import { confirmDestructive } from '@/lib/confirm';
import { localDateOf } from '@/lib/dates';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';
import { CommunityConfirmation } from '@/screens/communities/confirmation';
import { UsedDrawCard } from './used-draw-card';

type Props = {
  api?: Pick<RandomGroupsApi, 'listUsed' | 'deleteUsed'>;
  communityId?: string;
  onBackToGroups?: () => void;
};

function messageOf(failure: { status: number; code?: string }): string {
  if (failure.status === 409 && failure.code === 'COMMUNITY_DEACTIVATED') {
    return groupsText.history.deactivated;
  }
  return failure.status === 404 ? groupsText.history.notFound : groupsText.history.deleteError;
}

export function HistoryScreen({ api, communityId, onBackToGroups }: Props) {
  const { status: sessionStatus, isAdministrator } = useCurrentUser();
  const needsCommunity = isAdministrator && communityId === undefined;
  const { status, draws, reload, remove } = useUsedDraws(
    communityId,
    api,
    sessionStatus === 'authenticated' && !needsCommunity,
  );
  const [confirming, setConfirming] = useState<UsedRandomGroups | null>(null);
  const [working, setWorking] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  async function run(draw: UsedRandomGroups) {
    setWorking(true);
    setMessage(null);
    const result = await remove(draw.id);
    if (result.ok) {
      hapticSuccess();
    } else {
      hapticFailure();
      setMessage(messageOf(result));
    }
    setWorking(false);
    setConfirming(null);
  }

  function request(draw: UsedRandomGroups) {
    setMessage(null);
    const date = localDateOf(draw.markedAt);
    const shownNatively = confirmDestructive({
      title: groupsText.history.confirmTitle(date),
      message: groupsText.history.confirmWarning,
      confirmLabel: groupsText.history.confirm,
      cancelLabel: groupsText.history.cancel,
      onConfirm: () => void run(draw),
    });
    if (!shownNatively) {
      setConfirming(draw);
    }
  }

  return (
    <ScrollView
      testID="history"
      className="flex-1 bg-background"
      contentContainerClassName="gap-4 p-4"
      contentInsetAdjustmentBehavior="automatic"
    >
      {needsCommunity ? (
        <StateView kind="empty" icon="person.3" message={groupsText.history.chooseCommunity}>
          {onBackToGroups ? (
            <Button variant="outline" accessibilityLabel={groupsText.history.backToGroups} onPress={onBackToGroups}>
              <Text>{groupsText.history.backToGroups}</Text>
            </Button>
          ) : null}
        </StateView>
      ) : null}
      {status === 'loading' ? <StateView kind="loading" message={groupsText.history.loading} /> : null}
      {status === 'error' ? (
        <StateView
          kind="error"
          message={groupsText.history.error}
          retryLabel={groupsText.retry}
          onRetry={() => void reload()}
        />
      ) : null}
      {status === 'empty' ? <StateView kind="empty" icon="tray" message={groupsText.history.empty} /> : null}
      {message ? (
        <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
          {`⚠ ${message}`}
        </Text>
      ) : null}
      {status === 'ready'
        ? draws.map((draw) => <UsedDrawCard key={draw.id} draw={draw} busy={working} onDelete={request} />)
        : null}
      {confirming ? (
        <CommunityConfirmation
          title={groupsText.history.confirmTitle(localDateOf(confirming.markedAt))}
          description={groupsText.history.confirmWarning}
          confirmLabel={groupsText.history.confirm}
          cancelLabel={groupsText.history.cancel}
          workingLabel={groupsText.history.working}
          busy={working}
          onConfirm={() => void run(confirming)}
          onCancel={() => setConfirming(null)}
        />
      ) : null}
    </ScrollView>
  );
}
