import { fireEvent, render, screen } from '@testing-library/react-native';
import { Keyboard } from 'react-native';
import { SessionProvider, type SessionApi } from '@/hooks/session/use-session';
import { EventFormScreen } from '../event-form';
import { pickValue } from '@/test/pick-value';
import { fakeEventsApi, wordEvent } from '../support/test-support';
import {
  chapel,
  communities,
  fakeCommunitiesApi,
  fakeRoomsApi,
  hall,
  renderAs,
} from '@/screens/bookings/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';
import { communitiesText } from '@/i18n/es/communities';
import { eventsText } from '@/i18n/es/events';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';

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
        onSaved={onSaved}
        {...props}
      />
    ),
  };
}

type Values = { title: string; readings: string; date: string; startTime: string; endTime: string };

const DEFAULTS: Values = {
  title: 'Palabra',
  readings: 'Salmo 1',
  date: '2030-05-13',
  startTime: '18:00',
  endTime: '20:00',
};

async function fill(overrides: Partial<Values> = {}) {
  const values = { ...DEFAULTS, ...overrides };
  await fireEvent.press(await screen.findByRole('radio', { name: hall.name }));
  await fireEvent.changeText(screen.getByLabelText(eventsText.create.eventTitle), values.title);
  await fireEvent.changeText(screen.getByLabelText(eventsText.create.readings), values.readings);
  if (values.date) {
    await pickValue(eventsText.create.date, values.date);
  }
  if (values.startTime) {
    await pickValue(eventsText.create.startTime, values.startTime);
  }
  if (values.endTime) {
    await pickValue(eventsText.create.endTime, values.endTime);
  }
}

async function submit(label: string = eventsText.create.submit) {
  await fireEvent.press(screen.getByRole('button', { name: label }));
}

