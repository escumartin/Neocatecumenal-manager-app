import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog';
import { Button } from '@/components/ui/button';
import { RadioSection } from '@/components/ui/radio-section';
import { Text } from '@/components/ui/text';
import { eventsText } from '@/i18n/es/events';
import type { EditScope } from '@/lib/api/events-api';

const SCOPE_OPTIONS = (['OCCURRENCE', 'SERIES'] as const).map((value) => ({
  value,
  label: eventsText.series.deleteScope[value],
}));

type Props = {
  eventTitle: string;
  busy: boolean;
  problem?: string | null;
  inSeries?: boolean;
  scope: EditScope;
  onScopeChange: (scope: EditScope) => void;
  onConfirm: () => void;
  onDismiss: () => void;
};

export function DeleteEventDialog({
  eventTitle,
  busy,
  problem,
  inSeries = false,
  scope,
  onScopeChange,
  onConfirm,
  onDismiss,
}: Props) {
  const title = eventsText.delete.title(eventTitle);

  return (
    <AlertDialog
      open
      onOpenChange={(open) => {
        if (!open && !busy) {
          onDismiss();
        }
      }}
    >
      <AlertDialogContent accessibilityLabel={title}>
        <AlertDialogTitle>{title}</AlertDialogTitle>
        <AlertDialogDescription>{eventsText.delete.warning}</AlertDialogDescription>
        {inSeries ? (
          <RadioSection
            title={eventsText.series.deleteScope.title}
            options={SCOPE_OPTIONS}
            value={scope}
            onChange={onScopeChange}
          />
        ) : null}
        {problem ? (
          <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
            {`⚠ ${problem}`}
          </Text>
        ) : null}
        <AlertDialogCancel asChild disabled={busy}>
          <Button variant="outline" accessibilityLabel={eventsText.delete.keep} disabled={busy}>
            <Text>{eventsText.delete.keep}</Text>
          </Button>
        </AlertDialogCancel>
        <Button
          variant="destructive"
          accessibilityLabel={eventsText.delete.confirm}
          disabled={busy}
          onPress={onConfirm}
        >
          <Text>{busy ? eventsText.delete.deleting : eventsText.delete.confirm}</Text>
        </Button>
      </AlertDialogContent>
    </AlertDialog>
  );
}
