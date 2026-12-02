import { fireEvent, screen } from '@testing-library/react-native';
import { EventFormScreen } from '../event-form';
import { pickValue } from '@/test/pick-value';
import { fakeEventsApi, fakeVenuesApi, seriesWordEvent, wordEvent } from '../support/test-support';
import { fakeCommunitiesApi, fakeRoomsApi, hall, renderAs } from '@/screens/bookings/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';
import { eventsText } from '@/i18n/es/events';

jest.mock('@/lib/haptics', () => ({ hapticSuccess: jest.fn(), hapticFailure: jest.fn() }));

afterEach(() => {
  jest.clearAllMocks();
});

function screenWith(api = fakeEventsApi(), props: Record<string, unknown> = {}) {
  const onSaved = jest.fn();
  return {
    api,
    onSaved,
    element: (
      <EventFormScreen
        api={api}
        roomsApi={fakeRoomsApi()}
        communitiesApi={fakeCommunitiesApi()}
        venuesApi={fakeVenuesApi()}
        onSaved={onSaved}
        {...props}
      />
    ),
  };
}

async function fillWord(date = '2030-05-13') {
  await fireEvent.changeText(await screen.findByLabelText(eventsText.create.eventTitle), 'Palabra');
  await fireEvent.press(await screen.findByRole('radio', { name: hall.name }));
  await pickValue(eventsText.create.date, date);
  await pickValue(eventsText.create.startTime, '18:00');
  await pickValue(eventsText.create.endTime, '20:00');
  await fireEvent.changeText(screen.getByLabelText(eventsText.create.readings), 'Salmo 1');
}

async function repeatUntil(date: string) {
  await fireEvent.press(await screen.findByRole('switch', { name: eventsText.series.repeat }));
  await pickValue(eventsText.series.until, date);
}

async function submit(label: string = eventsText.create.submit) {
  await fireEvent.press(screen.getByRole('button', { name: label }));
}

describe('event form screen: a weekly Word', () => {
  it('offers the weekly repetition off by default and shows the end date only when it is on', async () => {
    await renderAs('MODERATOR', screenWith().element);

    const toggle = await screen.findByRole('switch', { name: eventsText.series.repeat });
    expect(toggle).not.toBeChecked();
    expect(screen.queryByLabelText(eventsText.series.until)).not.toBeOnTheScreen();
    await fireEvent.press(toggle);

    expect(await screen.findByLabelText(eventsText.series.until)).toBeOnTheScreen();
    expect(screen.getByText(eventsText.series.untilHint)).toBeOnTheScreen();
  });

  it('does not offer the repetition for the other types', async () => {
    await renderAs('MODERATOR', screenWith().element);

    await fireEvent.press(await screen.findByRole('radio', { name: eventsText.types.EUCHARIST }));

    expect(screen.queryByRole('switch', { name: eventsText.series.repeat })).not.toBeOnTheScreen();
  });

  it('sends the recurrence with the end date', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await fillWord();

    await repeatUntil('2030-07-01');
    await submit();

    expect(api.create).toHaveBeenCalledWith(
      expect.objectContaining({ type: 'WORD', date: '2030-05-13', recurrence: { until: '2030-07-01' } }),
    );
  });

  it('sends no recurrence when the repetition is off', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await fillWord();

    await submit();

    expect(api.create).toHaveBeenCalledWith(expect.not.objectContaining({ recurrence: expect.anything() }));
  });

  it('requires the end date when the repetition is on', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await fillWord();
    await fireEvent.press(await screen.findByRole('switch', { name: eventsText.series.repeat }));

    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.RECURRENCE_UNTIL_REQUIRED}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('rejects an end date before the first day', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await fillWord('2030-05-13');

    await repeatUntil('2030-05-06');
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.RECURRENCE_UNTIL_BEFORE_DATE}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('rejects an end date more than a year after the first day', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await fillWord('2030-05-13');

    await repeatUntil('2031-05-14');
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.RECURRENCE_TOO_LONG}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('lists every date of the room that conflicts with the series', async () => {
    const create = jest.fn().mockResolvedValue({
      ok: false,
      status: 409,
      code: 'ROOM_OCCUPIED',
      conflicts: [
        { date: '2030-05-27', startTime: '18:00', endTime: '20:00' },
        { date: '2030-06-10', startTime: '18:00', endTime: '20:00' },
      ],
    });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ create })).element);
    await fillWord();

    await repeatUntil('2030-07-01');
    await submit();

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(/27\/05\/2030/);
    expect(alert).toHaveTextContent(/10\/06\/2030/);
  });

  it('labels the switch and the end date and keeps targets at 48 points and texts at 18', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await fireEvent.press(await screen.findByRole('switch', { name: eventsText.series.repeat }));
    await screen.findByLabelText(eventsText.series.until);

    expect(minHeightOf(screen.getByRole('switch', { name: eventsText.series.repeat }))).toBeGreaterThanOrEqual(48);
    expect(minHeightOf(screen.getByLabelText(eventsText.series.until))).toBeGreaterThanOrEqual(48);
    for (const text of screen.getAllByText(/\S/)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});

