import * as Clipboard from 'expo-clipboard';
import { useState } from 'react';
import { Platform, Share, View } from 'react-native';
import { Button } from '@/components/ui/button';
import { Text } from '@/components/ui/text';
import { useMarkDrawUsed } from '@/hooks/groups/use-mark-draw-used';
import { groupsText } from '@/i18n/es/groups';
import type { RandomGroup, RandomGroupsApi } from '@/lib/api/random-groups-api';
import { groupsToText } from '@/lib/groups/groups-text';
import { isShareAvailable } from '@/lib/groups/share-availability';

function markButtonTextOf(status: string): string {
  if (status === 'marking') {
    return groupsText.marking;
  }
  return status === 'marked' ? groupsText.markedButton : groupsText.markUsed;
}

type Notice = 'copied' | 'copyError' | 'shareError' | null;

type Props = {
  groups: readonly RandomGroup[];
  drawToken?: string;
  api?: Pick<RandomGroupsApi, 'markUsed'>;
};

export function ResultActions({ groups, drawToken, api }: Props) {
  const { status: markStatus, mark } = useMarkDrawUsed(drawToken, api);
  const [shown, setShown] = useState<{ groups: readonly RandomGroup[]; notice: Notice }>({ groups, notice: null });
  const notice = shown.groups === groups ? shown.notice : null;

  function setNotice(next: Notice) {
    setShown({ groups, notice: next });
  }

  async function copy() {
    setNotice(null);
    try {
      await Clipboard.setStringAsync(groupsToText(groups));
      setNotice('copied');
    } catch {
      setNotice('copyError');
    }
  }

  async function share() {
    setNotice(null);
    try {
      await Share.share({ message: groupsToText(groups) });
    } catch {
      setNotice('shareError');
    }
  }

  return (
    <View className="gap-3">
      <Button variant="outline" accessibilityLabel={groupsText.copy} onPress={() => void copy()}>
        <Text>{groupsText.copy}</Text>
      </Button>
      {isShareAvailable(Platform.OS) ? (
        <Button variant="outline" accessibilityLabel={groupsText.share} onPress={() => void share()}>
          <Text>{groupsText.share}</Text>
        </Button>
      ) : null}
      {drawToken !== undefined ? (
        <Button
          variant="outline"
          accessibilityLabel={markStatus === 'marked' ? groupsText.markedButton : groupsText.markUsed}
          disabled={markStatus === 'marking' || markStatus === 'marked' || markStatus === 'expired'}
          onPress={() => void mark()}
        >
          <Text>{markButtonTextOf(markStatus)}</Text>
        </Button>
      ) : null}
      {markStatus === 'marked' ? (
        <Text role="status" accessibilityLiveRegion="polite" className="text-success">
          {groupsText.marked}
        </Text>
      ) : null}
      {markStatus === 'error' || markStatus === 'expired' ? (
        <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
          {`⚠ ${markStatus === 'expired' ? groupsText.markExpired : groupsText.markError}`}
        </Text>
      ) : null}
      {notice === 'copied' ? (
        <Text role="status" accessibilityLiveRegion="polite" className="text-success">
          {groupsText.copied}
        </Text>
      ) : null}
      {notice === 'copyError' || notice === 'shareError' ? (
        <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
          {`⚠ ${notice === 'copyError' ? groupsText.copyError : groupsText.shareError}`}
        </Text>
      ) : null}
    </View>
  );
}