describe('event form screen: creating a Word', () => {
  it('starts on a Word with its rooms and fields and offers the other types', async () => {
    await renderAs('MODERATOR', screenWith().element);

    expect(await screen.findByRole('radio', { name: hall.name })).toBeOnTheScreen();
    expect(screen.getByRole('radio', { name: chapel.name })).toBeOnTheScreen();
    expect(screen.getByRole('heading', { name: eventsText.create.title })).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.readings)).toBeOnTheScreen();
    expect(screen.getByRole('radio', { name: eventsText.types.WORD })).toBeChecked();
    expect(screen.getByRole('radio', { name: eventsText.types.EUCHARIST })).not.toBeChecked();
    expect(screen.getByRole('radio', { name: eventsText.types.CONVIVENCE })).not.toBeChecked();
    expect(screen.getByRole('radio', { name: eventsText.types.PASSAGE })).not.toBeChecked();
  });

  it('shows its own loading message while the session is resolved', async () => {
    const sessionApi = {
      logIn: jest.fn(),
      logOut: jest.fn(),
      getMe: jest.fn().mockReturnValue(new Promise(() => undefined)),
    } as unknown as SessionApi;
    const store = { read: jest.fn().mockResolvedValue(null), save: jest.fn(), clear: jest.fn() };

    await render(<SessionProvider api={sessionApi} store={store}>{screenWith().element}</SessionProvider>);

    expect(await screen.findByText(eventsText.create.loadingForm)).toBeOnTheScreen();
    expect(screen.getByTestId('state-view-spinner')).toBeOnTheScreen();
    expect(screen.queryByText(eventsText.create.loadingRooms)).not.toBeOnTheScreen();
  });

  it('refuses a registered user without calling the server', async () => {
    const { element, api } = screenWith();
    await renderAs('REGISTERED', element);

    expect(await screen.findByText(`⚠ ${eventsText.forbidden}`)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: eventsText.create.submit })).not.toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('cuts the title at 120 characters and the readings at 1000', async () => {
    await renderAs('MODERATOR', screenWith().element);

    expect((await screen.findByLabelText(eventsText.create.eventTitle)).props.maxLength).toBe(120);
    expect(screen.getByLabelText(eventsText.create.readings).props.maxLength).toBe(1000);
  });

  it('sends the Word of a moderator and shows the status of its booking', async () => {
    const { element, onSaved, api } = screenWith();
    await renderAs('MODERATOR', element);

    await fill();
    await submit();

    expect(api.create).toHaveBeenCalledWith({
      type: 'WORD',
      title: 'Palabra',
      roomId: hall.id,
      date: '2030-05-13',
      startTime: '18:00',
      endTime: '20:00',
      readings: 'Salmo 1',
    });
    expect(await screen.findByRole('status')).toHaveTextContent(eventsText.create.sent('PENDING'));
    expect(onSaved).toHaveBeenCalledWith(wordEvent);
    expect(hapticSuccess).toHaveBeenCalled();
  });

  it('does not offer a community to a moderator', async () => {
    await renderAs('MODERATOR', screenWith().element);

    await screen.findByRole('radio', { name: hall.name });
    expect(screen.queryByRole('radio', { name: communitiesText.option(1) })).not.toBeOnTheScreen();
  });

  it('asks an administrator to choose a community before sending', async () => {
    const { element, api } = screenWith();
    await renderAs('ADMINISTRATOR', element);

    await fill();
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.COMMUNITY_REQUIRED}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('sends the chosen community for an administrator', async () => {
    const { element, api } = screenWith();
    await renderAs('ADMINISTRATOR', element);

    await fill();
    await fireEvent.press(await screen.findByRole('radio', { name: communitiesText.option(2) }));
    await submit();

    expect(api.create).toHaveBeenCalledWith(expect.objectContaining({ communityId: communities[1].id }));
  });

  it('asks for a room without calling the server', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);

    await fireEvent.changeText(await screen.findByLabelText(eventsText.create.eventTitle), 'Palabra');
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.ROOM_REQUIRED}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('asks for a title when it is blank and flags only the title', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);

    await fill({ title: '   ' });
    await submit();

    const title = await screen.findByLabelText(eventsText.create.eventTitle);
    expect(title.props['aria-invalid']).toBe(true);
    expect(title.props.accessibilityHint).toContain(eventsText.fieldErrors.TITLE_REQUIRED);
    expect(screen.getByLabelText(eventsText.create.date).props['aria-invalid']).toBeFalsy();
    expect(api.create).not.toHaveBeenCalled();
    expect(hapticFailure).toHaveBeenCalled();
  });

  it('explains early that a Word only has the title Palabra or Penitencial', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);

    await fill({ title: 'Misa' });
    await submit();

    const title = await screen.findByLabelText(eventsText.create.eventTitle);
    expect(title.props['aria-invalid']).toBe(true);
    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.TITLE_NOT_ALLOWED}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it('explains early that a Word is not held on a weekend', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);

    await fill({ date: '2030-05-18' });
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.dayNotAllowed.WORD}`)).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.date).props['aria-invalid']).toBe(true);
    expect(api.create).not.toHaveBeenCalled();
  });

  it('asks for the readings without calling the server', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);

    await fill({ readings: '  ' });
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.READINGS_REQUIRED}`)).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.readings).props['aria-invalid']).toBe(true);
    expect(api.create).not.toHaveBeenCalled();
  });

  it('asks for the date without calling the server when none is chosen', async () => {
    const { element, api } = screenWith();
    await renderAs('MODERATOR', element);

    await fill({ date: '' });
    await submit();

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.INVALID_FORMAT}`)).toBeOnTheScreen();
    expect(api.create).not.toHaveBeenCalled();
  });

  it.each(['END_NOT_AFTER_START', 'START_NOT_IN_FUTURE'])('explains the server error %s', async (code) => {
    const create = jest.fn().mockResolvedValue({
      ok: false,
      status: 422,
      code: 'VALIDATION_FAILED',
      fieldErrors: [{ field: 'endTime', code }],
    });
    const { element, onSaved } = screenWith(fakeEventsApi({ create }));
    await renderAs('MODERATOR', element);

    await fill();
    await submit();

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.fieldErrors[code]}`);
    expect(screen.getByLabelText(eventsText.create.eventTitle).props.value).toBe('Palabra');
    expect(onSaved).not.toHaveBeenCalled();
  });

  it.each([
    ['date', 'DAY_NOT_ALLOWED'],
    ['title', 'TITLE_NOT_ALLOWED'],
    ['readings', 'REQUIRED'],
    ['readings', 'TOO_LONG'],
  ])('explains the server error %s %s', async (field, code) => {
    const create = jest.fn().mockResolvedValue({
      ok: false,
      status: 422,
      code: 'VALIDATION_FAILED',
      fieldErrors: [{ field, code }],
    });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ create })).element);

    await fill();
    await submit();

    const alert = await screen.findByRole('alert');
    expect(alert).not.toHaveTextContent(eventsText.errors.VALIDATION_FAILED);
    expect(alert).not.toHaveTextContent(eventsText.errors.UNKNOWN);
  });

  it('explains a room that was deactivated meanwhile', async () => {
    const create = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'ROOM_INACTIVE' });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ create })).element);

    await fill();
    await submit();

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.errors.ROOM_INACTIVE}`);
  });

  it('shows the dates in conflict when the room is occupied and keeps the form filled', async () => {
    const create = jest.fn().mockResolvedValue({
      ok: false,
      status: 409,
      code: 'ROOM_OCCUPIED',
      conflicts: [{ date: '2030-05-13', startTime: '18:00', endTime: '20:00' }],
    });
    const { element, onSaved } = screenWith(fakeEventsApi({ create }));
    await renderAs('MODERATOR', element);

    await fill();
    await submit();

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(/13\/05\/2030/);
    expect(alert).toHaveTextContent(/18:00/);
    expect(screen.getByLabelText(eventsText.create.readings).props.value).toBe('Salmo 1');
    expect(screen.queryByRole('status')).not.toBeOnTheScreen();
    expect(onSaved).not.toHaveBeenCalled();
  });

  it('explains an unexpected failure of the call', async () => {
    const create = jest.fn().mockRejectedValue(new Error('network down'));
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ create })).element);

    await fill();
    await submit();

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.errors.UNKNOWN}`);
  });

  it('offers a retry when the rooms cannot be loaded', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, rooms: [hall, chapel] });
    await renderAs(
      'MODERATOR',
      <EventFormScreen api={fakeEventsApi()} roomsApi={fakeRoomsApi({ list })} communitiesApi={fakeCommunitiesApi()} />,
    );

    expect(await screen.findByText(`⚠ ${eventsText.create.roomsError}`)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: eventsText.create.retry }));

    expect(await screen.findByRole('radio', { name: hall.name })).toBeOnTheScreen();
  });

  it('warns not to include personal data in the title and in the readings', async () => {
    await renderAs('MODERATOR', screenWith().element);

    expect(await screen.findByText(eventsText.create.titleWarning)).toBeOnTheScreen();
    expect(screen.getByText(eventsText.create.readingsWarning)).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.eventTitle).props.accessibilityHint).toContain(
      eventsText.create.titleWarning,
    );
    expect(screen.getByLabelText(eventsText.create.readings).props.accessibilityHint).toContain(
      eventsText.create.readingsWarning,
    );
  });

  it('dismisses the keyboard when the title is submitted', async () => {
    const dismiss = jest.spyOn(Keyboard, 'dismiss');
    await renderAs('MODERATOR', screenWith().element);

    await fireEvent(await screen.findByLabelText(eventsText.create.eventTitle), 'submitEditing');

    expect(dismiss).toHaveBeenCalled();
  });

  it('gives every button a role, a label and a height of at least 48 points', async () => {
    await renderAs('ADMINISTRATOR', screenWith().element);
    await screen.findByRole('radio', { name: hall.name });
    await screen.findByRole('radio', { name: communitiesText.option(1) });

    const controls = [...screen.getAllByRole('button'), ...screen.getAllByRole('radio')];

    expect(controls.length).toBeGreaterThanOrEqual(6);
    for (const control of controls) {
      expect(control.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(control)).toBeGreaterThanOrEqual(48);
    }
  });

  it('labels every field and keeps its height of at least 48 points', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await screen.findByRole('radio', { name: hall.name });

    for (const label of [
      eventsText.create.eventTitle,
      eventsText.create.readings,
      eventsText.create.date,
      eventsText.create.startTime,
      eventsText.create.endTime,
    ]) {
      expect(minHeightOf(screen.getByLabelText(label))).toBeGreaterThanOrEqual(48);
    }
  });

  it('renders every text at 18 points or more', async () => {
    await renderAs('ADMINISTRATOR', screenWith().element);
    await screen.findByRole('radio', { name: communitiesText.option(1) });

    const texts = screen.getAllByText(/\S/);

    expect(texts.length).toBeGreaterThan(8);
    for (const text of texts) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });

  it('groups the choices under section headers', async () => {
    await renderAs('MODERATOR', screenWith().element);
    await screen.findByRole('radio', { name: hall.name });

    for (const header of [
      eventsText.create.eventTitle,
      eventsText.create.room,
      eventsText.create.when,
      eventsText.create.readings,
    ]) {
      expect(screen.getByRole('heading', { name: header })).toBeOnTheScreen();
    }
  });
});

