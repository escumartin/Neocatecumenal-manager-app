import { fireEvent, render, screen } from '@testing-library/react-native';
import EditEventRoute from '@/app/(app)/(tabs)/agenda/[eventId]/editar';

const mockRouter = { back: jest.fn(), dismiss: jest.fn(), push: jest.fn() };

jest.mock('expo-router', () => ({
  useRouter: () => mockRouter,
  useLocalSearchParams: () => ({ eventId: 'event-1' }),
}));

jest.mock('@/screens/events/edit-event', () => {
  const { Pressable, Text: MockText } = jest.requireActual('react-native');
  return {
    EditEventScreen: ({ onOpenEvent }: { onOpenEvent: (eventId: string) => void }) => (
      <Pressable accessibilityRole="button" onPress={() => onOpenEvent('existing-1')}>
        <MockText>open existing</MockText>
      </Pressable>
    ),
  };
});

afterEach(() => {
  jest.clearAllMocks();
});

describe('edit event route', () => {
  it('closes the sheet before opening the event that already exists', async () => {
    await render(<EditEventRoute />);

    await fireEvent.press(screen.getByRole('button', { name: 'open existing' }));

    expect(mockRouter.dismiss).toHaveBeenCalledTimes(1);
    expect(mockRouter.push).toHaveBeenCalledWith('/agenda/existing-1');
    expect(mockRouter.dismiss.mock.invocationCallOrder[0]).toBeLessThan(mockRouter.push.mock.invocationCallOrder[0]);
  });
});
