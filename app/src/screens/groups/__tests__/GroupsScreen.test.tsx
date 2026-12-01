import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import * as SecureStore from 'expo-secure-store';
import { GroupsScreen } from '../index';
import { coupleGroups, deferred, emptyGroups, fakeRandomGroupsApi } from '../support/test-support';
import { groupsText } from '@/i18n/es/groups';
import { renderAs } from '@/screens/communities/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';

jest.mock('expo-secure-store', () => ({
  getItemAsync: jest.fn().mockResolvedValue(null),
  setItemAsync: jest.fn(),
  deleteItemAsync: jest.fn(),
}));

afterEach(() => jest.clearAllMocks());

describe('groups screen', () => {
  it('asks for two groups at first and shows nothing drawn yet', async () => {
    const api = fakeRandomGroupsApi();
    await renderAs('REGISTERED', <GroupsScreen api={api} />);

    expect(screen.getByRole('adjustable', { name: groupsText.countLabel }).props.accessibilityValue.now).toBe(2);
    expect(screen.queryAllByTestId('group-card')).toHaveLength(0);
    expect(api.draw).not.toHaveBeenCalled();
  });

  it('draws with the chosen number and shows one card per group with the names', async () => {
    const api = fakeRandomGroupsApi();
    await renderAs('REGISTERED', <GroupsScreen api={api} />);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.increase }));

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    expect(await screen.findAllByTestId('group-card')).toHaveLength(3);
    expect(api.draw).toHaveBeenCalledWith(3, undefined, true);
    expect(screen.getByText(groupsText.group(1))).toBeOnTheScreen();
    expect(screen.getByText('Ana Pérez')).toBeOnTheScreen();
    expect(screen.getByText('Marta')).toBeOnTheScreen();
    expect(screen.getByText('Luis Álvarez')).toBeOnTheScreen();
  });

  it('lists the cards in group number order', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    await screen.findAllByTestId('group-card');
    const titles = screen.getAllByRole('heading').map((heading) => heading.props.children);
    expect(titles.filter((title) => String(title).startsWith('Grupo'))).toEqual([
      groupsText.group(1),
      groupsText.group(2),
      groupsText.group(3),
    ]);
  });

  it('says in words that a group is empty instead of relying on colour', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    expect(await screen.findAllByText(groupsText.emptyGroup)).toHaveLength(1);
  });

  it('shows the loading state while the groups are being drawn', async () => {
    const pending = deferred();
    const api = fakeRandomGroupsApi({ draw: jest.fn().mockReturnValue(pending.promise) as never });
    await renderAs('REGISTERED', <GroupsScreen api={api} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    expect(await screen.findByText(groupsText.loading)).toBeOnTheScreen();
  });

  it('explains that the community has no members when every group is empty', async () => {
    const api = fakeRandomGroupsApi({ draw: jest.fn().mockResolvedValue({ ok: true, groups: emptyGroups }) });
    await renderAs('REGISTERED', <GroupsScreen api={api} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    expect(await screen.findByText(groupsText.noMembers)).toBeOnTheScreen();
    expect(screen.queryAllByTestId('group-card')).toHaveLength(0);
  });

  it('shows a plain error with a retry and no personal data', async () => {
    const draw = jest
      .fn()
      .mockRejectedValueOnce(new Error('Ana Pérez network down'))
      .mockResolvedValueOnce({ ok: true, groups: [{ number: 1, members: [{ givenName: 'Ana' }] }] });
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi({ draw })} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    expect(await screen.findByText(new RegExp(groupsText.error))).toBeOnTheScreen();
    expect(screen.queryByText(/network down/)).not.toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: groupsText.retry }));
    expect(await screen.findByText('Ana')).toBeOnTheScreen();
  });

  it('retries with the number last asked, not the one the counter shows now', async () => {
    const draw = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, groups: [{ number: 1, members: [{ givenName: 'Ana' }] }] });
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi({ draw })} />);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    await screen.findByText(new RegExp(groupsText.error));
    await fireEvent.press(screen.getByRole('button', { name: groupsText.increase }));

    await fireEvent.press(screen.getByRole('button', { name: groupsText.retry }));

    expect(draw).toHaveBeenLastCalledWith(2, undefined, true);
  });

  it('shows the count label as visible text', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);

    expect(screen.getByText(groupsText.countLabel)).toBeOnTheScreen();
  });

  it('scrolls vertically so every group can be reached', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);

    const scroll = screen.getByTestId('groups');

    expect(scroll.type).toBe('RCTScrollView');
    expect(scroll.props.horizontal).toBeFalsy();
  });

  it('uses text of at least 18 px for names and group titles', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    await waitFor(() => expect(screen.getAllByTestId('group-card')).toHaveLength(3));
    expect(fontSizeOf(screen.getByText('Ana Pérez'))).toBeGreaterThanOrEqual(18);
    expect(fontSizeOf(screen.getByText(groupsText.group(1)))).toBeGreaterThanOrEqual(18);
    expect(fontSizeOf(screen.getByText(groupsText.emptyGroup))).toBeGreaterThanOrEqual(18);
  });

  it('keeps the result out of any storage', async () => {
    const setItem = jest.spyOn(Storage.prototype, 'setItem');
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    await screen.findAllByTestId('group-card');
    expect(SecureStore.setItemAsync).not.toHaveBeenCalled();
    expect(setItem).not.toHaveBeenCalled();
  });

  it('shows the no-split-couples switch on at the start with its label and state', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);

    const row = screen.getByRole('switch', { name: groupsText.keepCouples });

    expect(row).toBeChecked();
    expect(screen.getByText(groupsText.keepCouples)).toBeOnTheScreen();
    expect(minHeightOf(row)).toBeGreaterThanOrEqual(48);
  });

  it('draws keeping couples together while the switch is on', async () => {
    const api = fakeRandomGroupsApi();
    await renderAs('REGISTERED', <GroupsScreen api={api} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    await screen.findAllByTestId('group-card');
    expect(api.draw).toHaveBeenCalledWith(2, undefined, true);
  });

  it('draws without keeping couples once the switch is turned off', async () => {
    const api = fakeRandomGroupsApi();
    await renderAs('REGISTERED', <GroupsScreen api={api} />);
    await fireEvent.press(screen.getByRole('switch', { name: groupsText.keepCouples }));

    expect(screen.getByRole('switch', { name: groupsText.keepCouples })).not.toBeChecked();
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    await screen.findAllByTestId('group-card');
    expect(api.draw).toHaveBeenCalledWith(2, undefined, false);
  });

  it('shows the switch on again every time the screen is mounted, without storing it', async () => {
    const setItem = jest.spyOn(Storage.prototype, 'setItem');
    const first = await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);
    await fireEvent.press(screen.getByRole('switch', { name: groupsText.keepCouples }));
    await first.unmount();

    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);

    expect(screen.getByRole('switch', { name: groupsText.keepCouples })).toBeChecked();
    expect(SecureStore.setItemAsync).not.toHaveBeenCalled();
    expect(setItem).not.toHaveBeenCalled();
  });

  it('redraws with the option that produced the shown result', async () => {
    const api = fakeRandomGroupsApi();
    await renderAs('REGISTERED', <GroupsScreen api={api} />);
    await fireEvent.press(screen.getByRole('switch', { name: groupsText.keepCouples }));
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    await screen.findAllByTestId('group-card');
    await fireEvent.press(screen.getByRole('switch', { name: groupsText.keepCouples }));

    await fireEvent.press(screen.getByRole('button', { name: groupsText.redraw }));

    expect(api.draw).toHaveBeenLastCalledWith(2, undefined, false);
  });

  it('warns in words that the sizes are uneven only when the server says so', async () => {
    const draw = jest.fn().mockResolvedValue({ ok: true, groups: coupleGroups, unevenSizes: true });
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi({ draw })} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    const notice = await screen.findByText(groupsText.unevenSizes);
    expect(notice.props.role).toBe('status');
    expect(fontSizeOf(notice)).toBeGreaterThanOrEqual(18);
  });

  it('shows no size warning for an even result', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    await screen.findAllByTestId('group-card');
    expect(screen.queryByText(groupsText.unevenSizes)).not.toBeOnTheScreen();
  });

  it('removes the size warning when the next draw is even', async () => {
    const draw = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, groups: coupleGroups, unevenSizes: true })
      .mockResolvedValueOnce({ ok: true, groups: coupleGroups, unevenSizes: false });
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi({ draw })} />);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    await screen.findByText(groupsText.unevenSizes);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.redraw }));

    await screen.findAllByTestId('group-card');
    expect(screen.queryByText(groupsText.unevenSizes)).not.toBeOnTheScreen();
  });

  it('shows a couple that shares a group as one line marked as a marriage', async () => {
    const draw = jest.fn().mockResolvedValue({ ok: true, groups: coupleGroups, unevenSizes: false });
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi({ draw })} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    expect(await screen.findByText('Ana Pérez y Luis Gómez (matrimonio)')).toBeOnTheScreen();
    expect(screen.getByText('Marta')).toBeOnTheScreen();
    expect(screen.getByText('Luis Álvarez')).toBeOnTheScreen();
  });
});
