import * as Clipboard from 'expo-clipboard';
import { useState } from 'react';
import { Platform, Share, View } from 'react-native';
import { Button } from '@/components/ui/button';
import { Text } from '@/components/ui/text';
import { groupsText } from '@/i18n/es/groups';
import type { RandomGroup } from '@/lib/api/random-groups-api';
import { groupsToText } from '@/lib/groups/groups-text';
import { isShareAvailable } from '@/lib/groups/share-availability';

type Notice = 'copied' | 'copyError' | 'shareError' | null;

export function ResultActions({ groups }: { groups: readonly RandomGroup[] }) {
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
