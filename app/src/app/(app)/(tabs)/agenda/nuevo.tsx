import { useRouter } from 'expo-router';
import { EventFormScreen } from '@/screens/events/event-form';

export default function CreateEventRoute() {
  const router = useRouter();
  return (
    <EventFormScreen
      onSaved={(event) => {
        router.dismiss();
        router.push(`/agenda/${event.id}`);
      }}
      onOpenEvent={(eventId) => {
        router.dismiss();
        router.push(`/agenda/${eventId}`);
      }}
    />
  );
}
