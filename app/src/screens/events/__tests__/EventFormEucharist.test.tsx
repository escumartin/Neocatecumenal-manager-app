import { fireEvent, screen, within } from '@testing-library/react-native';
import { EventFormScreen } from '../event-form';
import { pickValue } from '@/test/pick-value';
import { eucharistEvent, fakeEventsApi, fakeVenuesApi, restaurant } from '../support/test-support';
import {
  communities,
  fakeCommunitiesApi,
  fakeRoomsApi,
  hall,
  renderAs,
} from '@/screens/bookings/support/test-support';
import { minHeightOf } from '@/screens/bookings/support/layout-checks';
import { communitiesText } from '@/i18n/es/communities';
import { eventsText } from '@/i18n/es/events';

jest.mock('@/lib/haptics', () => ({ hapticSuccess: jest.fn(), hapticFailure: jest.fn() }));

afterEach(() => {
  jest.clearAllMocks();
});

function screenWith(api = fakeEventsApi(), props: Record<string, unknown> = {}) {
  return {
    api,
    element: (
      <EventFormScreen
        api={api}
        roomsApi={fakeRoomsApi()}
        communitiesApi={fakeCommunitiesApi()}
        venuesApi={fakeVenuesApi()}
        {...props}
      />
    ),
  };
}

async function chooseEucharist() {
  await fireEvent.press(await screen.findByRole('radio', { name: eventsText.types.EUCHARIST }));
}

async function fillSchedule(date = '2030-05-18') {
  await fireEvent.changeText(screen.getByLabelText(eventsText.create.eventTitle), 'Eucaristía');
  await pickValue(eventsText.create.date, date);
  await pickValue(eventsText.create.startTime, '19:00');
  await pickValue(eventsText.create.endTime, '21:00');
}

async function chooseActingCommunity(name: string) {
  const group = await screen.findByLabelText(communitiesText.pickerTitle);
  await fireEvent.press(within(group).getByRole('radio', { name }));
}

async function submit() {
  await fireEvent.press(screen.getByRole('button', { name: eventsText.create.submit }));
}

const FIRST = communitiesText.option(1);
const SECOND = communitiesText.option(2);

