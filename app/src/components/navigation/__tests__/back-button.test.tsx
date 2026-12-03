import { fireEvent, render, screen } from '@testing-library/react-native';
import { BackButton } from '../back-button';
import { navigationText } from '@/i18n/es/navigation';
import { minHeightOf } from '@/screens/bookings/support/layout-checks';

const mockBack = jest.fn();

jest.mock('expo-router', () => ({
  useRouter: () => ({ back: mockBack }),
}));

describe('back button', () => {
  beforeEach(() => {
    mockBack.mockClear();
  });

  it('goes back when pressed and is a 48 px target named after its visible text', async () => {
    await render(<BackButton canGoBack />);

    const button = screen.getByRole('button', { name: navigationText.back });
    await fireEvent.press(button);

    expect(mockBack).toHaveBeenCalledTimes(1);
    expect(minHeightOf(button)).toBeGreaterThanOrEqual(48);
    expect(screen.getByText(navigationText.back)).toBeOnTheScreen();
  });

  it('renders nothing on the first screen of a stack', async () => {
    await render(<BackButton canGoBack={false} />);

    expect(screen.queryByRole('button')).toBeNull();
  });
});
