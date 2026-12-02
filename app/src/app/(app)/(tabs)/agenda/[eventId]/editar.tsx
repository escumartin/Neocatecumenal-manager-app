import { useLocalSearchParams, useRouter } from 'expo-router';
import { EditEventScreen } from '@/screens/events/edit-event';

export default function EditEventRoute() {
  const router = useRouter();
  const { eventId } = useLocalSearchParams<{ eventId: string }>();
  return (
    <EditEventScreen
      eventId={eventId}
      onSaved={() => router.back()}
      onOpenEvent={(existingId) => {
        router.dismiss();
        router.push(`/agenda/${existingId}`);
      }}
    />
  );
}