describe('event form screen: a Eucharist', () => {
  it('offers the Eucharist as a type and shows its participants instead of the readings', async () => {
    await renderAs('MODERATOR', screenWith().element);

    await chooseEucharist();

    expect(await screen.findByRole('switch', { name: FIRST })).toBeOnTheScreen();
    expect(screen.getByRole('switch', { name: SECOND })).toBeOnTheScreen();
    expect(screen.queryByLabelText(eventsText.create.readings)).not.toBeOnTheScreen();
    expect(screen.queryByLabelText(eventsText.create.body)).not.toBeOnTheScreen();
  });

  it('keeps the own community of a moderator marked and locked', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await chooseEucharist();

    const own = await screen.findByRole('switch', { name: FIRST });

    expect(own).toBeChecked();
    expect(own).toBeDisabled();
    expect(screen.getByRole('switch', { name: SECOND })).not.toBeChecked();
    expect(screen.getByText(eventsText.create.ownCommunityLocked)).toBeOnTheScreen();
  });

  it('lets a moderator add and remove other communities', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await chooseEucharist();

    await fireEvent.press(await screen.findByRole('switch', { name: SECOND }));
    expect(screen.getByRole('switch', { name: SECOND })).toBeChecked();
    await fireEvent.press(screen.getByRole('switch', { name: SECOND }));
    expect(screen.getByRole('switch', { name: SECOND })).not.toBeChecked();
  });

  it('starts an administrator with no participant marked and nothing locked', async () => {
    await renderAs('ADMINISTRATOR', screenWith().element);
    await chooseEucharist();

    expect(await screen.findByRole('switch', { name: FIRST })).not.toBeChecked();
    expect(screen.getByRole('switch', { name: FIRST })).toBeEnabled();
    expect(screen.queryByText(eventsText.create.ownCommunityLocked)).not.toBeOnTheScreen();
  });

  it('sends the Eucharist of a moderator without a place', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseEucharist();

    await fillSchedule();
    await fireEvent.press(await screen.findByRole('switch', { name: SECOND }));
    await submit();

    expect(api.create).toHaveBeenCalledWith({
      type: 'EUCHARIST',
      title: 'Eucaristía',
      date: '2030-05-18',
      startTime: '19:00',
      endTime: '21:00',
      participantCommunityIds: [communities[0].id, communities[1].id],
    });
  });

  it('sends the room of the Eucharist when one is chosen', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseEucharist();

    await fillSchedule();
    await fireEvent.press(screen.getByRole('radio', { name: eventsText.create.placeRoom }));
    await fireEvent.press(await screen.findByRole('radio', { name: hall.name }));
    await submit();

    expect(api.create).toHaveBeenCalledWith(expect.objectContaining({ roomId: hall.id }));
  });

  it('sends a restaurant instead of a room when a venue is chosen', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseEucharist();

    await fillSchedule();
    await fireEvent.press(screen.getByRole('radio', { name: eventsText.create.placeVenue }));
    await fireEvent.press(await screen.findByRole('radio', { name: new RegExp(restaurant.name) }));
    await submit();

    const sent = (api.create as jest.Mock).mock.calls[0][0];
    expect(sent.venueId).toBe(restaurant.id);
    expect(sent.roomId).toBeUndefined();
  });

  it('shows the holder choice to an administrator only when there is a place and participants', async () => {
    await renderAs('ADMINISTRATOR', screenWith().element);
    await chooseEucharist();
    await fireEvent.press(await screen.findByRole('switch', { name: FIRST }));
    await fireEvent.press(screen.getByRole('switch', { name: SECOND }));

    expect(screen.queryByLabelText(eventsText.create.holder)).not.toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('radio', { name: eventsText.create.placeRoom }));

    const holder = await screen.findByLabelText(eventsText.create.holder);
    expect(within(holder).getByRole('radio', { name: FIRST })).toBeOnTheScreen();
    expect(within(holder).getByRole('radio', { name: SECOND })).toBeOnTheScreen();
  });

  it('does not show the holder choice to a moderator', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await chooseEucharist();
    await fireEvent.press(await screen.findByRole('radio', { name: eventsText.create.placeRoom }));

    await screen.findByRole('radio', { name: hall.name });
    expect(screen.queryByLabelText(eventsText.create.holder)).not.toBeOnTheScreen();
  });

  it('sends the holder chosen by an administrator', async () => {
    const { element, api } = screenWith();
    await renderAs('ADMINISTRATOR', element);
    await chooseEucharist();

    await fillSchedule();
    await fireEvent.press(await screen.findByRole('switch', { name: FIRST }));
    await fireEvent.press(screen.getByRole('switch', { name: SECOND }));
    await fireEvent.press(screen.getByRole('radio', { name: eventsText.create.placeRoom }));
    await fireEvent.press(await screen.findByRole('radio', { name: hall.name }));
    const holder = screen.getByLabelText(eventsText.create.holder);
    await fireEvent.press(within(holder).getByRole('radio', { name: SECOND }));
    await chooseActingCommunity(FIRST);
    await submit();

    expect(api.create).toHaveBeenCalledWith(
      expect.objectContaining({
        roomId: hall.id,
        bookingCommunityId: communities[1].id,
        communityId: communities[0].id,
        participantCommunityIds: [communities[0].id, communities[1].id],
      }),
    );
  });

  it('forgets a holder that stops participating', async () => {
    const { element, api } = screenWith();
    await renderAs('ADMINISTRATOR', element);
    await chooseEucharist();

    await fillSchedule();
    await fireEvent.press(await screen.findByRole('switch', { name: FIRST }));
    await fireEvent.press(screen.getByRole('switch', { name: SECOND }));
    await fireEvent.press(screen.getByRole('radio', { name: eventsText.create.placeRoom }));
    await fireEvent.press(await screen.findByRole('radio', { name: hall.name }));
    await fireEvent.press(
      within(screen.getByLabelText(eventsText.create.holder)).getByRole('radio', { name: SECOND }),
    );
    await fireEvent.press(screen.getByRole('switch', { name: SECOND }));
    await chooseActingCommunity(FIRST);
    await submit();

    expect((api.create as jest.Mock).mock.calls[0][0].bookingCommunityId).toBeUndefined();
  });

  it('asks an administrator for at least one participant without calling the server', async () => {
    const { element, api } = screenWith();
    await renderAs('ADMINISTRATOR', element);
    await chooseEucharist();

    await fillSchedule();
    await chooseActingCommunity(FIRST);
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.PARTICIPANTS_REQUIRED}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('explains early that a Eucharist is held on a Saturday', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);
    await chooseEucharist();

    await fillSchedule('2030-05-19');
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.dayNotAllowed.EUCHARIST}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it.each(['OWN_COMMUNITY_REQUIRED', 'PARTICIPANTS_REQUIRED', 'HOLDER_NOT_PARTICIPANT', 'COMMUNITY_DEACTIVATED'])(
    'explains the server error %s',
    async (code) => {
      const create = jest.fn().mockResolvedValue({
        ok: false,
        status: 422,
        code: 'VALIDATION_FAILED',
        fieldErrors: [{ field: 'participantCommunityIds', code }],
      });
      await renderAs('MODERATOR', screenWith(fakeEventsApi({ create })).element);
      await chooseEucharist();

      await fillSchedule();
      await submit();

      expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.fieldErrors[code]}`);
    },
  );

  it('keeps the own community of a moderator locked when editing', async () => {
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { event: eucharistEvent }).element);

    const own = await screen.findByRole('switch', { name: FIRST });
    expect(own).toBeChecked();
    expect(own).toBeDisabled();
    expect(screen.getByRole('switch', { name: SECOND })).toBeChecked();
  });

  it('sends the participants with the version when editing', async () => {
    const { element, api } = screenWith(fakeEventsApi(), { event: eucharistEvent });
    await renderAs('ADMINISTRATOR', element);

    await fireEvent.press(await screen.findByRole('switch', { name: FIRST }));
    await fireEvent.press(screen.getByRole('button', { name: eventsText.edit.submit }));

    expect(api.update).toHaveBeenCalledWith(
      eucharistEvent.id,
      {
        version: 0,
        title: eucharistEvent.title,
        date: '2030-05-18',
        startTime: '19:00',
        endTime: '21:00',
        participantCommunityIds: [communities[1].id],
      },
      'OCCURRENCE',
    );
  });

  it('does not offer the holder choice to an administrator editing an event with a place', async () => {
    const withPlace = {
      ...eucharistEvent,
      roomId: hall.id,
      place: { kind: 'ROOM' as const, id: hall.id, name: hall.name },
    };
    await renderAs('ADMINISTRATOR', screenWith(fakeEventsApi(), { event: withPlace }).element);

    await screen.findByRole('switch', { name: FIRST });
    expect(screen.queryByLabelText(eventsText.create.holder)).not.toBeOnTheScreen();
  });

  it('says there are no communities to choose from', async () => {
    const communitiesApi = { list: jest.fn().mockResolvedValue({ ok: true, communities: [] }) };
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { event: eucharistEvent, communitiesApi }).element);

    expect(await screen.findByText(eventsText.create.noCommunities)).toBeOnTheScreen();
  });

  it('does not offer to change the type when editing', async () => {
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { event: eucharistEvent }).element);

    await screen.findByRole('heading', { name: eventsText.edit.title });
    expect(screen.queryByRole('radio', { name: eventsText.types.WORD })).not.toBeOnTheScreen();
  });

  it('gives every switch and radio a label and a height of at least 48 points', async () => {
    await renderAs('ADMINISTRATOR', screenWith().element);
    await chooseEucharist();
    await screen.findByRole('switch', { name: FIRST });

    for (const control of [...screen.getAllByRole('switch'), ...screen.getAllByRole('radio')]) {
      expect(control.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(control)).toBeGreaterThanOrEqual(48);
    }
  });
});
