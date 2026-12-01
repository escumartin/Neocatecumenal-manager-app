import { fireEvent, screen } from '@testing-library/react-native';
import { GroupsScreen } from '../index';
import { deferred, fakeRandomGroupsApi } from '../support/test-support';
import { groupsText } from '@/i18n/es/groups';
import { renderAs } from '@/screens/communities/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';

const otherGroups = [
  { number: 1, members: [{ givenName: 'Eva' }] },
  { number: 2, members: [{ givenName: 'Raúl' }] },
];

describe('groups screen redraw', () => {
  it('offers to draw again only after a result is shown', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);
    expect(screen.queryByRole('button', { name: groupsText.redraw })).not.toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    expect(await screen.findByRole('button', { name: groupsText.redraw })).toBeOnTheScreen();
  });

  it('draws again with the same number and replaces the previous result', async () => {
    const draw = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, groups: [{ number: 1, members: [{ givenName: 'Ana' }] }, { number: 2, members: [] }] })
      .mockResolvedValueOnce({ ok: true, groups: otherGroups });
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi({ draw })} />);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    await screen.findByText('Ana');

    await fireEvent.press(await screen.findByRole('button', { name: groupsText.redraw }));

    expect(await screen.findByText('Eva')).toBeOnTheScreen();
    expect(screen.queryByText('Ana')).not.toBeOnTheScreen();
    expect(draw).toHaveBeenNthCalledWith(2, 2, undefined, true);
  });

  it('redraws with the number of the shown result even if the counter moved afterwards', async () => {
    const api = fakeRandomGroupsApi();
    await renderAs('REGISTERED', <GroupsScreen api={api} />);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    await screen.findAllByTestId('group-card');
    await fireEvent.press(screen.getByRole('button', { name: groupsText.increase }));

    await fireEvent.press(screen.getByRole('button', { name: groupsText.redraw }));

    expect(api.draw).toHaveBeenLastCalledWith(2, undefined, true);
  });

  it('draws with the new number when it is changed and generated again', async () => {
    const api = fakeRandomGroupsApi();
    await renderAs('REGISTERED', <GroupsScreen api={api} />);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    await screen.findAllByTestId('group-card');

    await fireEvent.press(screen.getByRole('button', { name: groupsText.increase }));
    await fireEvent.press(screen.getByRole('button', { name: groupsText.increase }));
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    expect(api.draw).toHaveBeenLastCalledWith(4, undefined, true);
  });

  it('shows only the last result after several presses in a row', async () => {
    const first = deferred();
    const second = deferred();
    const draw = jest.fn().mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi({ draw })} />);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    second.resolve({ ok: true, groups: otherGroups });
    expect(await screen.findByText('Eva')).toBeOnTheScreen();
    first.resolve({ ok: true, groups: [{ number: 1, members: [{ givenName: 'Ana' }] }] });

    await screen.findByText('Eva');
    expect(screen.queryByText('Ana')).not.toBeOnTheScreen();
  });

  it('clears the previous result and explains the failure when the network fails', async () => {
    const draw = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, groups: otherGroups })
      .mockRejectedValueOnce(new Error('network down'));
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi({ draw })} />);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    await screen.findByText('Eva');

    await fireEvent.press(screen.getByRole('button', { name: groupsText.redraw }));

    expect(await screen.findByText(new RegExp(groupsText.error))).toBeOnTheScreen();
    expect(screen.queryByText('Eva')).not.toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: groupsText.redraw })).not.toBeOnTheScreen();
  });

  it('gives the redraw button a label, 48 px and 18 px text', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    const button = await screen.findByRole('button', { name: groupsText.redraw });

    expect(minHeightOf(button)).toBeGreaterThanOrEqual(48);
    expect(fontSizeOf(screen.getByText(groupsText.redraw))).toBeGreaterThanOrEqual(18);
  });
});
