import { fireEvent, screen } from '@testing-library/react-native';
import * as SecureStore from 'expo-secure-store';
import { GroupsScreen } from '../index';
import { deferred, DRAW_TOKEN, fakeRandomGroupsApi, threeGroups } from '../support/test-support';
import { groupsText } from '@/i18n/es/groups';
import { renderAs } from '@/screens/communities/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';

jest.mock('expo-secure-store', () => ({
  getItemAsync: jest.fn().mockResolvedValue(null),
  setItemAsync: jest.fn(),
  deleteItemAsync: jest.fn(),
}));

afterEach(() => jest.clearAllMocks());

function withToken(token: string | null = DRAW_TOKEN, overrides: Parameters<typeof fakeRandomGroupsApi>[0] = {}) {
  const draw = jest.fn().mockImplementation(async () => ({
    ok: true,
    groups: threeGroups.map((group) => ({ ...group })),
    unevenSizes: false,
    ...(token ? { drawToken: token } : {}),
  }));
  return fakeRandomGroupsApi({ draw, ...overrides });
}

async function showResult(api: ReturnType<typeof fakeRandomGroupsApi>, role: 'REGISTERED' | 'MODERATOR' = 'MODERATOR') {
  const view = await renderAs(role, <GroupsScreen api={api} />);
  await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
  await screen.findAllByTestId('group-card');
  return view;
}

