import { fireEvent, screen } from '@testing-library/react-native';
import { EventScreen } from '../event-details';
import {
  convivenceEvent,
  eucharistEvent,
  fakeEventsApi,
  passageEvent,
  rejectedWord,
  seriesWordEvent,
  wordEvent,
} from '../support/test-support';
import { renderAs } from '@/screens/bookings/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';
import { bookingsText } from '@/i18n/es/bookings';
import { eventsText } from '@/i18n/es/events';
import { formatMoment } from '@/lib/events/format-moment';
import { formatPrice } from '@/lib/events/format-price';

function screenWith(api = fakeEventsApi(), props: Record<string, unknown> = {}) {
  return { api, element: <EventScreen eventId={wordEvent.id} api={api} {...props} /> };
}

function apiReturning(event: unknown) {
  return fakeEventsApi({ get: jest.fn().mockResolvedValue({ ok: true, event }) });
}

describe('event screen', () => {
  it('shows the title, type, place, moment and status of the booking', async () => {
    await renderAs('MODERATOR', screenWith().element);

    expect(await screen.findByRole('heading', { name: wordEvent.title })).toBeOnTheScreen();
    expect(screen.getByText(eventsText.types.WORD)).toBeOnTheScreen();
    expect(screen.getByText('Salón grande')).toBeOnTheScreen();
    expect(screen.getByText(formatMoment(wordEvent))).toBeOnTheScreen();
    expect(screen.getByText(bookingsText.status.PENDING)).toBeOnTheScreen();
  });

  it('shows the readings of a Word', async () => {
    await renderAs('REGISTERED', screenWith().element);

    expect(await screen.findByText(wordEvent.readings as string)).toBeOnTheScreen();
    expect(screen.getByText(eventsText.detail.readings)).toBeOnTheScreen();
  });

  it('shows the body and the price of a Convivence', async () => {
    await renderAs('REGISTERED', screenWith(apiReturning(convivenceEvent)).element);

    expect(await screen.findByText(convivenceEvent.body as string)).toBeOnTheScreen();
    expect(screen.getByText(formatPrice('15.00'))).toBeOnTheScreen();
    expect(screen.getByText(eventsText.types.CONVIVENCE)).toBeOnTheScreen();
  });

  it('shows the days and the confirmed booking of a Passage in a hotel', async () => {
    await renderAs('REGISTERED', screenWith(apiReturning(passageEvent)).element);

    expect(await screen.findByText(formatMoment(passageEvent))).toBeOnTheScreen();
    expect(screen.getByText('Hotel ficticio')).toBeOnTheScreen();
    expect(screen.getByText(bookingsText.status.CONFIRMED)).toBeOnTheScreen();
  });

  it('shows a Eucharist without place or booking status', async () => {
    await renderAs('REGISTERED', screenWith(apiReturning(eucharistEvent)).element);

    expect(await screen.findByText(eventsText.detail.noPlace)).toBeOnTheScreen();
    expect(screen.queryByText(eventsText.detail.statusLabel)).not.toBeOnTheScreen();
  });

  it('shows the reason of a rejected booking', async () => {
    await renderAs('MODERATOR', screenWith(apiReturning(rejectedWord)).element);

    expect(await screen.findByText(bookingsText.status.REJECTED)).toBeOnTheScreen();
    expect(screen.getByText(eventsText.detail.rejectionReason)).toBeOnTheScreen();
    expect(screen.getByText('Salón en obras')).toBeOnTheScreen();
  });

  it.each(['APPROVED', 'CANCELLED'] as const)('shows the current status %s', async (bookingStatus) => {
    await renderAs('MODERATOR', screenWith(apiReturning({ ...wordEvent, bookingStatus })).element);

    expect(await screen.findByText(bookingsText.status[bookingStatus])).toBeOnTheScreen();
  });

  it('says the place is unavailable when the booking was purged', async () => {
    const purged = { ...wordEvent, place: undefined, bookingStatus: undefined };
    await renderAs('MODERATOR', screenWith(apiReturning(purged)).element);

    expect(await screen.findByText(eventsText.detail.placeUnavailable)).toBeOnTheScreen();
    expect(screen.queryByText(eventsText.detail.statusLabel)).not.toBeOnTheScreen();
  });

  it('lets a registered user read the event and calls the server', async () => {
    const { api, element } = screenWith(apiReturning({ ...wordEvent, canManage: false }));
    await renderAs('REGISTERED', element);

    expect(await screen.findByRole('heading', { name: wordEvent.title })).toBeOnTheScreen();
    expect(api.get).toHaveBeenCalledWith(wordEvent.id);
  });

  it('offers no management action when the caller cannot manage the event', async () => {
    await renderAs('REGISTERED', screenWith(apiReturning({ ...wordEvent, canManage: false })).element);
    await screen.findByRole('heading', { name: wordEvent.title });

    expect(screen.queryByRole('button', { name: eventsText.detail.edit })).not.toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: eventsText.detail.delete })).not.toBeOnTheScreen();
  });

  it('offers to edit an event that can be managed', async () => {
    const onEdit = jest.fn();
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { onEdit }).element);

    await fireEvent.press(await screen.findByRole('button', { name: eventsText.detail.edit }));

    expect(onEdit).toHaveBeenCalledWith(wordEvent);
  });

  it('asks for confirmation before deleting and then goes back', async () => {
    const onDeleted = jest.fn();
    const { api, element } = screenWith(fakeEventsApi(), { onDeleted });
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: eventsText.detail.delete }));
    expect(api.remove).not.toHaveBeenCalled();
    await fireEvent.press(await screen.findByRole('button', { name: eventsText.delete.confirm }));

    expect(api.remove).toHaveBeenCalledWith(wordEvent.id, 'OCCURRENCE');
    expect(await screen.findByRole('heading', { name: wordEvent.title })).toBeOnTheScreen();
    expect(onDeleted).toHaveBeenCalled();
  });

  it('deletes only this occurrence of a series by default', async () => {
    const api = apiReturning(seriesWordEvent);
    await renderAs('MODERATOR', <EventScreen eventId={seriesWordEvent.id} api={api} />);

    await fireEvent.press(await screen.findByRole('button', { name: eventsText.detail.delete }));
    await fireEvent.press(await screen.findByRole('button', { name: eventsText.delete.confirm }));

    expect(api.remove).toHaveBeenCalledWith(seriesWordEvent.id, 'OCCURRENCE');
  });

  it('deletes this and all the future occurrences of a series when chosen', async () => {
    const api = apiReturning(seriesWordEvent);
    await renderAs('MODERATOR', <EventScreen eventId={seriesWordEvent.id} api={api} />);

    await fireEvent.press(await screen.findByRole('button', { name: eventsText.detail.delete }));
    await fireEvent.press(await screen.findByRole('radio', { name: eventsText.series.deleteScope.SERIES }));
    await fireEvent.press(await screen.findByRole('button', { name: eventsText.delete.confirm }));

    expect(api.remove).toHaveBeenCalledWith(seriesWordEvent.id, 'SERIES');
  });

  it('does not ask for the scope when the event belongs to no series', async () => {
    await renderAs('MODERATOR', screenWith().element);

    await fireEvent.press(await screen.findByRole('button', { name: eventsText.detail.delete }));

    await screen.findByRole('button', { name: eventsText.delete.confirm });
    expect(screen.queryByRole('radio')).not.toBeOnTheScreen();
  });

  it('keeps the event when the deletion is not confirmed', async () => {
    const { api, element } = screenWith();
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: eventsText.detail.delete }));
    await fireEvent.press(await screen.findByRole('button', { name: eventsText.delete.keep }));

    expect(api.remove).not.toHaveBeenCalled();
  });

  it('explains a failed deletion inside the dialog', async () => {
    const remove = jest.fn().mockResolvedValue({ ok: false, status: 403, code: 'FORBIDDEN' });
    const onDeleted = jest.fn();
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ remove }), { onDeleted }).element);

    await fireEvent.press(await screen.findByRole('button', { name: eventsText.detail.delete }));
    await fireEvent.press(await screen.findByRole('button', { name: eventsText.delete.confirm }));

    expect(await screen.findByText(`⚠ ${eventsText.errors.FORBIDDEN}`)).toBeOnTheScreen();
    expect(onDeleted).not.toHaveBeenCalled();
  });

  it('shows an unknown event as not found', async () => {
    const get = jest.fn().mockResolvedValue({ ok: false, status: 404, code: 'NOT_FOUND' });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ get })).element);

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.detail.notFound}`);
  });

  it('shows an event of another community as forbidden', async () => {
    const get = jest.fn().mockResolvedValue({ ok: false, status: 403, code: 'FORBIDDEN' });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ get })).element);

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.detail.forbidden}`);
  });

  it('offers a retry after a load error', async () => {
    const get = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, event: wordEvent });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ get })).element);

    expect(await screen.findByText(`⚠ ${eventsText.detail.loadError}`)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: eventsText.detail.retry }));

    expect(await screen.findByRole('heading', { name: wordEvent.title })).toBeOnTheScreen();
  });

  it('renders every text at 18 points or more and every button with 48 points', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await screen.findByRole('heading', { name: wordEvent.title });

    for (const text of screen.getAllByText(/\S/)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
    for (const button of screen.getAllByRole('button')) {
      expect(button.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(button)).toBeGreaterThanOrEqual(48);
    }
  });
});
