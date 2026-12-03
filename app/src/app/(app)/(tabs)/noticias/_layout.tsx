import { Stack } from 'expo-router';
import { navigationText } from '@/i18n/es/navigation';
import { detailStackOptions, formSheetOptions, tabStackOptions } from '@/lib/navigation/stack-options';

export const unstable_settings = { initialRouteName: 'index' };

export default function NewsLayout() {
  return (
    <Stack screenOptions={tabStackOptions}>
      <Stack.Screen name="index" options={{ title: navigationText.tabs.noticias }} />
      <Stack.Screen name="[newsId]/index" options={{ ...detailStackOptions, title: navigationText.news }} />
      <Stack.Screen name="[newsId]/editar" options={formSheetOptions(navigationText.editNews)} />
      <Stack.Screen name="nueva" options={formSheetOptions(navigationText.newNews)} />
    </Stack>
  );
}
