import { useState } from 'react';
import { View } from 'react-native';
import { Button } from '@/components/ui/button';
import { FormScroll } from '@/components/ui/form-scroll';
import { StateView } from '@/components/ui/state-view';
import { Text } from '@/components/ui/text';
import { useMarriage } from '@/hooks/members/use-marriage';
import { useMember } from '@/hooks/members/use-member';
import { useMembers } from '@/hooks/members/use-members';
import { membersText, problemForMembersFailure } from '@/i18n/es/members';
import type { Member, MemberManagementApi, MembersApi } from '@/lib/api/members-api';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';
import { marriageCandidatesOf } from '@/lib/members/marriage-candidates';
import { fullNameOf } from '@/lib/members/member-name';
import { MarriagePicker } from './marriage-picker';

type Api = MembersApi & MemberManagementApi;

type Props = {
  memberId: string;
  api?: Api;
  onRegistered: () => void;
};

export function MemberMarriage({ memberId, api, onRegistered }: Props) {
  const { status, member, reload } = useMember(memberId, api);

  if (status === 'loading') {
    return (
      <View className="flex-1 bg-background p-6">
        <StateView kind="loading" message={membersText.form.loading} />
      </View>
    );
  }

  if (status === 'error' || status === 'unavailable' || member === null) {
    return (
      <View className="flex-1 bg-background p-6">
        <StateView
          kind="error"
          message={membersText.form.loadError}
          retryLabel={membersText.retry}
          onRetry={() => void reload()}
        />
      </View>
    );
  }

  if (member.spouse !== undefined) {
    return (
      <View className="flex-1 bg-background p-6">
        <StateView kind="empty" message={membersText.marriage.alreadyMarried} />
      </View>
    );
  }

  return <SpouseChoice member={member} api={api} onRegistered={onRegistered} />;
}

type ChoiceProps = { member: Member; api?: Api; onRegistered: () => void };

function SpouseChoice({ member, api, onRegistered }: ChoiceProps) {
  const { status, members, reload } = useMembers(member.communityId, api);
  const { registerMarriage } = useMarriage(member.id, api);
  const [chosen, setChosen] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const candidates = marriageCandidatesOf(member, members);
  const canRegister = status === 'ready' && candidates.length > 0;

  function fail(text: string) {
    setMessage(text);
    hapticFailure();
  }

  async function submit() {
    if (chosen === null) {
      fail(membersText.marriage.chooseSpouse);
      return;
    }
    setSubmitting(true);
    setMessage(null);
    try {
      const result = await registerMarriage(chosen);
      if (result.ok) {
        hapticSuccess();
        onRegistered();
        return;
      }
      fail(problemForMembersFailure(result).message);
    } catch {
      fail(membersText.errors.UNKNOWN);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <FormScroll>
      <Text variant="title">{membersText.marriage.title}</Text>
      <Text variant="strong">{fullNameOf(member)}</Text>
      <Text>{membersText.marriage.hint}</Text>
      {status === 'idle' || status === 'loading' ? (
        <StateView kind="loading" message={membersText.marriage.loading} />
      ) : null}
      {status === 'error' ? (
        <StateView
          kind="error"
          message={membersText.marriage.loadError}
          retryLabel={membersText.retry}
          onRetry={() => void reload()}
        />
      ) : null}
      {status === 'deactivated' ? <StateView kind="empty" message={membersText.errors.COMMUNITY_DEACTIVATED} /> : null}
      {status === 'ready' && candidates.length === 0 ? (
        <StateView kind="empty" message={membersText.marriage.empty} />
      ) : null}
      {canRegister ? <MarriagePicker candidates={candidates} value={chosen} onChange={setChosen} /> : null}
      {message ? (
        <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
          {`⚠ ${message}`}
        </Text>
      ) : null}
      {canRegister ? (
        <Button accessibilityLabel={membersText.marriage.confirm} disabled={submitting} onPress={() => void submit()}>
          <Text>{submitting ? membersText.marriage.saving : membersText.marriage.confirm}</Text>
        </Button>
      ) : null}
    </FormScroll>
  );
}
