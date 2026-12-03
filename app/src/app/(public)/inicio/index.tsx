import { useRouter } from 'expo-router';
import { PublicHomeScreen } from '@/screens/news/public-home';

export default function PublicHomeRoute() {
  const router = useRouter();
  return (
    <PublicHomeScreen
      onOpen={(newsId) => router.push(`/inicio/${newsId}`)}
      onLogIn={() => router.push('/login')}
    />
  );
}
