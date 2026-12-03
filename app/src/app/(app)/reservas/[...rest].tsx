import { Redirect, useLocalSearchParams, type Href } from 'expo-router';

export default function LegacyBookingsSubroute() {
  const { rest } = useLocalSearchParams<{ rest?: string[] }>();
  const suffix = rest && rest.length > 0 ? `/${rest.join('/')}` : '';
  return <Redirect href={`/gestion/reservas${suffix}` as Href} />;
}
