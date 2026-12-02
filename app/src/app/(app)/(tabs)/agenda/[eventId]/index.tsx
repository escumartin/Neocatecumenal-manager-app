import { useLocalSearchParams, useRouter } from 'expo-router';
import { EventScreen } from '@/screens/events/event-details';

export default function EventRoute() {
  const router = useRouter();
  const { eventId } = useLocalSearchParams<{ eventId: string }>();
  return (
    <EventScreen
      eventId={eventId}
      onEdit={(event) => router.push(`/agenda/${event.id}/editar`)}
      onDeleted={() => router.back()}
    />
  );
}
