import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog';
import { Button } from '@/components/ui/button';
import { Text } from '@/components/ui/text';
import { venuesText } from '@/i18n/es/venues';

type Props = {
  name: string;
  busy: boolean;
  onConfirm: () => void;
  onCancel: () => void;
};

export function DeactivateConfirmation({ name, busy, onConfirm, onCancel }: Props) {
  return (
    <AlertDialog
      open
      onOpenChange={(open) => {
        if (!open && !busy) {
          onCancel();
        }
      }}
    >
      <AlertDialogContent accessibilityLabel={venuesText.deactivate.title(name)}>
        <AlertDialogTitle>{venuesText.deactivate.title(name)}</AlertDialogTitle>
        <AlertDialogDescription>{venuesText.deactivate.warning}</AlertDialogDescription>
        <AlertDialogCancel asChild disabled={busy}>
          <Button variant="outline" accessibilityLabel={venuesText.deactivate.cancel} disabled={busy}>
            <Text>{venuesText.deactivate.cancel}</Text>
          </Button>
        </AlertDialogCancel>
        <Button
          variant="destructive"
          accessibilityLabel={venuesText.deactivate.confirm}
          disabled={busy}
          onPress={onConfirm}
        >
          <Text>{busy ? venuesText.deactivate.deactivating : venuesText.deactivate.confirm}</Text>
        </Button>
      </AlertDialogContent>
    </AlertDialog>
  );
}
