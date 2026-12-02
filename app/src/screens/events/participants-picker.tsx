import { View } from 'react-native';
import { ListSection } from '@/components/ui/list-section';
import { StateView } from '@/components/ui/state-view';
import { SwitchRow } from '@/components/ui/switch-row';
import { Text } from '@/components/ui/text';
import { useCommunities } from '@/hooks/communities/use-communities';
import { communitiesText } from '@/i18n/es/communities';
import { eventsText } from '@/i18n/es/events';
import type { CommunitiesApi } from '@/lib/api/communities-api';

type Props = {
  selectedIds: string[];
  lockedId: string | null;
  onToggle: (communityId: string) => void;
  api?: CommunitiesApi;
};

export function ParticipantsPicker({ selectedIds, lockedId, onToggle, api }: Props) {
  const { status, communities, reload } = useCommunities(api);

  return (
    <View className="gap-3">
      {status === 'loading' ? <StateView kind="loading" message={communitiesText.loading} /> : null}
      {status === 'error' ? (
        <StateView
          kind="error"
          message={communitiesText.loadError}
          retryLabel={communitiesText.retry}
          onRetry={() => void reload()}
        />
      ) : null}
      {status === 'ready' && communities.length === 0 ? (
        <StateView kind="empty" icon="person.3" message={eventsText.create.noCommunities} />
      ) : null}
      {communities.length > 0 ? (
        <ListSection title={eventsText.create.participants}>
          {communities.map((community) => (
            <SwitchRow
              key={community.id}
              label={communitiesText.option(community.number)}
              value={selectedIds.includes(community.id)}
              disabled={community.id === lockedId}
              onValueChange={() => onToggle(community.id)}
            />
          ))}
        </ListSection>
      ) : null}
      {lockedId !== null ? <Text>{eventsText.create.ownCommunityLocked}</Text> : null}
    </View>
  );
}
