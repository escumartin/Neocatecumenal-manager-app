import { fireEvent, screen } from '@testing-library/react-native';
import { EventFormScreen } from '../event-form';
import { pickValue } from '@/test/pick-value';
import { convivenceEvent, fakeEventsApi, fakeVenuesApi, hotel, restaurant } from '../support/test-support';
import { fakeCommunitiesApi, fakeRoomsApi, hall, renderAs } from '@/screens/bookings/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';
import { eventsText } from '@/i18n/es/events';

jest.mock('@/lib/haptics', () => ({ hapticSuccess: jest.fn(), hapticFailure: jest.fn() }));

afterEach(() => {
  jest.clearAllMocks();
});

function screenWith(api = fakeEventsApi(), props: Record<string, unknown> = {}) {
  const onSaved = jest.fn();
  const onOpenEvent = jest.fn();
  return {
    api,
    onSaved,
    onOpenEvent,
    element: (
      <EventFormScreen
        api={api}
        roomsApi={fakeRoomsApi()}
        communitiesApi={fakeCommunitiesApi()}
        venuesApi={fakeVenuesApi()}
        onSaved={onSaved}
        onOpenEvent={onOpenEvent}
        {...props}
      />
    ),
  };
}

async function chooseConvivence() {
  await fireEvent.press(await screen.findByRole('radio', { name: eventsText.types.CONVIVENCE }));
}

async function chooseWeekend() {
  await fireEvent.press(screen.getByRole('radio', { name: eventsText.modality.WEEKEND }));
}

async function fillContent(body = 'Traer comida', price = '15,50') {
  await fireEvent.changeText(screen.getByLabelText(eventsText.create.eventTitle), 'Convivencia de curso');
  await fireEvent.changeText(screen.getByLabelText(eventsText.create.body), body);
  await fireEvent.changeText(screen.getByLabelText(eventsText.create.price), price);
}

async function fillOneDay(date = '2030-05-19') {
  await fillContent();
  await pickValue(eventsText.create.date, date);
  await pickValue(eventsText.create.startTime, '10:00');
  await pickValue(eventsText.create.endTime, '18:00');
}

async function fillWeekend(date = '2030-05-18') {
  await fillContent();
  await pickValue(eventsText.create.weekendStart, date);
}

async function submit(label: string = eventsText.create.submit) {
  await fireEvent.press(screen.getByRole('button', { name: label }));
}

