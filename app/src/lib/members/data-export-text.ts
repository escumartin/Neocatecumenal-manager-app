import { membersText } from '@/i18n/es/members';
import type { MemberDataExport } from '@/lib/api/members-api';
import type { MemberUsedRandomGroups } from '@/lib/api/random-groups-api';
import { utcDateOf } from '@/lib/dates';
import { fullNameOf } from './member-name';

const text = membersText.dataExport;

export type MemberDataCopy = MemberDataExport & { usedDraws: MemberUsedRandomGroups[] };

type ConsentRecord = MemberDataExport['consentRecords'][number];

function authorOf(recordedBy: ConsentRecord['recordedBy']): string {
  if (recordedBy.role === 'MEMBER') {
    return text.byMember;
  }
  const name = recordedBy.deleted ? text.deletedUser : (recordedBy.name ?? text.deletedUser);
  return `anotado por ${name} (${text.role[recordedBy.role] ?? recordedBy.role})`;
}

function consentLine(record: ConsentRecord): string {
  return `- ${text.field[record.field]}: ${text.decision[record.decision]}, ${text.channel[record.channel]}, ${utcDateOf(
    record.recordedAt,
  )}, ${authorOf(record.recordedBy)}`;
}

function valueLine(label: string, value: string | undefined): string {
  return `${label}: ${value ?? text.notShared}`;
}

function usedDrawLine(draw: MemberUsedRandomGroups): string {
  return text.usedDraw(utcDateOf(draw.markedAt), draw.groupNumber, draw.companions.map(fullNameOf));
}

export function dataExportText(data: MemberDataCopy): string {
  const { member } = data;
  const consents = data.consentRecords.length > 0 ? data.consentRecords.map(consentLine) : [text.noConsents];
  return [
    text.heading([member.givenName, member.surnames].filter(Boolean).join(' ')),
    text.community(data.communityNumber),
    text.date(utcDateOf(data.exportedAt)),
    '',
    valueLine(text.field.MOBILE, member.mobile),
    valueLine(text.field.LANDLINE, member.landline),
    valueLine(text.field.EMAIL, member.email),
    '',
    member.spouse ? text.marriedTo(fullNameOf(member.spouse)) : text.single,
    '',
    text.usedDrawsTitle,
    ...(data.usedDraws.length > 0 ? data.usedDraws.map(usedDrawLine) : [text.noUsedDraws]),
    '',
    ...(data.consentRecords.length > 0 ? [text.consentsTitle] : []),
    ...consents,
    '',
    membersText.contact.notice.title,
    ...membersText.contact.notice.paragraphs,
  ].join('\n');
}
