import { fireEvent, screen } from '@testing-library/react-native';
import { GroupsScreen } from '../index';
import { fakeRandomGroupsApi } from '../support/test-support';
import { groupsText } from '@/i18n/es/groups';
import { communitiesText } from '@/i18n/es/communities';
import { fakeCommunitiesApi, five, renderAs, twelve } from '@/screens/communities/support/test-support';

function groups(initialCommunityId?: string) {
  const api = fakeRandomGroupsApi();
  return {
    api,
    element: <GroupsScreen api={api} communitiesApi={fakeCommunitiesApi()} initialCommunityId={initialCommunityId} />,
  };
}

async function choose(community: { number: number }) {
  await fireEvent.press(
    await screen.findByRole('radio', { name: new RegExp(communitiesText.option(community.number)) }),
  );
}

describe('groups screen for administrators', () => {
  it('lets an administrator choose the community and asks to do so before drawing', async () => {
    const { element, api } = groups();
    await renderAs('ADMINISTRATOR', element);

    expect(await screen.findAllByRole('radio')).toHaveLength(3);
    expect(screen.getByText(groupsText.chooseCommunity)).toBeOnTheScreen();
    const button = screen.getByRole('button', { name: groupsText.generate });
    expect(button).toBeDisabled();
    await fireEvent.press(button);
    expect(api.draw).not.toHaveBeenCalled();
  });

  it('draws for the chosen community', async () => {
    const { element, api } = groups();
    await renderAs('ADMINISTRATOR', element);
    await choose(five);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    expect(await screen.findAllByTestId('group-card')).toHaveLength(3);
    expect(api.draw).toHaveBeenCalledWith(2, five.id, true);
    expect(screen.queryByText(groupsText.chooseCommunity)).not.toBeOnTheScreen();
  });

  it('preselects the community that comes from the directory', async () => {
    const { element, api } = groups(five.id);
    await renderAs('ADMINISTRATOR', element);

    expect(await screen.findByRole('radio', { name: new RegExp(communitiesText.option(five.number)) })).toBeChecked();
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

    expect(api.draw).toHaveBeenCalledWith(2, five.id, true);
  });

  it('drops the result when another community is chosen', async () => {
    const { element } = groups();
    await renderAs('ADMINISTRATOR', element);
    await choose(five);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    await screen.findAllByTestId('group-card');

    await choose(twelve);

    expect(screen.queryAllByTestId('group-card')).toHaveLength(0);
    expect(screen.queryByRole('button', { name: groupsText.redraw })).not.toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: groupsText.copy })).not.toBeOnTheScreen();
  });

  it('shows no result when the screen is opened again', async () => {
    const { element } = groups();
    const first = await renderAs('ADMINISTRATOR', element);
    await choose(five);
    await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
    await screen.findAllByTestId('group-card');
    await first.unmount();

    await renderAs('ADMINISTRATOR', groups(five.id).element);

    expect(screen.queryAllByTestId('group-card')).toHaveLength(0);
  });

  it.each(['REGISTERED', 'MODERATOR'] as const)(
    'gives a %s no selector and never sends a community',
    async (role) => {
      const { element, api } = groups(five.id);
      await renderAs(role, element);

      expect(screen.queryByRole('radio')).not.toBeOnTheScreen();
      expect(screen.queryByText(groupsText.chooseCommunity)).not.toBeOnTheScreen();
      await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));

      expect(api.draw).toHaveBeenCalledWith(2, undefined, true);
    },
  );
});