describe('event form screen: editing a Word', () => {
  it('shows the edit title and the values of the event', async () => {
    await renderAs('MODERATOR', screenWith(fakeEventsApi(), { event: wordEvent }).element);

    expect(await screen.findByRole('heading', { name: eventsText.edit.title })).toBeOnTheScreen();
    expect(screen.getByLabelText(eventsText.create.eventTitle).props.value).toBe(wordEvent.title);
    expect(screen.getByLabelText(eventsText.create.readings).props.value).toBe(wordEvent.readings);
    expect(screen.getByRole('radio', { name: hall.name })).toBeChecked();
    expect(screen.getByLabelText(eventsText.create.date).props.accessibilityValue).toEqual({
      text: '13 de mayo de 2030',
    });
  });

  it('does not offer a community to an administrator editing an event', async () => {
    await renderAs('ADMINISTRATOR', screenWith(fakeEventsApi(), { event: wordEvent }).element);

    await screen.findByRole('heading', { name: eventsText.edit.title });
    expect(screen.queryByRole('radio', { name: communitiesText.option(1) })).not.toBeOnTheScreen();
  });

  it('sends the changes with the version that was read', async () => {
    const { element, api, onSaved } = screenWith(fakeEventsApi(), { event: wordEvent });
    await renderAs('MODERATOR', element);

    await fireEvent.changeText(await screen.findByLabelText(eventsText.create.readings), 'Salmo 51');
    await submit(eventsText.edit.submit);

    expect(api.update).toHaveBeenCalledWith(
      wordEvent.id,
      {
        version: 0,
        title: wordEvent.title,
        roomId: hall.id,
        date: '2030-05-13',
        startTime: '18:00',
        endTime: '20:00',
        readings: 'Salmo 51',
      },
      'OCCURRENCE',
    );
    expect(await screen.findByRole('status')).toHaveTextContent(eventsText.edit.saved);
    expect(onSaved).toHaveBeenCalledWith({ ...wordEvent, version: 1 });
  });

  it('explains a concurrent modification and keeps the form filled', async () => {
    const update = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'CONCURRENT_MODIFICATION' });
    const { element, onSaved } = screenWith(fakeEventsApi({ update }), { event: wordEvent });
    await renderAs('MODERATOR', element);

    await fireEvent.changeText(await screen.findByLabelText(eventsText.create.readings), 'Salmo 51');
    await submit(eventsText.edit.submit);

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.errors.CONCURRENT_MODIFICATION}`);
    expect(screen.getByLabelText(eventsText.create.readings).props.value).toBe('Salmo 51');
    expect(onSaved).not.toHaveBeenCalled();
  });

  it('explains an event that already started', async () => {
    const update = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'EVENT_ALREADY_STARTED' });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ update }), { event: wordEvent }).element);

    await submit(eventsText.edit.submit);

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${eventsText.errors.EVENT_ALREADY_STARTED}`);
  });

  it('shows the conflicting dates when the new slot is occupied', async () => {
    const update = jest.fn().mockResolvedValue({
      ok: false,
      status: 409,
      code: 'ROOM_OCCUPIED',
      conflicts: [{ date: '2030-05-13', startTime: '19:00', endTime: '21:00' }],
    });
    await renderAs('MODERATOR', screenWith(fakeEventsApi({ update }), { event: wordEvent }).element);

    await submit(eventsText.edit.submit);

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(/13\/05\/2030/);
    expect(alert).toHaveTextContent(/19:00/);
  });

  it('applies the same early rules when editing', async () => {
    const { element, api } = screenWith(fakeEventsApi(), { event: { ...wordEvent, title: 'Misa' } });
    await renderAs('MODERATOR', element);

    await submit(eventsText.edit.submit);

    expect(await screen.findByText(`⚠ ${eventsText.fieldErrors.TITLE_NOT_ALLOWED}`)).toBeOnTheScreen();
    expect(api.update).not.toHaveBeenCalled();
  });
});
