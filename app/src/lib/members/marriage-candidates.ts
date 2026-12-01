import type { Member } from '@/lib/api/members-api';
import { fullNameOf } from '@/lib/members/member-name';

export type MarriageCandidate = { value: string; label: string };

export function marriageCandidatesOf(member: Member, members: readonly Member[]): MarriageCandidate[] {
  return members
    .filter((candidate) => candidate.id !== member.id && candidate.spouse === undefined)
    .map((candidate) => ({ value: candidate.id, label: fullNameOf(candidate) }))
    .sort((first, second) => first.label.localeCompare(second.label, 'es'));
}
