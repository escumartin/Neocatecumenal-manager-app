import { fireEvent, screen } from '@testing-library/react-native';
import { AgendaListScreen } from '../agenda-list';
import {
  convivenceEvent,
  eucharistEvent,
  eventPage,
  fakeEventsApi,
  passageEvent,
  wordEvent,
} from '../support/test-support';
import { bookingsText } from '@/i18n/es/bookings';
import { communitiesText } from '@/i18n/es/communities';
import { eventsText } from '@/i18n/es/events';
import { navigationText } from '@/i18n/es/navigation';
import { formatMoment } from '@/lib/events/format-moment';
import { useReloadOnFocus } from '@/hooks/navigation/use-reload-on-focus';
import { fakeCommunitiesApi, communities, hall, renderAs } from '@/screens/bookings/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';

jest.mock('@/hooks/navigation/use-reload-on-focus', () => ({ useReloadOnFocus: jest.fn() }));

function screenWith(api = fakeEventsApi(), props: Record<string, unknown> = {}) {
  return {
    api,
    element: <AgendaListScreen api={api} communitiesApi={fakeCommunitiesApi()} {...props} />,
  };
}

describe('agenda list screen', () => {
  it('lists the upcoming events in the order the server sends them', async () => {
    const { element } = screenWith();
    await renderAs('REGISTERED', element);

    await screen.findByText(wordEvent.title);
    const rows = screen.getAllByTestId('list-row');

    expect(rows).toHaveLength(2);
    expect(rows[0].props.accessibilityLabel).toContain(wordEvent.title);
    expect(rows[1].props.accessibilityLabel).toContain(convivenceEvent.title);
  });

  it('shows the type, title, moment, place and status of each event', async () => {
    const { element } = screenWith();
    await renderAs('REGISTERED', element);

    expect(await screen.findByText(wordEvent.title)).toBeOnTheScreen();
    expect(screen.getByText(eventsText.types.WORD)).toBeOnTheScreen();
    expect(screen.getByText(formatMoment(wordEvent))).toBeOnTheScreen();
    expect(screen.getAllByText(hall.name).length).toBeGreaterThan(0);
    expect(screen.getByText(bookingsText.status.PENDING)).toBeOnTheScreen();
    expect(screen.getByText(bookingsText.status.APPROVED)).toBeOnTheScreen();
  });

  it('shows the confirmed status of a hotel booking as text', async () => {
    const api = fakeEventsApi({ list: jest.fn().mockResolvedValue(eventPage([passageEvent])) });
    await renderAs('REGISTERED', screenWith(api).element);

    expect(await screen.findByText(bookingsText.status.CONFIRMED)).toBeOnTheScreen();
    expect(screen.getByText('Hotel ficticio')).toBeOnTheScreen();
    expect(screen.getByText(formatMoment(passageEvent))).toBeOnTheScreen();
  });

  it('shows an event without place or booking without a status', async () => {
    const api = fakeEventsApi({ list: jest.fn().mockResolvedValue(eventPage([eucharistEvent])) });
    await renderAs('REGISTERED', screenWith(api).element);

    expect(await screen.findByText(eucharistEvent.title)).toBeOnTheScreen();
    expect(screen.queryByText(bookingsText.status.PENDING)).not.toBeOnTheScreen();
    expect(screen.getByText(eventsText.types.EUCHARIST)).toBeOnTheScreen();
  });

  it('says clearly that there are no upcoming events', async () => {
    const api = fakeEventsApi({ list: jest.fn().mockResolvedValue(eventPage([])) });
    await renderAs('REGISTERED', screenWith(api).element);

    expect(await screen.findByText(eventsText.list.empty)).toBeOnTheScreen();
  });

  it('shows a loading state while the server answers', async () => {
    const api = fakeEventsApi({ list: jest.fn().mockReturnValue(new Promise(() => undefined)) });
    await renderAs('REGISTERED', screenWith(api).element);

    expect(await screen.findByText(eventsText.list.loading)).toBeOnTheScreen();
  });

  it('offers a retry after a load error', async () => {
    const list = jest.fn().mockResolvedValueOnce({ ok: false, status: 500 }).mockResolvedValueOnce(eventPage([wordEvent]));
    await renderAs('REGISTERED', screenWith(fakeEventsApi({ list })).element);

    expect(await screen.findByText(`⚠ ${eventsText.list.loadError}`)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: eventsText.list.retry }));

    expect(await screen.findByText(wordEvent.title)).toBeOnTheScreen();
  });

  it('asks the server for the own community without sending one', async () => {
    const { api, element } = screenWith();
    await renderAs('REGISTERED', element);

    await screen.findByText(wordEvent.title);

    expect(api.list).toHaveBeenCalledWith({ page: 0, size: 100 });
  });

  it('offers no management action to a registered user', async () => {
    const onCreate = jest.fn();
    const api = fakeEventsApi({ list: jest.fn().mockResolvedValue(eventPage([])) });
    await renderAs('REGISTERED', screenWith(api, { onCreate }).element);

    await screen.findByText(eventsText.list.empty);

    expect(screen.queryByRole('button', { name: navigationText.newEvent })).not.toBeOnTheScreen();
  });

  it('offers a moderator to create the first event when there are none', async () => {
    const onCreate = jest.fn();
    const api = fakeEventsApi({ list: jest.fn().mockResolvedValue(eventPage([])) });
    await renderAs('MODERATOR', screenWith(api, { onCreate }).element);

    await fireEvent.press(await screen.findByRole('button', { name: navigationText.newEvent }));

    expect(onCreate).toHaveBeenCalled();
  });

  it('opens the event that is pressed', async () => {
    const onOpen = jest.fn();
    await renderAs('REGISTERED', screenWith(fakeEventsApi(), { onOpen }).element);

    await fireEvent.press(await screen.findByText(wordEvent.title));

    expect(onOpen).toHaveBeenCalledWith(wordEvent.id);
  });

  it('asks an administrator to choose a community before listing', async () => {
    const { api, element } = screenWith();
    await renderAs('ADMINISTRATOR', element);

    expect(await screen.findByText(eventsText.list.chooseCommunity)).toBeOnTheScreen();
    expect(api.list).not.toHaveBeenCalled();
  });

  it('lists the community an administrator chooses', async () => {
    const { api, element } = screenWith();
    await renderAs('ADMINISTRATOR', element);

    await fireEvent.press(await screen.findByRole('radio', { name: communitiesText.option(2) }));

    expect(await screen.findByText(wordEvent.title)).toBeOnTheScreen();
    expect(api.list).toHaveBeenCalledWith({ communityId: communities[1].id, page: 0, size: 100 });
  });

  it('loads the next page on request when there are more events', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(eventPage([wordEvent], 0, 2))
      .mockResolvedValueOnce(eventPage([convivenceEvent], 1, 2));
    await renderAs('REGISTERED', screenWith(fakeEventsApi({ list })).element);
    await screen.findByText(wordEvent.title);

    await fireEvent.press(screen.getByRole('button', { name: eventsText.list.loadMore }));

    expect(await screen.findByText(convivenceEvent.title)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: eventsText.list.loadMore })).not.toBeOnTheScreen();
  });

  it('shows a loading state in the footer while the next page is on its way', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(eventPage([wordEvent], 0, 2))
      .mockReturnValueOnce(new Promise(() => undefined));
    await renderAs('REGISTERED', screenWith(fakeEventsApi({ list })).element);
    await screen.findByText(wordEvent.title);

    await fireEvent.press(screen.getByRole('button', { name: eventsText.list.loadMore }));

    expect(await screen.findByText(eventsText.list.loadingMore)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: eventsText.list.loadMore })).not.toBeOnTheScreen();
    expect(screen.getByText(wordEvent.title)).toBeOnTheScreen();
  });

  it('shows an error in the footer with a retry when the next page fails and keeps the events', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(eventPage([wordEvent], 0, 2))
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce(eventPage([convivenceEvent], 1, 2));
    await renderAs('REGISTERED', screenWith(fakeEventsApi({ list })).element);
    await screen.findByText(wordEvent.title);
    await fireEvent.press(screen.getByRole('button', { name: eventsText.list.loadMore }));

    expect(await screen.findByText(`⚠ ${eventsText.list.loadMoreError}`)).toBeOnTheScreen();
    expect(screen.getByText(wordEvent.title)).toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('button', { name: eventsText.list.retry }));

    expect(await screen.findByText(convivenceEvent.title)).toBeOnTheScreen();
    expect(screen.queryByText(`⚠ ${eventsText.list.loadMoreError}`)).not.toBeOnTheScreen();
  });

  it('refreshes the list when the screen is focused again', async () => {
    await renderAs('REGISTERED', screenWith().element);
    await screen.findByText(wordEvent.title);

    expect(useReloadOnFocus).toHaveBeenCalledWith(expect.any(Function));
  });

  it('gives every row a label and a height of at least 48 points', async () => {
    await renderAs('REGISTERED', screenWith().element);
    await screen.findByText(wordEvent.title);

    for (const row of screen.getAllByTestId('list-row')) {
      expect(row.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(row)).toBeGreaterThanOrEqual(48);
    }
  });

  it('says the status in the label of the row and not only with a glyph', async () => {
    await renderAs('REGISTERED', screenWith().element);
    await screen.findByText(wordEvent.title);

    expect(screen.getAllByTestId('list-row')[0].props.accessibilityLabel).toContain(bookingsText.status.PENDING);
  });

  it('renders every text at 18 points or more', async () => {
    await renderAs('REGISTERED', screenWith().element);
    await screen.findByText(wordEvent.title);

    for (const text of screen.getAllByText(/\S/)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});
