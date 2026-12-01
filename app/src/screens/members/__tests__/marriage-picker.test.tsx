import { fireEvent, screen } from '@testing-library/react-native';
import { MarriagePicker } from '../marriage-picker';
import { luis, marta } from '../support/test-support';
import { renderAs } from '@/screens/communities/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';

const candidates = [
  { value: luis.id, label: 'Luis Álvarez' },
  { value: marta.id, label: 'Marta' },
];

function picker(overrides: Partial<React.ComponentProps<typeof MarriagePicker>> = {}) {
  const onChange = jest.fn();
  return {
    onChange,
    element: (
      <MarriagePicker candidates={candidates} value={null} onChange={onChange} {...overrides} />
    ),
  };
}

describe('marriage picker', () => {
  it('offers every candidate in the given order', async () => {
    const { element } = picker();
    await renderAs('MODERATOR', element);

    const names = screen.getAllByRole('radio').map((radio) => radio.props.accessibilityLabel as string);

    expect(names).toEqual(['Luis Álvarez', 'Marta']);
  });

  it('reports the chosen member by id', async () => {
    const { element, onChange } = picker();
    await renderAs('MODERATOR', element);

    await fireEvent.press(screen.getByRole('radio', { name: 'Marta' }));

    expect(onChange).toHaveBeenCalledWith(marta.id);
  });

  it('shows the chosen option as checked', async () => {
    const { element } = picker({ value: luis.id });
    await renderAs('MODERATOR', element);

    expect(screen.getByRole('radio', { name: 'Luis Álvarez' })).toBeChecked();
    expect(screen.getByRole('radio', { name: 'Marta' })).not.toBeChecked();
  });

  it('keeps options labelled, 48 px tall and texts at least 18 px', async () => {
    const { element } = picker();
    await renderAs('MODERATOR', element);

    for (const radio of screen.getAllByRole('radio')) {
      expect(radio.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(radio)).toBeGreaterThanOrEqual(48);
    }
    for (const text of screen.getAllByText(/./)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});
