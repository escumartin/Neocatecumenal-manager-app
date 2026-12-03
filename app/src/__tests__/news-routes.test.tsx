import { fireEvent, render, screen } from '@testing-library/react-native';
import CreateNewsRoute from '@/app/(app)/(tabs)/noticias/nueva';
import EditNewsRoute from '@/app/(app)/(tabs)/noticias/[newsId]/editar';
import NewsDetailsRoute from '@/app/(app)/(tabs)/noticias/[newsId]/index';
import NewsRoute from '@/app/(app)/(tabs)/noticias/index';

const mockRouter = { back: jest.fn(), dismiss: jest.fn(), push: jest.fn(), replace: jest.fn() };

jest.mock('expo-router', () => ({
  useRouter: () => mockRouter,
  useLocalSearchParams: () => ({ newsId: 'news-1' }),
}));

jest.mock('@/screens/news/news-form', () => {
  const { Pressable, Text: MockText } = jest.requireActual('react-native');
  return {
    NewsFormScreen: ({ onSaved }: { onSaved: (news: { id: string }) => void }) => (
      <Pressable accessibilityRole="button" onPress={() => onSaved({ id: 'saved-1' })}>
        <MockText>save</MockText>
      </Pressable>
    ),
  };
});

jest.mock('@/screens/news/edit-news', () => {
  const { Pressable, Text: MockText } = jest.requireActual('react-native');
  return {
    EditNewsScreen: ({ newsId, onSaved }: { newsId: string; onSaved: () => void }) => (
      <Pressable accessibilityRole="button" onPress={onSaved}>
        <MockText>{`edit ${newsId}`}</MockText>
      </Pressable>
    ),
  };
});

jest.mock('@/screens/news/news-details', () => {
  const { Pressable, Text: MockText, View } = jest.requireActual('react-native');
  return {
    NewsDetailsScreen: ({ onEdit, onDeleted }: { onEdit: (id: string) => void; onDeleted: () => void }) => (
      <View>
        <Pressable accessibilityRole="button" onPress={() => onEdit('news-1')}>
          <MockText>edit</MockText>
        </Pressable>
        <Pressable accessibilityRole="button" onPress={onDeleted}>
          <MockText>deleted</MockText>
        </Pressable>
      </View>
    ),
  };
});

jest.mock('@/screens/news/news-tab', () => {
  const { Pressable, Text: MockText, View } = jest.requireActual('react-native');
  return {
    NewsTabScreen: ({ onOpen, onCreate }: { onOpen: (id: string) => void; onCreate: () => void }) => (
      <View>
        <Pressable accessibilityRole="button" onPress={() => onOpen('news-2')}>
          <MockText>open</MockText>
        </Pressable>
        <Pressable accessibilityRole="button" onPress={onCreate}>
          <MockText>create</MockText>
        </Pressable>
      </View>
    ),
  };
});

afterEach(() => {
  jest.clearAllMocks();
});

describe('news routes', () => {
  it('opens a news item and the creation sheet from the tab', async () => {
    await render(<NewsRoute />);

    await fireEvent.press(screen.getByRole('button', { name: 'open' }));
    await fireEvent.press(screen.getByRole('button', { name: 'create' }));

    expect(mockRouter.push).toHaveBeenCalledWith('/noticias/news-2');
    expect(mockRouter.push).toHaveBeenCalledWith('/noticias/nueva');
  });

  it('closes the creation sheet and shows the saved item', async () => {
    await render(<CreateNewsRoute />);

    await fireEvent.press(screen.getByRole('button', { name: 'save' }));

    expect(mockRouter.dismiss).toHaveBeenCalledTimes(1);
    expect(mockRouter.push).toHaveBeenCalledWith('/noticias/saved-1');
    expect(mockRouter.dismiss.mock.invocationCallOrder[0]).toBeLessThan(mockRouter.push.mock.invocationCallOrder[0]);
  });

  it('goes back after saving an edit', async () => {
    await render(<EditNewsRoute />);

    await fireEvent.press(screen.getByRole('button', { name: 'edit news-1' }));

    expect(mockRouter.back).toHaveBeenCalledTimes(1);
  });

  it('opens the edit sheet and goes back after deleting from the detail', async () => {
    await render(<NewsDetailsRoute />);

    await fireEvent.press(screen.getByRole('button', { name: 'edit' }));
    await fireEvent.press(screen.getByRole('button', { name: 'deleted' }));

    expect(mockRouter.push).toHaveBeenCalledWith('/noticias/news-1/editar');
    expect(mockRouter.back).toHaveBeenCalledTimes(1);
  });
});