describe('groups screen mark as used', () => {
  it('offers to mark the draw as used only when the draw carries a token', async () => {
    await showResult(withToken());

    expect(screen.getByRole('button', { name: groupsText.markUsed })).toBeEnabled();
  });

  it('offers nothing to mark for the registered user, who gets no token', async () => {
    await showResult(withToken(null), 'REGISTERED');

    expect(screen.queryByRole('button', { name: groupsText.markUsed })).not.toBeOnTheScreen();
    expect(screen.getByRole('button', { name: groupsText.copy })).toBeOnTheScreen();
  });

  it('offers nothing to mark before there is a result', async () => {
    await renderAs('MODERATOR', <GroupsScreen api={withToken()} />);

    expect(screen.queryByRole('button', { name: groupsText.markUsed })).not.toBeOnTheScreen();
  });

  it('marks the draw with its token and confirms it in words', async () => {
    const api = withToken();
    await showResult(api);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.markUsed }));

    const confirmation = await screen.findByText(groupsText.marked);
    expect(api.markUsed).toHaveBeenCalledWith(DRAW_TOKEN);
    expect(confirmation.props.role).toBe('status');
    expect(confirmation.props.accessibilityLiveRegion).toBe('polite');
  });

  it('disables the button once the draw is marked and does not send it again', async () => {
    const api = withToken();
    await showResult(api);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.markUsed }));
    await screen.findByText(groupsText.marked);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.markedButton }));

    expect(screen.getByRole('button', { name: groupsText.markedButton })).toBeDisabled();
    expect(screen.queryByRole('button', { name: groupsText.markUsed })).not.toBeOnTheScreen();
    expect(api.markUsed).toHaveBeenCalledTimes(1);
  });

  it('shows the marking state and disables the button while the draw is being marked', async () => {
    const pending = deferred();
    const api = withToken(DRAW_TOKEN, { markUsed: jest.fn().mockReturnValue(pending.promise) as never });
    await showResult(api);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.markUsed }));

    expect(await screen.findByText(groupsText.marking)).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: groupsText.markUsed })).toBeDisabled();
  });

  it('explains an error and lets the same draw be marked again with the same token', async () => {
    const markUsed = jest.fn().mockResolvedValueOnce({ ok: false, status: 500 }).mockResolvedValueOnce({ ok: true });
    await showResult(withToken(DRAW_TOKEN, { markUsed }));

    await fireEvent.press(screen.getByRole('button', { name: groupsText.markUsed }));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${groupsText.markError}`);
    expect(screen.getAllByTestId('group-card')).toHaveLength(3);
    expect(screen.getByRole('button', { name: groupsText.markUsed })).toBeEnabled();
    await fireEvent.press(screen.getByRole('button', { name: groupsText.markUsed }));
    expect(await screen.findByText(groupsText.marked)).toBeOnTheScreen();
    expect(markUsed).toHaveBeenNthCalledWith(1, DRAW_TOKEN);
    expect(markUsed).toHaveBeenNthCalledWith(2, DRAW_TOKEN);
  });

  it('explains a failure of the request without personal data', async () => {
    const markUsed = jest.fn().mockRejectedValue(new Error('Ana Pérez network down'));
    await showResult(withToken(DRAW_TOKEN, { markUsed }));

    await fireEvent.press(screen.getByRole('button', { name: groupsText.markUsed }));

    expect(await screen.findByText(`⚠ ${groupsText.markError}`)).toBeOnTheScreen();
    expect(screen.queryByText(/network down/)).not.toBeOnTheScreen();
  });

  it('asks to draw again when the token expired and does not offer to retry it', async () => {
    const markUsed = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'DRAW_EXPIRED' });
    await showResult(withToken(DRAW_TOKEN, { markUsed }));

    await fireEvent.press(screen.getByRole('button', { name: groupsText.markUsed }));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${groupsText.markExpired}`);
    expect(screen.getByRole('button', { name: groupsText.markUsed })).toBeDisabled();
    expect(screen.getByRole('button', { name: groupsText.redraw })).toBeEnabled();
  });

  it('drops the token and the marked state when drawing again', async () => {
    const draw = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, groups: threeGroups, drawToken: 'first' })
      .mockResolvedValueOnce({ ok: true, groups: threeGroups, drawToken: 'second' });
    const api = fakeRandomGroupsApi({ draw });
    await showResult(api);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.markUsed }));
    await screen.findByText(groupsText.marked);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.redraw }));

    await screen.findAllByTestId('group-card');
    expect(screen.queryByText(groupsText.marked)).not.toBeOnTheScreen();
    expect(screen.getByRole('button', { name: groupsText.markUsed })).toBeEnabled();
    await fireEvent.press(screen.getByRole('button', { name: groupsText.markUsed }));
    expect(api.markUsed).toHaveBeenNthCalledWith(1, 'first');
    expect(api.markUsed).toHaveBeenNthCalledWith(2, 'second');
  });

  it('drops the token when the new draw comes back without one', async () => {
    const draw = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, groups: threeGroups, drawToken: 'first' })
      .mockResolvedValueOnce({ ok: true, groups: threeGroups });
    await showResult(fakeRandomGroupsApi({ draw }));

    await fireEvent.press(screen.getByRole('button', { name: groupsText.redraw }));

    await screen.findAllByTestId('group-card');
    expect(screen.queryByRole('button', { name: groupsText.markUsed })).not.toBeOnTheScreen();
  });

  it('drops the token when leaving the screen', async () => {
    const api = withToken();
    const view = await showResult(api);
    await view.unmount();

    await renderAs('MODERATOR', <GroupsScreen api={api} />);

    expect(screen.queryByRole('button', { name: groupsText.markUsed })).not.toBeOnTheScreen();
  });

  it('keeps the token out of any storage', async () => {
    const setItem = jest.spyOn(Storage.prototype, 'setItem');
    await showResult(withToken());
    await fireEvent.press(screen.getByRole('button', { name: groupsText.markUsed }));

    await screen.findByText(groupsText.marked);
    expect(SecureStore.setItemAsync).not.toHaveBeenCalled();
    expect(setItem).not.toHaveBeenCalled();
  });

  it('gives the button a label, 48 px and 18 px text', async () => {
    await showResult(withToken());

    const button = screen.getByRole('button', { name: groupsText.markUsed });

    expect(button.props.accessibilityLabel).toBe(groupsText.markUsed);
    expect(minHeightOf(button)).toBeGreaterThanOrEqual(48);
    expect(fontSizeOf(screen.getByText(groupsText.markUsed))).toBeGreaterThanOrEqual(18);
  });
});
