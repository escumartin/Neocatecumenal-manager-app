import { Platform, View } from 'react-native';
import { Button } from '@/components/ui/button';
import { Text } from '@/components/ui/text';

type StepperProps = {
  label: string;
  value: number;
  min: number;
  max: number;
  decrementLabel: string;
  incrementLabel: string;
  minimumHint: string;
  maximumHint: string;
  onIncrement: () => void;
  onDecrement: () => void;
};

function Stepper({
  label,
  value,
  min,
  max,
  decrementLabel,
  incrementLabel,
  minimumHint,
  maximumHint,
  onIncrement,
  onDecrement,
}: StepperProps) {
  const atMinimum = value <= min;
  const atMaximum = value >= max;

  function increment() {
    if (!atMaximum) {
      onIncrement();
    }
  }

  function decrement() {
    if (!atMinimum) {
      onDecrement();
    }
  }

  const isWeb = Platform.OS === 'web';

  function onKeyDown(event: { nativeEvent: { key: string }; preventDefault?: () => void }) {
    const key = event.nativeEvent.key;
    if (key === 'ArrowUp' || key === 'ArrowDown') {
      event.preventDefault?.();
      return key === 'ArrowUp' ? increment() : decrement();
    }
    if (key === 'End' || key === 'Home') {
      event.preventDefault?.();
      const steps = key === 'End' ? max - value : value - min;
      for (let step = 0; step < steps; step += 1) {
        key === 'End' ? onIncrement() : onDecrement();
      }
    }
  }

  const webProps = isWeb
    ? ({
        tabIndex: 0,
        onKeyDown,
        role: 'spinbutton',
        'aria-valuenow': value,
        'aria-valuemin': min,
        'aria-valuemax': max,
      } as object)
    : {
        accessibilityRole: 'adjustable' as const,
        accessibilityValue: { min, max, now: value },
        accessibilityActions: [{ name: 'increment' }, { name: 'decrement' }],
        onAccessibilityAction: (event: { nativeEvent: { actionName: string } }) =>
          event.nativeEvent.actionName === 'increment' ? increment() : decrement(),
      };

  return (
    <View className="gap-2">
      <Text className="text-center text-muted-foreground">{label}</Text>
      <View className="flex-row items-center justify-center gap-6">
        <Button
          variant="outline"
          className="min-w-12 px-0"
          accessibilityLabel={decrementLabel}
          accessibilityHint={atMinimum ? minimumHint : undefined}
          disabled={atMinimum}
          onPress={decrement}
        >
          <Text>−</Text>
        </Button>
        <View
          testID="stepper-value"
          accessible
          accessibilityLabel={label}
          className="min-h-12 min-w-12 items-center justify-center"
          {...webProps}
        >
          <Text accessibilityLiveRegion="polite" className="font-serif text-title">
            {String(value)}
          </Text>
        </View>
        <Button
          variant="outline"
          className="min-w-12 px-0"
          accessibilityLabel={incrementLabel}
          accessibilityHint={atMaximum ? maximumHint : undefined}
          disabled={atMaximum}
          onPress={increment}
        >
          <Text>+</Text>
        </Button>
      </View>
    </View>
  );
}

export { Stepper };
export type { StepperProps };
