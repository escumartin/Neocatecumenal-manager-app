import { fireEvent, screen } from '@testing-library/react-native';
import { GroupsScreen } from '../index';
import { apiAnswering, renderGuarded } from '../support/guarded';
import { groupsText } from '@/i18n/es/groups';

jest.mock('expo-router', () => {
  const { Text: MockText } = jest.requireActual('react-native');
  return {
    Redirect: ({ href }: { href: string }) => <MockText>{`redirect:${href}`}</MockText>,
  };
});

async function drawAnswering(status: number, code: string) {
  await renderGuarded(<GroupsScreen api={apiAnswering(status, code)} />);
  await fireEvent.press(await screen.findByRole('button', { name: groupsText.generate }));
}

describe('groups screen access', () => {
  it('sends a visitor without session to the public home and shows no screen', async () => {
    await renderGuarded(<GroupsScreen api={apiAnswering(200, 'OK')} />, null);

    expect(await screen.findByText('redirect:/inicio')).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: groupsText.generate })).not.toBeOnTheScreen();
  });

  it('sends to the public home without any group when the session expires while drawing', async () => {
    await drawAnswering(401, 'UNAUTHENTICATED');

    expect(await screen.findByText('redirect:/inicio')).toBeOnTheScreen();
    expect(screen.queryAllByTestId('group-card')).toHaveLength(0);
  });

  it('sends to the privacy notice when it is pending', async () => {
    await drawAnswering(403, 'PRIVACY_NOTICE_PENDING');

    expect(await screen.findByText('redirect:/privacy-notice')).toBeOnTheScreen();
    expect(screen.queryAllByTestId('group-card')).toHaveLength(0);
  });

  it('sends to the password change when it is pending', async () => {
    await drawAnswering(403, 'PASSWORD_CHANGE_REQUIRED');

    expect(await screen.findByText('redirect:/change-password')).toBeOnTheScreen();
  });

  it('tells that the community is deactivated and shows no group', async () => {
    await drawAnswering(409, 'COMMUNITY_DEACTIVATED');

    expect(await screen.findByText(groupsText.deactivated)).toBeOnTheScreen();
    expect(screen.queryAllByTestId('group-card')).toHaveLength(0);
  });

  it('tells that the user cannot draw for that community', async () => {
    await drawAnswering(403, 'FORBIDDEN');

    expect(await screen.findByText(groupsText.forbidden)).toBeOnTheScreen();
    expect(screen.queryAllByTestId('group-card')).toHaveLength(0);
  });
});
