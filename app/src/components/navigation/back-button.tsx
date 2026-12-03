import { useRouter } from 'expo-router';
import { navigationText } from '@/i18n/es/navigation';
import { HeaderButton } from './header-button';

export function BackButton({ canGoBack }: { canGoBack?: boolean }) {
  const router = useRouter();
  if (!canGoBack) {
    return null;
  }
  return <HeaderButton label={navigationText.back} onPress={() => router.back()} />;
}
