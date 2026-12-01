import { groupsText } from '@/i18n/es/groups';
import type { RandomGroup } from '@/lib/api/random-groups-api';
import { fullNameOf } from '@/lib/members/member-name';

export function groupLinesOf(group: RandomGroup): string[] {
  const lines: string[] = [];
  for (let index = 0; index < group.members.length; index += 1) {
    const member = group.members[index];
    const spouse = member.marriedWithNext ? group.members[index + 1] : undefined;
    if (spouse) {
      lines.push(groupsText.couple(fullNameOf(member), fullNameOf(spouse)));
      index += 1;
    } else {
      lines.push(fullNameOf(member));
    }
  }
  return lines;
}

function blockOf(group: RandomGroup): string {
  const lines = group.members.length === 0 ? [groupsText.emptyInText] : groupLinesOf(group);
  return [groupsText.group(group.number), ...lines].join('\n');
}

export function groupsToText(groups: readonly RandomGroup[]): string {
  return [...groups]
    .sort((first, second) => first.number - second.number)
    .map(blockOf)
    .join('\n\n');
}
