import { fireEvent, screen } from '@testing-library/react-native';
import { EventFormScreen } from '../event-form';
import { pickValue } from '@/test/pick-value';
import { fakeEventsApi, fakeVenuesApi, hotel, passageEvent, restaurant } from '../support/test-support';
import { fakeCommunitiesApi, fakeRoomsApi, renderAs } from '@/screens/bookings/support/test-support';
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

async function choosePassage() {
  await fireEvent.press(await screen.findByRole('radio', { name: eventsText.types.PASSAGE }));
}

async function fillPassage(date = '2030-05-17') {
  await fireEvent.changeText(screen.getByLabelText(eventsText.create.eventTitle), 'Paso de comunidades');
  await pickValue(eventsText.create.passageStart, date);
}

async function submit(label: string = eventsText.create.submit) {
  await fireEvent.press(screen.getByRole('button', { name: label }));
}

describe('event form screen: a Passage', () => {
  it('offers the Passage as an event type', async () => {
    await renderAs('MODERATOR', screenWith().element);

    expect(await screen.findByRole('radio', { name: eventsText.types.PASSAGE })).toBeOnTheScreen();
  });

  it('asks only for the title, a hotel and the first day', async () => {
    await renderAs('MODERATOR', screenWith().element);

    await choosePassage();

    expect(await screen.findByLabelText(eventsText.create.eventTitle)).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.passageStart)).toBeOnTheScreen();
    for (const absent of [
      eventsText.create.startTime,
      eventsText.create.endTime,
      eventsText.create.readings,
      eventsText.create.body,
      eventsText.create.price,
    ]) {
      expect(screen.queryByLabelText(absent)).not.toBeOnTheScreen();
    }
    expect(screen.queryByRole('radio', { name: eventsText.modality.WEEKEND })).not.toBeOnTheScreen();
    expect(screen.queryByRole('radio', { name: eventsText.create.placeRoom })).not.toBeOnTheScreen();
  });

  it('lists only the active hotels and no restaurant', async () => {
    await renderAs('MODERATOR', screenWith().element);

    await choosePassage();

    expect(await screen.findByRole('radio', { name: new RegExp(hotel.name) })).toBeOnTheScreen();
    expect(screen.queryByRole('radio', { name: new RegExp(restaurant.name) })).not.toBeOnTheScreen();
  });

  it('says there are no hotels when the list has only restaurants', async () => {
    const venuesApi = fakeVenuesApi({ list: jest.fn().mockResolvedValue({ ok: true, venues: [restaurant] }) });
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { venuesApi }).element);

    await choosePassage();

    expect(await screen.findByText(eventsText.venues.none)).toBeOnTheScreen();
  });

  it('sends a Passage that starts on a Friday ending on the following Sunday without times', async () => {
    const { element, api, onSaved } = screenWith(
      fakeEventsApi({ create: jest.fn().mockResolvedValue({ ok: true, event: passageEvent }) }),
    );
    await renderAs('MODERATOR', element);
    await choosePassage();

    await fillPassage('2030-05-17');
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(hotel.name) }));
    await submit();

    expect(api.create).toHaveBeenCalledWith({
      type: 'PASSAGE',
      title: 'Paso de comunidades',
      venueId: hotel.id,
      date: '2030-05-17',
      endDate: '2030-05-19',
    });
    expect(onSaved).toHaveBeenCalledWith(passageEvent);
    expect(await screen.findByRole('status')).toHaveTextContent(eventsText.create.sent('CONFIRMED'));
  });

  it('sends a Passage that starts on a Saturday ending the day after', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await choosePassage();

    await fillPassage('2030-05-18');
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(hotel.name) }));
    await submit();

    expect(api.create).toHaveBeenCalledWith(expect.objectContaining({ date: '2030-05-18', endDate: '2030-05-19' }));
  });

  it('explains early that a Passage starts on a Friday or a Saturday', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await choosePassage();

    await fillPassage('2030-05-16');
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(hotel.name) }));
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.dayNotAllowed.PASSAGE}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('asks for a hotel before sending', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await choosePassage();

    await fillPassage();
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.PLACE_REQUIRED}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('asks for a title before sending', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await choosePassage();

    await pickValue(eventsText.create.passageStart, '2030-05-17');
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(hotel.name) }));
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.TITLE_REQUIRED}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('lists the days of a hotel that was taken and keeps what was typed', async () => {
    const create = jest.fn().mockResolvedValue({
      ok: false,
      status: 409,
      code: 'VENUE_OCCUPIED',
      occupiedDays: ['2030-05-18', '2030-05-19'],
    });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ create })).element);
    await choosePassage();

    await fillPassage();
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(hotel.name) }));
    await submit();

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(/18\/05\/2030/);
    expect(alert).toHaveTextContent(/19\/05\/2030/);
    expect(screen.getByLabelText(eventsText.create.eventTitle).props.value).toBe('Paso de comunidades');
  });

  it('explains a hotel that was deactivated meanwhile', async () => {
    const create = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'VENUE_INACTIVE' });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ create })).element);
    await choosePassage();

    await fillPassage();
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(hotel.name) }));
    await submit();

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.errors.VENUE_INACTIVE}`);
  });

  it('edits a Passage with its hotel and days already filled and the type fixed', async () => {
    const update = jest.fn().mockResolvedValue({ ok: true, event: { ...passageEvent, version: 1 } });
    const { element, api } = screenWith(fakeEventsApi({ update }), { event: passageEvent });
    await renderAs('MODERATOR', element);

    expect(await screen.findByLabelText(eventsText.create.eventTitle)).toHaveProp('value', passageEvent.title);
    expect(screen.queryByRole('radio', { name: eventsText.types.PASSAGE })).not.toBeOnTheScreen();
    expect(screen.getByRole('radio', { name: new RegExp(hotel.name) })).toBeChecked();
    await fireEvent.changeText(screen.getByLabelText(eventsText.create.eventTitle), 'Paso renombrado');
    await submit(eventsText.edit.submit);

    expect(api.update).toHaveBeenCalledWith(
      passageEvent.id,
      {
        version: 0,
        title: 'Paso renombrado',
        venueId: hotel.id,
        date: '2030-06-07',
        endDate: '2030-06-09',
      },
      'OCCURRENCE',
    );
  });

  it('labels every control and keeps buttons and fields at 48 points or more and texts at 18 or more', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await choosePassage();
    await screen.findByRole('radio', { name: new RegExp(hotel.name) });

    for (const button of screen.getAllByRole('button')) {
      expect(button.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(button)).toBeGreaterThanOrEqual(48);
    }
    expect(minHeightOf(screen.getByLabelText(eventsText.create.eventTitle))).toBeGreaterThanOrEqual(48);
    for (const text of screen.getAllByText(/\S/)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});
