import { fireEvent, screen } from '@testing-library/react-native';
import { DeleteEventDialog } from '../delete-event-dialog';
import { wordEvent } from '../support/test-support';
import { eventsText } from '@/i18n/es/events';
import { renderAs } from '@/screens/bookings/support/test-support';
import { minHeightOf } from '@/screens/bookings/support/layout-checks';

function dialog(props: Partial<React.ComponentProps<typeof DeleteEventDialog>> = {}) {
  const handlers = { onConfirm: jest.fn(), onDismiss: jest.fn(), onScopeChange: jest.fn() };
  return {
    ...handlers,
    element: (
      <DeleteEventDialog
        eventTitle={wordEvent.title}
        busy={false}
        scope="OCCURRENCE"
        {...handlers}
        {...props}
      />
    ),
  };
}

describe('delete event dialog', () => {
  it('names the event and warns that the booking is released', async () => {
    await renderAs('MODERATOR', dialog().element);

    expect(await screen.findByText(eventsText.delete.title(wordEvent.title))).toBeOnTheScreen();
    expect(screen.getByText(eventsText.delete.warning)).toBeOnTheScreen();
  });

  it('confirms the deletion', async () => {
    const { element, onConfirm } = dialog();
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: eventsText.delete.confirm }));

    expect(onConfirm).toHaveBeenCalled();
  });

  it('keeps the event when asked', async () => {
    const { element, onDismiss, onConfirm } = dialog();
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: eventsText.delete.keep }));

    expect(onDismiss).toHaveBeenCalled();
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it('disables both buttons and says it is deleting while busy', async () => {
    await renderAs('MODERATOR', dialog({ busy: true }).element);

    expect(await screen.findByRole('button', { name: eventsText.delete.confirm })).toBeDisabled();
    expect(screen.getByText(eventsText.delete.deleting)).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: eventsText.delete.keep })).toBeDisabled();
  });

  it('shows the problem as an alert', async () => {
    await renderAs('MODERATOR', dialog({ problem: 'No se ha podido borrar' }).element);

    expect(await screen.findByRole('alert')).toHaveTextContent('⚠ No se ha podido borrar');
  });

  it('labels both buttons and gives them a height of at least 48 points', async () => {
    await renderAs('MODERATOR', dialog().element);
    await screen.findByText(eventsText.delete.warning);

    for (const button of screen.getAllByRole('button')) {
      expect(button.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(button)).toBeGreaterThanOrEqual(48);
    }
  });

  it('does not ask for the scope when the event belongs to no series', async () => {
    await renderAs('MODERATOR', dialog().element);
    await screen.findByText(eventsText.delete.warning);

    expect(screen.queryByLabelText(eventsText.series.deleteScope.title)).not.toBeOnTheScreen();
    expect(screen.queryByRole('radio')).not.toBeOnTheScreen();
  });

  it('asks whether to delete only this occurrence or all the future ones, starting with this one', async () => {
    await renderAs('MODERATOR', dialog({ inSeries: true }).element);

    expect(await screen.findByLabelText(eventsText.series.deleteScope.title)).toBeOnTheScreen();
    expect(screen.getByRole('radio', { name: eventsText.series.deleteScope.OCCURRENCE })).toBeChecked();
    expect(screen.getByRole('radio', { name: eventsText.series.deleteScope.SERIES })).not.toBeChecked();
  });

  it('reports the scope chosen', async () => {
    const { element, onScopeChange } = dialog({ inSeries: true });
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('radio', { name: eventsText.series.deleteScope.SERIES }));

    expect(onScopeChange).toHaveBeenCalledWith('SERIES');
  });

  it('shows the scope selected by the caller', async () => {
    await renderAs('MODERATOR', dialog({ inSeries: true, scope: 'SERIES' }).element);

    expect(await screen.findByRole('radio', { name: eventsText.series.deleteScope.SERIES })).toBeChecked();
  });

  it('keeps every control of the series dialog labelled and at 48 points or more', async () => {
    await renderAs('MODERATOR', dialog({ inSeries: true }).element);
    await screen.findByText(eventsText.delete.warning);

    for (const control of [...screen.getAllByRole('button'), ...screen.getAllByRole('radio')]) {
      expect(control.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(control)).toBeGreaterThanOrEqual(48);
    }
  });
});
