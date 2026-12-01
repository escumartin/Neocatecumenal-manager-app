import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { Alert, Platform } from 'react-native';
import { GroupsScreen } from '../index';
import { HistoryScreen } from '../history';
import { fakeRandomGroupsApi, usedDraws } from '../support/test-support';
import { groupsText } from '@/i18n/es/groups';
import { fakeCommunitiesApi, five, renderAs } from '@/screens/communities/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';

jest.mock('@/lib/haptics', () => ({ hapticSuccess: jest.fn(), hapticFailure: jest.fn() }));
jest.mock('expo-secure-store', () => ({
  getItemAsync: jest.fn().mockResolvedValue(null),
  setItemAsync: jest.fn(),
  deleteItemAsync: jest.fn(),
}));

afterEach(() => {
  jest.clearAllMocks();
  jest.restoreAllMocks();
});

const deleteLabel = groupsText.history.deleteLabel('30/11/2026');

describe('used draws history', () => {
  it('shows the loading state while the draws arrive', async () => {
    const api = fakeRandomGroupsApi({ listUsed: jest.fn().mockReturnValue(new Promise(() => undefined)) });
    await renderAs('MODERATOR', <HistoryScreen api={api} />);

    expect(await screen.findByText(groupsText.history.loading)).toBeOnTheScreen();
  });

  it('shows a card per draw with its date, its groups and the names, newest first', async () => {
    await renderAs('MODERATOR', <HistoryScreen api={fakeRandomGroupsApi()} />);

    const cards = await screen.findAllByTestId('used-draw-card');
    expect(cards).toHaveLength(2);
    expect(within(cards[0]).getByText(groupsText.history.drawTitle('30/11/2026'))).toBeOnTheScreen();
    expect(within(cards[0]).getByText(groupsText.group(1))).toBeOnTheScreen();
    expect(within(cards[0]).getByText('Luis Álvarez')).toBeOnTheScreen();
    expect(within(cards[0]).getByText('Ana Pérez')).toBeOnTheScreen();
    expect(within(cards[1]).getByText(groupsText.history.drawTitle('02/11/2026'))).toBeOnTheScreen();
    expect(within(cards[1]).getByText(groupsText.emptyGroup)).toBeOnTheScreen();
  });

  it('says in words that there is no history yet', async () => {
    const api = fakeRandomGroupsApi({ listUsed: jest.fn().mockResolvedValue({ ok: true, draws: [] }) });
    await renderAs('MODERATOR', <HistoryScreen api={api} />);

    expect(await screen.findByText(groupsText.history.empty)).toBeOnTheScreen();
    expect(screen.queryAllByTestId('used-draw-card')).toHaveLength(0);
  });

  it('shows a plain error with a retry', async () => {
    const listUsed = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, draws: [] });
    await renderAs('MODERATOR', <HistoryScreen api={fakeRandomGroupsApi({ listUsed })} />);

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${groupsText.history.error}`);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.retry }));

    expect(await screen.findByText(groupsText.history.empty)).toBeOnTheScreen();
  });

  it('asks an administrator to choose a community in groups and does not call the server', async () => {
    const api = fakeRandomGroupsApi();
    await renderAs('ADMINISTRATOR', <HistoryScreen api={api} />);

    expect(await screen.findByText(groupsText.history.chooseCommunity)).toBeOnTheScreen();
    expect(api.listUsed).not.toHaveBeenCalled();
  });

  it('offers an administrator without a community a way back to groups', async () => {
    const onBackToGroups = jest.fn();
    await renderAs('ADMINISTRATOR', <HistoryScreen api={fakeRandomGroupsApi()} onBackToGroups={onBackToGroups} />);

    await fireEvent.press(await screen.findByRole('button', { name: groupsText.history.backToGroups }));

    expect(onBackToGroups).toHaveBeenCalledTimes(1);
  });

  it('deletes with the destructive button variant', async () => {
    await renderAs('MODERATOR', <HistoryScreen api={fakeRandomGroupsApi()} />);

    const button = await screen.findByRole('button', { name: deleteLabel });

    expect(String(button.props.className).split(/\s+/)).toContain('bg-destructive');
  });

  it('loads the community an administrator comes with', async () => {
    const api = fakeRandomGroupsApi();
    await renderAs('ADMINISTRATOR', <HistoryScreen api={api} communityId={five.id} />);

    expect(await screen.findAllByTestId('used-draw-card')).toHaveLength(2);
    expect(api.listUsed).toHaveBeenCalledWith(five.id);
  });

  it('asks with a native alert before deleting and does not call the server yet', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
    const api = fakeRandomGroupsApi();
    await renderAs('MODERATOR', <HistoryScreen api={api} />);

    await fireEvent.press(await screen.findByRole('button', { name: deleteLabel }));

    expect(alert).toHaveBeenCalledWith(
      groupsText.history.confirmTitle('30/11/2026'),
      groupsText.history.confirmWarning,
      expect.arrayContaining([expect.objectContaining({ text: groupsText.history.confirm })]),
    );
    expect(api.deleteUsed).not.toHaveBeenCalled();
  });

  it('deletes once the native alert is confirmed and reloads the list', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
    const listUsed = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, draws: usedDraws })
      .mockResolvedValueOnce({ ok: true, draws: [] });
    const api = fakeRandomGroupsApi({ listUsed });
    await renderAs('MODERATOR', <HistoryScreen api={api} />);

    await fireEvent.press(await screen.findByRole('button', { name: deleteLabel }));
    const buttons = alert.mock.calls[0][2] ?? [];
    await act(async () => buttons.find((button) => button.text === groupsText.history.confirm)?.onPress?.());

    await waitFor(() => expect(api.deleteUsed).toHaveBeenCalledWith('used-2'));
    expect(await screen.findByText(groupsText.history.empty)).toBeOnTheScreen();
    expect(hapticSuccess).toHaveBeenCalledTimes(1);
  });

  it('asks with an accessible dialog on web and deletes once confirmed', async () => {
    jest.replaceProperty(Platform, 'OS', 'web');
    const api = fakeRandomGroupsApi();
    await renderAs('MODERATOR', <HistoryScreen api={api} />);

    await fireEvent.press(await screen.findByRole('button', { name: deleteLabel }));
    expect(screen.getByLabelText(groupsText.history.confirmTitle('30/11/2026')).props.role).toBe('alertdialog');
    expect(api.deleteUsed).not.toHaveBeenCalled();
    await fireEvent.press(screen.getByRole('button', { name: groupsText.history.confirm }));

    await waitFor(() => expect(api.deleteUsed).toHaveBeenCalledWith('used-2'));
    expect(api.listUsed).toHaveBeenCalledTimes(2);
  });

  it('keeps the draw when the web dialog is cancelled', async () => {
    jest.replaceProperty(Platform, 'OS', 'web');
    const api = fakeRandomGroupsApi();
    await renderAs('MODERATOR', <HistoryScreen api={api} />);

    await fireEvent.press(await screen.findByRole('button', { name: deleteLabel }));
    await fireEvent.press(screen.getByRole('button', { name: groupsText.history.cancel }));

    expect(api.deleteUsed).not.toHaveBeenCalled();
    expect(screen.queryByLabelText(groupsText.history.confirmTitle('30/11/2026'))).not.toBeOnTheScreen();
    expect(screen.getAllByTestId('used-draw-card')).toHaveLength(2);
  });

  it('lets a deactivated community be read but rejects the delete with a message', async () => {
    jest.replaceProperty(Platform, 'OS', 'web');
    const deleteUsed = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'COMMUNITY_DEACTIVATED' });
    await renderAs('MODERATOR', <HistoryScreen api={fakeRandomGroupsApi({ deleteUsed })} />);

    await fireEvent.press(await screen.findByRole('button', { name: deleteLabel }));
    await fireEvent.press(screen.getByRole('button', { name: groupsText.history.confirm }));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${groupsText.history.deactivated}`);
    expect(screen.getAllByTestId('used-draw-card')).toHaveLength(2);
    expect(hapticFailure).toHaveBeenCalledTimes(1);
  });

  it('explains a failure of the delete request itself and keeps the list', async () => {
    jest.replaceProperty(Platform, 'OS', 'web');
    const deleteUsed = jest.fn().mockRejectedValue(new Error('network down'));
    await renderAs('MODERATOR', <HistoryScreen api={fakeRandomGroupsApi({ deleteUsed })} />);

    await fireEvent.press(await screen.findByRole('button', { name: deleteLabel }));
    await fireEvent.press(screen.getByRole('button', { name: groupsText.history.confirm }));

    expect(await screen.findByText(`⚠ ${groupsText.history.deleteError}`)).toBeOnTheScreen();
    expect(screen.getAllByTestId('used-draw-card')).toHaveLength(2);
  });

  it('keeps every control labelled and at least 48 px tall and texts at least 18 px, also with the dialog open', async () => {
    jest.replaceProperty(Platform, 'OS', 'web');
    await renderAs('MODERATOR', <HistoryScreen api={fakeRandomGroupsApi()} />);
    await fireEvent.press(await screen.findByRole('button', { name: deleteLabel }));

    for (const control of screen.getAllByRole('button')) {
      expect(control.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(control)).toBeGreaterThanOrEqual(48);
    }
    for (const text of screen.getAllByText(/./)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });

  it('keeps the draws out of any storage', async () => {
    const SecureStore = jest.requireMock('expo-secure-store');
    await renderAs('MODERATOR', <HistoryScreen api={fakeRandomGroupsApi()} />);
    await screen.findAllByTestId('used-draw-card');

    expect(SecureStore.setItemAsync).not.toHaveBeenCalled();
  });
});

