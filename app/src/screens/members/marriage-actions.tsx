import { useState } from 'react';
import { View } from 'react-native';
import { ListRow } from '@/components/ui/list-row';
import { ListSection } from '@/components/ui/list-section';
import { Text } from '@/components/ui/text';
import { useMarriage } from '@/hooks/members/use-marriage';
import { membersText, problemForMembersFailure } from '@/i18n/es/members';
import type { Member, MemberManagementApi } from '@/lib/api/members-api';
import { confirmDestructive } from '@/lib/confirm';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';
import { fullNameOf } from '@/lib/members/member-name';
import { CommunityConfirmation } from '@/screens/communities/confirmation';

type Props = {
  member: Member;
  api?: Pick<MemberManagementApi, 'registerMarriage' | 'dissolveMarriage'>;
  onOpenMarriage?: (memberId: string) => void;
  onDissolved: () => void;
};

export function MemberMarriageActions({ member, api, onOpenMarriage, onDissolved }: Props) {
  const { dissolveMarriage } = useMarriage(member.id, api);
  const [confirming, setConfirming] = useState(false);
  const [working, setWorking] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const texts = membersText.marriage.dissolve;
  const spouse = member.spouse;

  async function run() {
    setWorking(true);
    setMessage(null);
    try {
      const result = await dissolveMarriage();
      if (result.ok) {
        hapticSuccess();
        onDissolved();
        return;
      }
      hapticFailure();
      setMessage(problemForMembersFailure(result).message);
    } catch {
      hapticFailure();
      setMessage(membersText.errors.UNKNOWN);
    } finally {
      setWorking(false);
      setConfirming(false);
    }
  }

  function request() {
    setMessage(null);
    const shownNatively = confirmDestructive({
      title: texts.title(fullNameOf(member)),
      message: texts.warning,
      confirmLabel: texts.confirm,
      cancelLabel: texts.cancel,
      onConfirm: () => void run(),
    });
    if (!shownNatively) {
      setConfirming(true);
    }
  }

  return (
    <View className="gap-3">
      {message ? (
        <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
          {`⚠ ${message}`}
        </Text>
      ) : null}
      <ListSection>
        <ListRow
          title={membersText.marriage.row}
          subtitle={spouse ? fullNameOf(spouse) : membersText.marriage.single}
        />
        {spouse ? (
          <ListRow title={texts.row} destructive disabled={working} onPress={request} />
        ) : (
          <ListRow title={membersText.marriage.register} onPress={() => onOpenMarriage?.(member.id)} />
        )}
      </ListSection>
      {confirming ? (
        <CommunityConfirmation
          title={texts.title(fullNameOf(member))}
          description={texts.warning}
          confirmLabel={texts.confirm}
          cancelLabel={texts.cancel}
          workingLabel={texts.working}
          busy={working}
          onConfirm={() => void run()}
          onCancel={() => setConfirming(false)}
        />
      ) : null}
    </View>
  );
}
