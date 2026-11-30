import { View } from 'react-native';
import { Text } from '@/components/ui/text';
import { groupsText } from '@/i18n/es/groups';
import type { RandomGroup } from '@/lib/api/random-groups-api';
import { fullNameOf } from '@/lib/members/member-name';

function keyedNames(group: RandomGroup) {
  const seen = new Map<string, number>();
  return group.members.map((member) => {
    const name = fullNameOf(member);
    const occurrence = (seen.get(name) ?? 0) + 1;
    seen.set(name, occurrence);
    return { key: `${name}#${occurrence}`, name };
  });
}

export function GroupCard({ group }: { group: RandomGroup }) {
  return (
    <View testID="group-card" className="gap-2 rounded-lg border-hairline border-border bg-card p-4">
      <Text variant="heading">{groupsText.group(group.number)}</Text>
      {group.members.length === 0 ? (
        <Text className="text-muted-foreground">{groupsText.emptyGroup}</Text>
      ) : (
        keyedNames(group).map(({ key, name }) => <Text key={key}>{name}</Text>)
      )}
    </View>
  );
}
