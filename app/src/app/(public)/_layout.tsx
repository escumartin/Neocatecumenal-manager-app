import { Redirect, Stack, useGlobalSearchParams, useSegments, type Href } from 'expo-router';
import { View } from 'react-native';
import { Text } from '@/components/ui/text';
import { useSession } from '@/hooks/session/use-session';
import { identity } from '@/i18n/es/identity';
import { navigationText } from '@/i18n/es/navigation';
import { newsText } from '@/i18n/es/news';
import { detailStackOptions, tabStackOptions } from '@/lib/navigation/stack-options';

export default function PublicLayout() {
  const { status } = useSession();
  const segments = useSegments() as string[];
  const { newsId } = useGlobalSearchParams<{ newsId?: string }>();

  if (status === 'loading') {
    return (
      <View className="flex-1 items-center justify-center bg-background">
        <Text role="status">{identity.loading}</Text>
      </View>
    );
  }

  if (status === 'authenticated') {
    const opensNews = segments.includes('[newsId]') && newsId !== undefined;
    return <Redirect href={(opensNews ? `/noticias/${newsId}` : '/') as Href} />;
  }

  return (
    <Stack screenOptions={tabStackOptions}>
      <Stack.Screen name="inicio/index" options={{ title: newsText.publicHome.title }} />
      <Stack.Screen name="inicio/[newsId]" options={{ ...detailStackOptions, title: navigationText.news }} />
    </Stack>
  );
}
