import { Platform, Pressable, Switch, View } from 'react-native';
import { Text } from '@/components/ui/text';
import { cn } from '@/lib/utils';

type SwitchRowProps = {
  label: string;
  value: boolean;
  disabled?: boolean;
  onValueChange: (value: boolean) => void;
};

function SwitchTrack({ value, disabled }: { value: boolean; disabled: boolean }) {
  return (
    <View
      testID="switch-track"
      aria-hidden
      className={cn(
        'h-8 w-12 flex-row items-center rounded-full p-1',
        value ? 'justify-end bg-primary' : 'justify-start bg-input',
        disabled && 'opacity-50',
      )}
    >
      <View className="h-6 w-6 rounded-full bg-background" />
    </View>
  );
}

export function SwitchRow({ label, value, disabled = false, onValueChange }: SwitchRowProps) {
  return (
    <Pressable
      role="switch"
      aria-checked={value}
      accessibilityLabel={label}
      accessibilityState={{ checked: value, disabled }}
      disabled={disabled}
      onPress={() => onValueChange(!value)}
      className="min-h-12 flex-row items-center gap-3 bg-card px-4 py-3 active:bg-accent"
    >
      <Text variant="strong" className="min-w-0 flex-1">
        {label}
      </Text>
      {Platform.OS === 'web' ? (
        <SwitchTrack value={value} disabled={disabled} />
      ) : (
        <Switch accessible={false} value={value} disabled={disabled} onValueChange={onValueChange} />
      )}
    </Pressable>
  );
}
