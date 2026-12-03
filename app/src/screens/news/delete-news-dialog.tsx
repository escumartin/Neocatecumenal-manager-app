import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog';
import { Button } from '@/components/ui/button';
import { Text } from '@/components/ui/text';
import { newsText } from '@/i18n/es/news';

type Props = {
  newsTitle: string;
  busy: boolean;
  problem?: string | null;
  onConfirm: () => void;
  onDismiss: () => void;
};

export function DeleteNewsDialog({ newsTitle, busy, problem, onConfirm, onDismiss }: Props) {
  const title = newsText.delete.title(newsTitle);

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
        <AlertDialogDescription>{newsText.delete.warning}</AlertDialogDescription>
        {problem ? (
          <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
            {`⚠ ${problem}`}
          </Text>
        ) : null}
        <AlertDialogCancel asChild disabled={busy}>
          <Button variant="outline" accessibilityLabel={newsText.delete.keep} disabled={busy}>
            <Text>{newsText.delete.keep}</Text>
          </Button>
        </AlertDialogCancel>
        <Button
          variant="destructive"
          accessibilityLabel={newsText.delete.confirm}
          disabled={busy}
          onPress={onConfirm}
        >
          <Text>{busy ? newsText.delete.deleting : newsText.delete.confirm}</Text>
        </Button>
      </AlertDialogContent>
    </AlertDialog>
  );
}