describe('event form screen: editing an occurrence of a series', () => {
  it('locks the date, the slot and the room and explains why', async () => {
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { event: seriesWordEvent }).element);

    expect(await screen.findByText(eventsText.series.locked)).toBeOnTheScreen();
    expect(screen.queryByLabelText(eventsText.create.date)).not.toBeOnTheScreen();
    expect(screen.queryByLabelText(eventsText.create.startTime)).not.toBeOnTheScreen();
    expect(screen.queryByLabelText(eventsText.create.endTime)).not.toBeOnTheScreen();
    expect(screen.queryByRole('radio', { name: hall.name })).not.toBeOnTheScreen();
    expect(screen.getByText(eventsText.series.lockedMoment(seriesWordEvent.date, '18:00', '20:00'))).toBeOnTheScreen();
    expect(screen.getByText(hall.name)).toBeOnTheScreen();
    expect(screen.queryByRole('switch', { name: eventsText.series.repeat })).not.toBeOnTheScreen();
  });

  it('does not lock an event that belongs to no series', async () => {
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { event: wordEvent }).element);

    expect(await screen.findByLabelText(eventsText.create.date)).toBeOnTheScreen();
    expect(screen.queryByText(eventsText.series.locked)).not.toBeOnTheScreen();
    expect(screen.queryByLabelText(eventsText.series.scope.title)).not.toBeOnTheScreen();
  });

  it('offers to change only this occurrence or all the future ones, starting with this one', async () => {
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { event: seriesWordEvent }).element);

    expect(await screen.findByRole('radio', { name: eventsText.series.scope.OCCURRENCE })).toBeChecked();
    expect(screen.getByRole('radio', { name: eventsText.series.scope.SERIES })).not.toBeChecked();
  });

  it('saves the texts of only this occurrence by default with the unchanged schedule', async () => {
    const { element, api } = screenWith(fakeEventsApi(), { event: seriesWordEvent });
    await renderAs('MODERATOR', element);

    await fireEvent.changeText(await screen.findByLabelText(eventsText.create.readings), 'Salmo 51');
    await submit(eventsText.edit.submit);

    expect(api.update).toHaveBeenCalledWith(
      seriesWordEvent.id,
      {
        version: 0,
        title: 'Penitencial',
        roomId: hall.id,
        date: '2030-05-13',
        startTime: '18:00',
        endTime: '20:00',
        readings: 'Salmo 51',
      },
      'OCCURRENCE',
    );
  });

  it('saves the texts of this and all the future occurrences when chosen', async () => {
    const { element, api } = screenWith(fakeEventsApi(), { event: seriesWordEvent });
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('radio', { name: eventsText.series.scope.SERIES }));
    await submit(eventsText.edit.submit);

    expect(api.update).toHaveBeenCalledWith(seriesWordEvent.id, expect.any(Object), 'SERIES');
  });

  it('explains that the schedule of a series cannot change when the server refuses it', async () => {
    const update = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'SERIES_SCHEDULE_LOCKED' });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ update }), { event: seriesWordEvent }).element);

    await submit(eventsText.edit.submit);

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.errors.SERIES_SCHEDULE_LOCKED}`);
  });

  it('uses the single scope for an event that is not in a series', async () => {
    const { element, api } = screenWith(fakeEventsApi(), { event: wordEvent });
    await renderAs('MODERATOR', element);

    await submit(eventsText.edit.submit);

    expect(api.update).toHaveBeenCalledWith(wordEvent.id, expect.any(Object), 'OCCURRENCE');
  });

  it('labels the scope choice and keeps its rows at 48 points and the texts at 18', async () => {
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { event: seriesWordEvent }).element);
    await screen.findByText(eventsText.series.locked);

    expect(screen.getByLabelText(eventsText.series.scope.title)).toBeOnTheScreen();
    for (const radio of screen.getAllByRole('radio')) {
      expect(minHeightOf(radio)).toBeGreaterThanOrEqual(48);
    }
    for (const text of screen.getAllByText(/\S/)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});
