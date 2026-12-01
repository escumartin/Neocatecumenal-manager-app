import { RadioSection } from '@/components/ui/radio-section';
import { membersText } from '@/i18n/es/members';
import type { MarriageCandidate } from '@/lib/members/marriage-candidates';

type Props = {
  candidates: readonly MarriageCandidate[];
  value: string | null;
  onChange: (spouseId: string) => void;
};

export function MarriagePicker({ candidates, value, onChange }: Props) {
  return <RadioSection title={membersText.marriage.spousesTitle} options={[...candidates]} value={value} onChange={onChange} />;
}
