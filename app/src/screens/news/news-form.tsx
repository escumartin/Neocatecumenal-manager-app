import { useState } from 'react';
import { Keyboard, View } from 'react-native';
import { Button } from '@/components/ui/button';
import { FormField } from '@/components/ui/form-field';
import { FormScroll } from '@/components/ui/form-scroll';
import { Input } from '@/components/ui/input';
import { ListSection } from '@/components/ui/list-section';
import { RadioSection } from '@/components/ui/radio-section';
import { StateView } from '@/components/ui/state-view';
import { Text } from '@/components/ui/text';
import { useCommunities } from '@/hooks/communities/use-communities';
import { usePublishNews } from '@/hooks/news/use-publish-news';
import { useUpdateNews } from '@/hooks/news/use-update-news';
import { useCurrentUser } from '@/hooks/session/use-current-user';
import { communitiesText } from '@/i18n/es/communities';
import { newsText } from '@/i18n/es/news';
import { newsApi } from '@/lib/api';
import type { CommunitiesApi } from '@/lib/api/communities-api';
import type { NewsApi, NewsDetail } from '@/lib/api/news-api';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';
import {
  PARISH_AUTHOR,
  newsFailureProblem,
  problemMessage,
  toPublishInput,
  toUpdateInput,
  validateNewsForm,
  type NewsFailureProblem,
} from '@/lib/news/news-form-rules';
import { FieldProblem } from '@/components/ui/field-problem';
import { fieldHint } from '@/components/ui/field-hint';

type Props = {
  api?: NewsApi;
  communitiesApi?: CommunitiesApi;
  news?: NewsDetail;
  onSaved?: (news: NewsDetail) => void;
};

export function NewsFormScreen({ api = newsApi, communitiesApi, news, onSaved }: Props) {
  const editing = news !== undefined;
  const { user, isModerator, isAdministrator } = useCurrentUser();
  const choosesAuthor = isAdministrator && !editing;
  const { communities } = useCommunities(communitiesApi, choosesAuthor);
  const { submitting: publishing, publish } = usePublishNews(api);
  const { submitting: updating, update } = useUpdateNews(api);
  const [title, setTitle] = useState(news?.title ?? '');
  const [body, setBody] = useState(news?.body ?? '');
  const [version, setVersion] = useState(news?.version ?? 0);
  const [author, setAuthor] = useState<string>(PARISH_AUTHOR);
  const [problem, setProblem] = useState<NewsFailureProblem | null>(null);
  const submitting = publishing || updating;

  if (user === null) {
    return (
      <View className="flex-1 bg-background p-6">
        <StateView kind="loading" message={newsText.form.loading} />
      </View>
    );
  }

  if (!isModerator) {
    return (
      <View className="flex-1 bg-background p-6">
        <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
          {`⚠ ${newsText.form.forbidden}`}
        </Text>
      </View>
    );
  }

  const problemOf = (field: NewsFailureProblem['field']) => (problem?.field === field ? problem.message : null);

  function fail(next: NewsFailureProblem) {
    setProblem(next);
    hapticFailure();
  }

  async function reloadAfterConflict(current: NewsDetail) {
    const fresh = await api.get(current.id);
    if (fresh.ok) {
      setTitle(fresh.news.title);
      setBody(fresh.news.body);
      setVersion(fresh.news.version);
      fail({ field: null, message: newsText.form.changed });
    } else {
      fail(newsFailureProblem(fresh));
    }
  }

  async function submit() {
    const values = { title, body, author: choosesAuthor ? author : null };
    const invalid = validateNewsForm(values);
    if (invalid !== null) {
      fail({ field: invalid.field, message: problemMessage(invalid) });
      return;
    }
    setProblem(null);
    try {
      const result = news
        ? await update(news.id, toUpdateInput(values, version))
        : await publish(toPublishInput(values));
      if (result === null) {
        return;
      }
      if (result.ok) {
        hapticSuccess();
        onSaved?.(result.news);
      } else if (news && result.status === 409) {
        await reloadAfterConflict(news);
      } else {
        fail(newsFailureProblem(result));
      }
    } catch {
      fail(newsFailureProblem({ status: 0 }));
    }
  }

  const submitLabel = editing ? newsText.form.save : newsText.form.submit;

  return (
    <FormScroll>
      <Text variant="title">{editing ? newsText.form.editTitle : newsText.form.createTitle}</Text>
      {choosesAuthor ? (
        <>
          <RadioSection
            title={newsText.form.author}
            options={[
              { value: PARISH_AUTHOR, label: newsText.author.parish },
              ...communities.map((community) => ({
                value: community.id,
                label: communitiesText.option(community.number),
              })),
            ]}
            value={author}
            onChange={setAuthor}
          />
          <FieldProblem message={problemOf('author')} />
        </>
      ) : null}
      <ListSection title={newsText.form.title}>
        <FormField>
          <Input
            accessibilityLabel={newsText.form.title}
            accessibilityHint={fieldHint(problemOf('title'))}
            invalid={problemOf('title') !== null}
            returnKeyType="done"
            onSubmitEditing={Keyboard.dismiss}
            value={title}
            onChangeText={setTitle}
          />
          <FieldProblem message={problemOf('title')} />
        </FormField>
      </ListSection>
      <ListSection title={newsText.form.body}>
        <FormField description={newsText.form.privacyWarning}>
          <Input
            accessibilityLabel={newsText.form.body}
            accessibilityHint={fieldHint(newsText.form.privacyWarning, problemOf('body'))}
            invalid={problemOf('body') !== null}
            multiline
            numberOfLines={8}
            textAlignVertical="top"
            className="py-3"
            value={body}
            onChangeText={setBody}
          />
          <FieldProblem message={problemOf('body')} />
        </FormField>
      </ListSection>
      <FieldProblem message={problemOf(null)} />
      <Button accessibilityLabel={submitLabel} disabled={submitting} onPress={() => void submit()}>
        <Text>{submitting ? newsText.form.submitting : submitLabel}</Text>
      </Button>
    </FormScroll>
  );
}
