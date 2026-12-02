import { fireEvent, screen } from '@testing-library/react-native';
import { EditEventScreen } from '../edit-event';
import { fakeEventsApi, wordEvent } from '../support/test-support';
import { fakeRoomsApi, renderAs } from '@/screens/bookings/support/test-support';
import { eventsText } from '@/i18n/es/events';

jest.mock('@/lib/haptics', () => ({ hapticSuccess: jest.fn(), hapticFailure: jest.fn() }));

function screenWith(api = fakeEventsApi()) {
  return <EditEventScreen eventId={wordEvent.id} api={api} roomsApi={fakeRoomsApi()} />;
}

describe('edit event screen', () => {
  it('shows the form with the values of the event', async () => {
    await renderAs('MODERATOR', screenWith());

    expect(await screen.findByRole('heading', { name: eventsText.edit.title })).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.eventTitle).props.value).toBe(wordEvent.title);
  });

  it('says the event no longer exists when the server does not find it', async () => {
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ get: jest.fn().mockResolvedValue({ ok: false, status: 404 }) })));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.detail.notFound}`);
  });

  it('says the user has no permission when the server forbids the event', async () => {
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ get: jest.fn().mockResolvedValue({ ok: false, status: 403 }) })));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.detail.forbidden}`);
    expect(screen.queryByText(eventsText.detail.notFound, { exact: false })).not.toBeOnTheScreen();
  });

  it('offers a retry when the event cannot be loaded', async () => {
    const get = jest.fn().mockResolvedValueOnce({ ok: false, status: 500 }).mockResolvedValueOnce({ ok: true, event: wordEvent });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ get })));

    await fireEvent.press(await screen.findByRole('button', { name: eventsText.detail.retry }));

    expect(await screen.findByRole('heading', { name: eventsText.edit.title })).toBeOnTheScreen();
  });
});
