import { groupsText } from '@/i18n/es/groups';
import type { RandomGroup } from '@/lib/api/random-groups-api';
import { fullNameOf } from '@/lib/members/member-name';

function blockOf(group: RandomGroup): string {
  const lines = group.members.length === 0 ? [groupsText.emptyInText] : group.members.map(fullNameOf);
  return [groupsText.group(group.number), ...lines].join('\n');
}

export function groupsToText(groups: readonly RandomGroup[]): string {
  return [...groups]
    .sort((first, second) => first.number - second.number)
    .map(blockOf)
    .join('\n\n');
}
