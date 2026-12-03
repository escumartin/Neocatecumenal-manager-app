import { render, screen } from '@testing-library/react-native';
import { Platform } from 'react-native';
import { ListRow } from '../list-row';

jest.mock('react-native/Libraries/Components/Pressable/Pressable', () => {
  const { View } = jest.requireActual('react-native');
  return { __esModule: true, default: (props: object) => <View {...props} /> };
});

describe('list row on web', () => {
  it('reports whether a radio row is selected as aria-checked', async () => {
    const { rerender } = await render(<ListRow title="Hall" role="radio" selected={false} onPress={jest.fn()} />);
    expect(screen.getByTestId('list-row').props['aria-checked']).toBe(false);

    await rerender(<ListRow title="Hall" role="radio" selected onPress={jest.fn()} />);
    expect(screen.getByTestId('list-row').props['aria-checked']).toBe(true);
  });

  it('does not set aria-checked on a button row', async () => {
    await render(<ListRow title="Hall" onPress={jest.fn()} />);

    expect(screen.getByTestId('list-row').props['aria-checked']).toBeUndefined();
  });

  it('lets the browser name a pressable row from its visible content', async () => {
    jest.replaceProperty(Platform, 'OS', 'web');
    await render(<ListRow title="Hall" subtitle="Main" accessibilityLabel="Hall, Main" onPress={jest.fn()} />);

    expect(screen.getByTestId('list-row').props.accessibilityLabel).toBeUndefined();
  });

  it('keeps the explicit label on native', async () => {
    jest.replaceProperty(Platform, 'OS', 'ios');
    await render(<ListRow title="Hall" subtitle="Main" onPress={jest.fn()} />);

    expect(screen.getByTestId('list-row').props.accessibilityLabel).toBe('Hall, Main');
  });
});

afterEach(() => {
  jest.restoreAllMocks();
});
