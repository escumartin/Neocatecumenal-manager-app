import { useState } from 'react';
import { ScrollView } from 'react-native';
import { Button } from '@/components/ui/button';
import { Stepper } from '@/components/ui/stepper';
import { SwitchRow } from '@/components/ui/switch-row';
import { StateView } from '@/components/ui/state-view';
import { Text } from '@/components/ui/text';
import { useRandomGroups } from '@/hooks/groups/use-random-groups';
import { groupsText } from '@/i18n/es/groups';
import { useCurrentUser } from '@/hooks/session/use-current-user';
import type { CommunitiesApi } from '@/lib/api/communities-api';
import type { RandomGroupsApi } from '@/lib/api/random-groups-api';
import {
  decrementGroupCount,
  GROUP_COUNT_MAX,
  GROUP_COUNT_MIN,
  incrementGroupCount,
  INITIAL_GROUP_COUNT,
} from '@/lib/groups/group-count';
import { CommunityPicker } from '@/screens/users/community-picker';
import { GroupCard } from './group-card';
import { ResultActions } from './result-actions';

type Props = {
  api?: RandomGroupsApi;
  communitiesApi?: CommunitiesApi;
  initialCommunityId?: string;
  onOpenHistory?: (communityId?: string) => void;
};

export function GroupsScreen({ api, communitiesApi, initialCommunityId, onOpenHistory }: Props) {
  const { status: sessionStatus, canChooseCommunity, isModerator } = useCurrentUser();
  const [chosen, setChosen] = useState<string | null>(initialCommunityId ?? null);
  const [count, setCount] = useState(INITIAL_GROUP_COUNT);
  const [keepCouples, setKeepCouples] = useState(true);
  const communityId = canChooseCommunity ? (chosen ?? undefined) : undefined;
  const needsChoice = canChooseCommunity && chosen === null;
  const { status, groups, unevenSizes, drawToken, generate, redraw } = useRandomGroups(communityId, api, sessionStatus === 'authenticated');
  const ordered = [...groups].sort((first, second) => first.number - second.number);

  return (
    <ScrollView
      testID="groups"
      className="flex-1 bg-background"
      contentContainerClassName="gap-4 p-4"
      contentInsetAdjustmentBehavior="automatic"
    >
      {canChooseCommunity ? <CommunityPicker selectedId={chosen} onSelect={setChosen} api={communitiesApi} /> : null}
      {needsChoice ? <Text>{groupsText.chooseCommunity}</Text> : null}
      <Stepper
        label={groupsText.countLabel}
        value={count}
        min={GROUP_COUNT_MIN}
        max={GROUP_COUNT_MAX}
        decrementLabel={groupsText.decrease}
        incrementLabel={groupsText.increase}
        minimumHint={groupsText.minimumReached(GROUP_COUNT_MIN)}
        maximumHint={groupsText.maximumReached(GROUP_COUNT_MAX)}
        onIncrement={() => setCount(incrementGroupCount)}
        onDecrement={() => setCount(decrementGroupCount)}
      />
      <SwitchRow label={groupsText.keepCouples} value={keepCouples} onValueChange={setKeepCouples} />
      <Button
        accessibilityLabel={groupsText.generate}
        disabled={needsChoice}
        onPress={() => void generate(count, keepCouples)}
      >
        <Text>{groupsText.generate}</Text>
      </Button>
      {isModerator && onOpenHistory ? (
        <Button
          variant="outline"
          accessibilityLabel={groupsText.history.open}
          disabled={needsChoice}
          onPress={() => onOpenHistory(communityId)}
        >
          <Text>{groupsText.history.open}</Text>
        </Button>
      ) : null}
      {status === 'loading' ? <StateView kind="loading" message={groupsText.loading} /> : null}
      {status === 'error' ? (
        <StateView
          kind="error"
          message={groupsText.error}
          retryLabel={groupsText.retry}
          onRetry={() => void redraw()}
        />
      ) : null}
      {status === 'deactivated' ? <StateView kind="empty" icon="person.3" message={groupsText.deactivated} /> : null}
      {status === 'forbidden' ? <StateView kind="empty" icon="key" message={groupsText.forbidden} /> : null}
      {status === 'empty' ? <StateView kind="empty" icon="person.2" message={groupsText.noMembers} /> : null}
      {status === 'ready' ? (
        <>
          <Button variant="outline" accessibilityLabel={groupsText.redraw} onPress={() => void redraw()}>
            <Text>{groupsText.redraw}</Text>
          </Button>
          {unevenSizes ? (
            <Text role="status" accessibilityLiveRegion="polite">
              {groupsText.unevenSizes}
            </Text>
          ) : null}
          <ResultActions groups={groups} drawToken={drawToken} api={api} />
          {ordered.map((group) => (
            <GroupCard key={group.number} group={group} />
          ))}
        </>
      ) : null}
    </ScrollView>
  );
}
