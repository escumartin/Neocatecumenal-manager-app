import { useMemo, useState } from 'react';
import { View } from 'react-native';
import { Button } from '@/components/ui/button';
import { Text } from '@/components/ui/text';
import { useCurrentUser } from '@/hooks/session/use-current-user';
import { newsText } from '@/i18n/es/news';
import type { CommunitiesApi } from '@/lib/api/communities-api';
import type { NewsApi } from '@/lib/api/news-api';
import { navigationFor } from '@/lib/auth/navigation-permissions';
import { ALL_AUTHORS, AuthorFilter, filterFor } from './author-filter';
import { NewsListScreen } from './news-list';

type Props = {
  api?: NewsApi;
  communitiesApi?: CommunitiesApi;
  onOpen?: (newsId: string) => void;
  onCreate?: () => void;
};

export function NewsTabScreen({ api, communitiesApi, onOpen, onCreate }: Props) {
  const { user } = useCurrentUser();
  const { canManageNews, canFilterNewsByAuthor } = navigationFor(user?.role);
  const [authorChoice, setAuthorChoice] = useState(ALL_AUTHORS);
  const filter = useMemo(() => filterFor(authorChoice), [authorChoice]);

  const header =
    canManageNews || canFilterNewsByAuthor ? (
      <View className="gap-4">
        {canManageNews && onCreate ? (
          <Button accessibilityLabel={newsText.list.create} onPress={onCreate}>
            <Text>{newsText.list.create}</Text>
          </Button>
        ) : null}
        {canFilterNewsByAuthor ? (
          <AuthorFilter value={authorChoice} onChange={setAuthorChoice} api={communitiesApi} />
        ) : null}
      </View>
    ) : undefined;

  return <NewsListScreen api={api} onOpen={onOpen} header={header} filter={filter} />;
}