describe('event form screen: a Convivence', () => {
  it('shows the body, the price and the modality instead of the readings', async () => {
    await renderAs('MODERATOR', screenWith().element);

    await chooseConvivence();

    expect(await screen.findByLabelText(eventsText.create.body)).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.price)).toBeOnTheScreen();
    expect(screen.getByRole('radio', { name: eventsText.modality.ONE_DAY })).toBeChecked();
    expect(screen.getByRole('radio', { name: eventsText.modality.WEEKEND })).not.toBeChecked();
    expect(screen.queryByLabelText(eventsText.create.readings)).not.toBeOnTheScreen();
  });

  it('asks for the price in euros with the decimal keyboard and cuts the body at 2000 characters', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await chooseConvivence();

    const price = await screen.findByLabelText(eventsText.create.price);

    expect(eventsText.create.price).toContain('euros');
    expect(price.props.keyboardType).toBe('decimal-pad');
    expect(screen.getByLabelText(eventsText.create.body).props.maxLength).toBe(2000);
  });

  it('warns not to include personal data in the body', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await chooseConvivence();

    expect(await screen.findByText(eventsText.create.bodyWarning)).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.body).props.accessibilityHint).toContain(
      eventsText.create.bodyWarning,
    );
  });

  it('offers no place, a room or a venue for a one-day Convivence', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await chooseConvivence();

    expect(await screen.findByRole('radio', { name: eventsText.create.placeNone })).toBeChecked();
    expect(screen.getByRole('radio', { name: eventsText.create.placeRoom })).toBeOnTheScreen();
    expect(screen.getByRole('radio', { name: eventsText.create.placeVenue })).toBeOnTheScreen();
  });

  it('sends a one-day Convivence with its body and the normalized price', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseConvivence();

    await fillOneDay();
    await submit();

    expect(api.create).toHaveBeenCalledWith({
      type: 'CONVIVENCE',
      title: 'Convivencia de curso',
      date: '2030-05-19',
      startTime: '10:00',
      endTime: '18:00',
      body: 'Traer comida',
      price: '15.50',
    });
  });

  it('sends the room of a one-day Convivence when one is chosen', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseConvivence();

    await fillOneDay();
    await fireEvent.press(screen.getByRole('radio', { name: eventsText.create.placeRoom }));
    await fireEvent.press(await screen.findByRole('radio', { name: hall.name }));
    await submit();

    expect(api.create).toHaveBeenCalledWith(expect.objectContaining({ roomId: hall.id }));
  });

  it('asks a weekend Convivence for a hotel or restaurant and hides the room and the times', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await chooseConvivence();

    await chooseWeekend();

    expect(await screen.findByRole('radio', { name: new RegExp(hotel.name) })).toBeOnTheScreen();
    expect(screen.getByRole('radio', { name: new RegExp(restaurant.name) })).toBeOnTheScreen();
    expect(screen.queryByRole('radio', { name: eventsText.create.placeRoom })).not.toBeOnTheScreen();
    expect(screen.queryByLabelText(eventsText.create.startTime)).not.toBeOnTheScreen();
    expect(screen.queryByLabelText(eventsText.create.endTime)).not.toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.weekendStart)).toBeOnTheScreen();
  });

  it('sends a weekend Convivence with the following Sunday and without times', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseConvivence();

    await chooseWeekend();
    await fillWeekend();
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(restaurant.name) }));
    await submit();

    expect(api.create).toHaveBeenCalledWith({
      type: 'CONVIVENCE',
      title: 'Convivencia de curso',
      venueId: restaurant.id,
      date: '2030-05-18',
      endDate: '2030-05-19',
      body: 'Traer comida',
      price: '15.50',
    });
  });

  it('asks for a venue before sending a weekend Convivence', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseConvivence();

    await chooseWeekend();
    await fillWeekend();
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.PLACE_REQUIRED}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('explains early that a one-day Convivence is held on a Sunday', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseConvivence();

    await fillOneDay('2030-05-18');
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.dayNotAllowed.CONVIVENCE}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('explains early that a weekend Convivence starts on a Saturday', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseConvivence();

    await chooseWeekend();
    await fillWeekend('2030-05-19');
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(hotel.name) }));
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.dayNotAllowed.WEEKEND}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('asks for the body without calling the server', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseConvivence();

    await fillOneDay();
    await fireEvent.changeText(screen.getByLabelText(eventsText.create.body), '  ');
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.BODY_REQUIRED}`)).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.body).props['aria-invalid']).toBe(true);
    expect(api.create).not.toHaveBeenCalled();
  });

  it.each([
    ['', 'PRICE_REQUIRED'],
    ['-1', 'PRICE_INVALID'],
    ['15.005', 'PRICE_INVALID'],
  ])('rejects the price %j without calling the server', async (price, code) => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseConvivence();

    await fillOneDay();
    await fireEvent.changeText(screen.getByLabelText(eventsText.create.price), price);
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors[code]}`)).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.price).props['aria-invalid']).toBe(true);
    expect(api.create).not.toHaveBeenCalled();
  });

  it('accepts a free Convivence with price 0', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseConvivence();

    await fillOneDay();
    await fireEvent.changeText(screen.getByLabelText(eventsText.create.price), '0');
    await submit();

    expect(api.create).toHaveBeenCalledWith(expect.objectContaining({ price: '0.00' }));
  });

  it('tells the month is taken and opens the existing Convivence', async () => {
    const existingEventId = convivenceEvent.id;
    const create = jest
      .fn()
      .mockResolvedValue({ ok: false, status: 409, code: 'CONVIVENCE_MONTH_TAKEN', existingEventId });
    const { element, onOpenEvent, onSaved } = screenWith(fakeEventsApi({ create }));
    await renderAs('MODERATOR', element);
    await chooseConvivence();

    await fillOneDay();
    await submit();

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.monthTaken.message}`);
    await fireEvent.press(screen.getByRole('button', { name: eventsText.monthTaken.open }));
    expect(onOpenEvent).toHaveBeenCalledWith(existingEventId);
    expect(onSaved).not.toHaveBeenCalled();
    expect(screen.getByLabelText(eventsText.create.body).props.value).toBe('Traer comida');
  });

  it('lists the days of a venue that was taken', async () => {
    const create = jest.fn().mockResolvedValue({
      ok: false,
      status: 409,
      code: 'VENUE_OCCUPIED',
      occupiedDays: ['2030-05-18', '2030-05-19'],
    });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ create })).element);
    await chooseConvivence();

    await chooseWeekend();
    await fillWeekend();
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(restaurant.name) }));
    await submit();

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(/18\/05\/2030/);
    expect(alert).toHaveTextContent(/19\/05\/2030/);
  });

  it('explains a venue that was deactivated meanwhile', async () => {
    const create = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'VENUE_INACTIVE' });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ create })).element);
    await chooseConvivence();

    await chooseWeekend();
    await fillWeekend();
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(hotel.name) }));
    await submit();

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.errors.VENUE_INACTIVE}`);
  });

  it('offers a retry when the hotels and restaurants cannot be loaded', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, venues: [hotel] });
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { venuesApi: fakeVenuesApi({ list }) }).element);
    await chooseConvivence();

    await chooseWeekend();
    expect(await screen.findByText(`⚠ ${eventsText.venues.loadError}`)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: eventsText.venues.retry }));

    expect(await screen.findByRole('radio', { name: new RegExp(hotel.name) })).toBeOnTheScreen();
  });

  it('says so when there are no hotels or restaurants', async () => {
    const list = jest.fn().mockResolvedValue({ ok: true, venues: [] });
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { venuesApi: fakeVenuesApi({ list }) }).element);
    await chooseConvivence();

    await chooseWeekend();

    expect(await screen.findByText(eventsText.venues.none)).toBeOnTheScreen();
  });

  it('shows the values of the Convivence when editing', async () => {
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { event: convivenceEvent }).element);

    expect(await screen.findByLabelText(eventsText.create.body)).toHaveProp('value', 'Traer comida para compartir');
    expect(screen.getByLabelText(eventsText.create.price)).toHaveProp('value', '15.00');
    expect(screen.getByRole('radio', { name: hall.name })).toBeChecked();
    expect(screen.queryByRole('radio', { name: eventsText.modality.WEEKEND })).not.toBeOnTheScreen();
  });

  it('sends the edited Convivence with its version', async () => {
    const { element, api } = screenWith(fakeEventsApi(), { event: convivenceEvent });
    await renderAs('MODERATOR', element);

    await fireEvent.changeText(await screen.findByLabelText(eventsText.create.price), '20');
    await submit(eventsText.edit.submit);

    expect(api.update).toHaveBeenCalledWith(
      convivenceEvent.id,
      {
        version: 2,
        title: convivenceEvent.title,
        roomId: hall.id,
        date: '2030-05-19',
        startTime: '09:00',
        endTime: '18:00',
        body: 'Traer comida para compartir',
        price: '20.00',
      },
      'OCCURRENCE',
    );
  });

  it('edits a weekend Convivence in a hotel keeping its venue', async () => {
    const weekend = {
      ...convivenceEvent,
      date: '2030-05-18',
      endDate: '2030-05-19',
      startTime: undefined,
      endTime: undefined,
      roomId: undefined,
      place: { kind: 'HOTEL' as const, id: hotel.id, name: hotel.name },
    };
    const { element, api } = screenWith(fakeEventsApi(), { event: weekend });
    await renderAs('MODERATOR', element);

    expect(await screen.findByRole('radio', { name: new RegExp(hotel.name) })).toBeChecked();
    await submit(eventsText.edit.submit);

    expect(api.update).toHaveBeenCalledWith(
      convivenceEvent.id,
      expect.objectContaining({ venueId: hotel.id, date: '2030-05-18', endDate: '2030-05-19' }),
      'OCCURRENCE',
    );
  });

  it('gives every control a label and a height of at least 48 points and every text 18 points', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await chooseConvivence();
    await screen.findByLabelText(eventsText.create.body);

    for (const control of [...screen.getAllByRole('button'), ...screen.getAllByRole('radio')]) {
      expect(control.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(control)).toBeGreaterThanOrEqual(48);
    }
    for (const label of [eventsText.create.body, eventsText.create.price, eventsText.create.eventTitle]) {
      expect(minHeightOf(screen.getByLabelText(label))).toBeGreaterThanOrEqual(48);
    }
    for (const text of screen.getAllByText(/\S/)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});