describe('history access from groups', () => {
  it('is not offered to a registered user', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} onOpenHistory={jest.fn()} />);

    expect(screen.queryByRole('button', { name: groupsText.history.open })).not.toBeOnTheScreen();
  });

  it('is offered to a moderator and opens the history of their community', async () => {
    const onOpenHistory = jest.fn();
    await renderAs('MODERATOR', <GroupsScreen api={fakeRandomGroupsApi()} onOpenHistory={onOpenHistory} />);

    await fireEvent.press(await screen.findByRole('button', { name: 'Historial de repartos' }));

    expect(onOpenHistory).toHaveBeenCalledWith(undefined);
  });

  it('is offered to an administrator once a community is chosen and opens that history', async () => {
    const onOpenHistory = jest.fn();
    await renderAs(
      'ADMINISTRATOR',
      <GroupsScreen
        api={fakeRandomGroupsApi()}
        communitiesApi={fakeCommunitiesApi()}
        initialCommunityId={five.id}
        onOpenHistory={onOpenHistory}
      />,
    );

    await fireEvent.press(await screen.findByRole('button', { name: groupsText.history.open }));

    expect(onOpenHistory).toHaveBeenCalledWith(five.id);
  });

  it('is disabled for an administrator until a community is chosen', async () => {
    const onOpenHistory = jest.fn();
    await renderAs(
      'ADMINISTRATOR',
      <GroupsScreen api={fakeRandomGroupsApi()} communitiesApi={fakeCommunitiesApi()} onOpenHistory={onOpenHistory} />,
    );

    const button = await screen.findByRole('button', { name: groupsText.history.open });
    await fireEvent.press(button);

    expect(button).toBeDisabled();
    expect(onOpenHistory).not.toHaveBeenCalled();
  });
});
