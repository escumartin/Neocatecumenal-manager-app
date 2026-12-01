import { View } from 'react-native';
import { Button } from '@/components/ui/button';
import { Text } from '@/components/ui/text';
import { groupsText } from '@/i18n/es/groups';
import type { RandomGroup, UsedRandomGroups } from '@/lib/api/random-groups-api';
import { localDateOf } from '@/lib/dates';
import { groupLinesOf } from '@/lib/groups/groups-text';

type Props = {
  draw: UsedRandomGroups;
  busy: boolean;
  onDelete: (draw: UsedRandomGroups) => void;
};

function GroupLines({ group }: { group: RandomGroup }) {
  const seen = new Map<string, number>();
  const lines =
    group.members.length === 0
      ? [{ key: 'empty', line: groupsText.emptyGroup, muted: true }]
      : groupLinesOf(group).map((line) => {
          const occurrence = (seen.get(line) ?? 0) + 1;
          seen.set(line, occurrence);
          return { key: `${line}#${occurrence}`, line, muted: false };
        });
  return (
    <View className="gap-1">
      <Text className="font-semibold">{groupsText.group(group.number)}</Text>
      {lines.map(({ key, line, muted }) => (
        <Text key={key} className={muted ? 'text-muted-foreground' : undefined}>
          {line}
        </Text>
      ))}
    </View>
  );
}

export function UsedDrawCard({ draw, busy, onDelete }: Props) {
  const date = localDateOf(draw.markedAt);
  const ordered = [...draw.groups].sort((first, second) => first.number - second.number);
  return (
    <View testID="used-draw-card" className="gap-3 rounded-lg border-hairline border-border bg-card p-4">
      <Text variant="heading">{groupsText.history.drawTitle(date)}</Text>
      {ordered.map((group) => (
        <GroupLines key={group.number} group={group} />
      ))}
      <Button
        variant="destructive"
        accessibilityLabel={groupsText.history.deleteLabel(date)}
        disabled={busy}
        onPress={() => onDelete(draw)}
      >
        <Text>{groupsText.history.delete}</Text>
      </Button>
    </View>
  );
}
