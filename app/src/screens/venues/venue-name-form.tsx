import { useState } from 'react';
import { View } from 'react-native';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { RadioSection } from '@/components/ui/radio-section';
import { Text } from '@/components/ui/text';
import { useSingleFlight } from '@/hooks/use-single-flight';
import { messageForVenuesFailure, venuesText } from '@/i18n/es/venues';
import type { VenueKind, VenueResult } from '@/lib/api/venues-api';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';

const KIND_OPTIONS = (['HOTEL', 'RESTAURANT'] as const).map((value) => ({
  value,
  label: venuesText.kind[value],
}));

type Props = {
  label: string;
  submitLabel: string;
  submittingLabel: string;
  initialName?: string;
  chooseKind?: boolean;
  clearOnSuccess?: boolean;
  onSubmit: (name: string, kind: VenueKind) => Promise<VenueResult>;
  onCancel?: () => void;
  cancelLabel?: string;
};

export function VenueNameForm({
  label,
  submitLabel,
  submittingLabel,
  initialName = '',
  chooseKind = false,
  clearOnSuccess = false,
  onSubmit,
  onCancel,
  cancelLabel,
}: Props) {
  const [name, setName] = useState(initialName);
  const [kind, setKind] = useState<VenueKind>('HOTEL');
  const [problem, setProblem] = useState<string | null>(null);
  const { pending: submitting, run } = useSingleFlight();

  async function submit() {
    const trimmed = name.trim();
    if (trimmed.length === 0) {
      setProblem(venuesText.fieldErrors.REQUIRED);
      return;
    }
    setProblem(null);
    try {
      const result = await run(() => onSubmit(trimmed, kind));
      if (result === null) {
        return;
      }
      if (!result.ok) {
        hapticFailure();
        setProblem(messageForVenuesFailure(result));
      } else {
        hapticSuccess();
        if (clearOnSuccess) {
          setName('');
        }
      }
    } catch {
      hapticFailure();
      setProblem(venuesText.errors.UNKNOWN);
    }
  }

  return (
    <View className="gap-3">
      {chooseKind ? (
        <RadioSection title={venuesText.add.kind} options={KIND_OPTIONS} value={kind} onChange={setKind} />
      ) : null}
      <Text variant="strong">{label}</Text>
      <Input
        accessibilityLabel={label}
        accessibilityHint={problem ?? undefined}
        invalid={problem !== null}
        maxLength={80}
        returnKeyType="done"
        onSubmitEditing={() => void submit()}
        value={name}
        onChangeText={setName}
      />
      {problem ? (
        <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
          {`⚠ ${problem}`}
        </Text>
      ) : null}
      <Button accessibilityLabel={submitLabel} disabled={submitting} onPress={() => void submit()}>
        <Text>{submitting ? submittingLabel : submitLabel}</Text>
      </Button>
      {onCancel && cancelLabel ? (
        <Button variant="outline" accessibilityLabel={cancelLabel} disabled={submitting} onPress={onCancel}>
          <Text>{cancelLabel}</Text>
        </Button>
      ) : null}
    </View>
  );
}
