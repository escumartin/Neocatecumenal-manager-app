import { fireEvent, render, screen } from '@testing-library/react-native';
import { Platform } from 'react-native';
import { Stepper } from '../stepper';
import { minHeightOf } from '@/screens/bookings/support/layout-checks';

const labels = {
  label: 'Número de grupos',
  decrementLabel: 'Menos grupos',
  incrementLabel: 'Más grupos',
  minimumHint: 'Ya no se puede bajar más',
  maximumHint: 'Ya no se puede subir más',
};

function stepper(value: number) {
  const onIncrement = jest.fn();
  const onDecrement = jest.fn();
  return {
    onIncrement,
    onDecrement,
    element: (
      <Stepper {...labels} value={value} min={2} max={20} onIncrement={onIncrement} onDecrement={onDecrement} />
    ),
  };
}

describe('stepper', () => {
  it('shows the value between a minus and a plus button with their own labels', async () => {
    await render(stepper(5).element);

    expect(screen.getByRole('button', { name: labels.decrementLabel })).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: labels.incrementLabel })).toBeOnTheScreen();
    expect(screen.getByText('5')).toBeOnTheScreen();
  });

  it('asks for one step up or down when a button is pressed', async () => {
    const { element, onIncrement, onDecrement } = stepper(5);
    await render(element);

    await fireEvent.press(screen.getByRole('button', { name: labels.incrementLabel }));
    await fireEvent.press(screen.getByRole('button', { name: labels.decrementLabel }));

    expect(onIncrement).toHaveBeenCalledTimes(1);
    expect(onDecrement).toHaveBeenCalledTimes(1);
  });

  it('keeps both buttons at least 48 px tall and wide', async () => {
    await render(stepper(5).element);

    for (const name of [labels.decrementLabel, labels.incrementLabel]) {
      const button = screen.getByRole('button', { name });
      expect(minHeightOf(button)).toBeGreaterThanOrEqual(48);
      expect(String(button.props.className)).toContain('min-w-12');
    }
  });

  it('exposes the value as adjustable with increment and decrement actions', async () => {
    const { element, onIncrement, onDecrement } = stepper(5);
    await render(element);

    const adjustable = screen.getByRole('adjustable', { name: labels.label });

    expect(adjustable.props.accessibilityValue).toEqual({ min: 2, max: 20, now: 5 });
    expect(adjustable.props.accessibilityActions).toEqual([{ name: 'increment' }, { name: 'decrement' }]);
    await fireEvent(adjustable, 'accessibilityAction', { nativeEvent: { actionName: 'increment' } });
    await fireEvent(adjustable, 'accessibilityAction', { nativeEvent: { actionName: 'decrement' } });
    expect(onIncrement).toHaveBeenCalledTimes(1);
    expect(onDecrement).toHaveBeenCalledTimes(1);
  });

  it('disables and announces the minus button at the minimum', async () => {
    const { element, onDecrement } = stepper(2);
    await render(element);

    const button = screen.getByRole('button', { name: labels.decrementLabel });

    expect(button).toBeDisabled();
    expect(button.props.accessibilityHint).toBe(labels.minimumHint);
    await fireEvent.press(button);
    expect(onDecrement).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: labels.incrementLabel })).toBeEnabled();
  });

  it('disables and announces the plus button at the maximum', async () => {
    const { element, onIncrement } = stepper(20);
    await render(element);

    const button = screen.getByRole('button', { name: labels.incrementLabel });

    expect(button).toBeDisabled();
    expect(button.props.accessibilityHint).toBe(labels.maximumHint);
    await fireEvent.press(button);
    expect(onIncrement).not.toHaveBeenCalled();
  });

  it('ignores the accessibility actions beyond the limits', async () => {
    const { element, onIncrement } = stepper(20);
    await render(element);

    await fireEvent(screen.getByRole('adjustable', { name: labels.label }), 'accessibilityAction', {
      nativeEvent: { actionName: 'increment' },
    });

    expect(onIncrement).not.toHaveBeenCalled();
  });

  it('shows the label above the value and does not make the value a heading', async () => {
    await render(stepper(5).element);

    expect(screen.getByText(labels.label)).toBeOnTheScreen();
    expect(screen.queryAllByRole('heading')).toHaveLength(0);
  });

  describe('on the web', () => {
    beforeEach(() => {
      jest.replaceProperty(Platform, 'OS', 'web');
    });

    afterEach(() => {
      jest.restoreAllMocks();
    });

    it('does not expose a slider role and announces the value politely', async () => {
      await render(stepper(5).element);

      expect(screen.queryByRole('adjustable')).not.toBeOnTheScreen();
      expect(screen.getByText('5').props.accessibilityLiveRegion).toBe('polite');
    });

    it('exposes the value as a spinbutton with its range', async () => {
      await render(stepper(5).element);

      const value = screen.getByTestId('stepper-value');

      expect(value.props.role).toBe('spinbutton');
      expect(value.props['aria-valuenow']).toBe(5);
      expect(value.props['aria-valuemin']).toBe(2);
      expect(value.props['aria-valuemax']).toBe(20);
    });

    it.each([
      ['ArrowUp', 'onIncrement'],
      ['ArrowDown', 'onDecrement'],
    ] as const)('answers %s with a step', async (key, handler) => {
      const { element, ...handlers } = stepper(5);
      await render(element);

      await fireEvent(screen.getByTestId('stepper-value'), 'keyDown', { nativeEvent: { key }, preventDefault: jest.fn() });

      expect(handlers[handler]).toHaveBeenCalledTimes(1);
    });

    it('jumps to the limits with Home and End', async () => {
      const { element, ...handlers } = stepper(5);
      await render(element);
      const value = screen.getByTestId('stepper-value');

      await fireEvent(value, 'keyDown', { nativeEvent: { key: 'End' }, preventDefault: jest.fn() });
      await fireEvent(value, 'keyDown', { nativeEvent: { key: 'Home' }, preventDefault: jest.fn() });

      expect(handlers.onIncrement).toHaveBeenCalledTimes(15);
      expect(handlers.onDecrement).toHaveBeenCalledTimes(3);
    });
  });
});
