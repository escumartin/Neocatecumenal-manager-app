import { RadioSection } from '@/components/ui/radio-section';
import { useCommunities } from '@/hooks/communities/use-communities';
import type { NewsFilter } from '@/hooks/news/use-news-page';
import { communitiesText } from '@/i18n/es/communities';
import { newsText } from '@/i18n/es/news';
import type { CommunitiesApi } from '@/lib/api/communities-api';
import { PARISH_AUTHOR } from '@/lib/news/news-form-rules';

export const ALL_AUTHORS = 'ALL';

export function filterFor(choice: string): NewsFilter {
  if (choice === ALL_AUTHORS) {
    return {};
  }
  return choice === PARISH_AUTHOR
    ? { authorKind: 'PARISH' }
    : { authorKind: 'COMMUNITY', authorCommunityId: choice };
}

type Props = {
  value: string;
  onChange: (choice: string) => void;
  api?: CommunitiesApi;
};

export function AuthorFilter({ value, onChange, api }: Props) {
  const { communities } = useCommunities(api);

  return (
    <RadioSection
      title={newsText.filter.title}
      options={[
        { value: ALL_AUTHORS, label: newsText.filter.all },
        { value: PARISH_AUTHOR, label: newsText.author.parish },
        ...communities.map((community) => ({ value: community.id, label: communitiesText.option(community.number) })),
      ]}
      value={value}
      onChange={onChange}
    />
  );
}
