import { Button } from '@/components/ui/button';
import { Text } from '@/components/ui/text';
import { newsText } from '@/i18n/es/news';
import type { NewsApi } from '@/lib/api/news-api';
import { NewsListScreen } from './news-list';

type Props = {
  api?: NewsApi;
  onOpen?: (newsId: string) => void;
  onLogIn?: () => void;
};

export function PublicHomeScreen({ api, onOpen, onLogIn }: Props) {
  return (
    <NewsListScreen
      api={api}
      onOpen={onOpen}
      header={
        <Button accessibilityLabel={newsText.publicHome.logIn} onPress={onLogIn}>
          <Text>{newsText.publicHome.logIn}</Text>
        </Button>
      }
    />
  );
}
