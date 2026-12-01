import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Alert, Platform } from 'react-native';
import { MemberForm } from '../form';
import { ana, fakeMembersApi, married } from '../support/test-support';
import { fakeCommunitiesApi, renderAs } from '@/screens/communities/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';
import { useReloadOnFocus } from '@/hooks/navigation/use-reload-on-focus';
import { membersText } from '@/i18n/es/members';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';

jest.mock('@/hooks/navigation/use-reload-on-focus', () => ({ useReloadOnFocus: jest.fn() }));
jest.mock('@/lib/haptics', () => ({ hapticSuccess: jest.fn(), hapticFailure: jest.fn() }));

afterEach(() => {
  jest.clearAllMocks();
  jest.restoreAllMocks();
});

const marriedApi = () => fakeMembersApi({ get: jest.fn().mockResolvedValue({ ok: true, member: married }) });

function memberForm(api = fakeMembersApi(), memberId = ana.id) {
  const onOpenMarriage = jest.fn();
  return {
    api,
    onOpenMarriage,
    element: (
      <MemberForm
        memberId={memberId}
        api={api}
        communitiesApi={fakeCommunitiesApi()}
        onSaved={jest.fn()}
        onOpenMarriage={onOpenMarriage}
      />
    ),
  };
}

describe('member file marriage', () => {
  it('shows a single member as single and offers to register a marriage', async () => {
    const { element, onOpenMarriage } = memberForm();
    await renderAs('MODERATOR', element);

    expect(await screen.findByText(membersText.marriage.row)).toBeOnTheScreen();
    expect(screen.getByText(membersText.marriage.single)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: membersText.marriage.dissolve.row })).not.toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: membersText.marriage.register }));

    expect(onOpenMarriage).toHaveBeenCalledWith(ana.id);
  });

  it('shows the spouse by name and offers to undo instead of registering', async () => {
    const { element } = memberForm(marriedApi(), married.id);
    await renderAs('MODERATOR', element);

    expect(await screen.findByText('Luis Álvarez')).toBeOnTheScreen();
    expect(screen.queryByText(membersText.marriage.single)).not.toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: membersText.marriage.register })).not.toBeOnTheScreen();
    expect(screen.getByRole('button', { name: membersText.marriage.dissolve.row })).toBeOnTheScreen();
  });

  it('works the same for an administrator', async () => {
    const { element } = memberForm();
    await renderAs('ADMINISTRATOR', element);

    expect(await screen.findByRole('button', { name: membersText.marriage.register })).toBeOnTheScreen();
  });

  it('asks with a native alert before undoing and does not call the server yet', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
    const { element, api } = memberForm(marriedApi(), married.id);
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: membersText.marriage.dissolve.row }));

    expect(alert).toHaveBeenCalledWith(
      membersText.marriage.dissolve.title('Ana Pérez'),
      membersText.marriage.dissolve.warning,
      expect.arrayContaining([expect.objectContaining({ text: membersText.marriage.dissolve.confirm })]),
    );
    expect(api.dissolveMarriage).not.toHaveBeenCalled();
  });

  it('undoes the marriage once the native alert is confirmed and reloads the member', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
    const get = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, member: married })
      .mockResolvedValueOnce({ ok: true, member: { ...married, spouse: undefined } });
    const { element, api } = memberForm(fakeMembersApi({ get }), married.id);
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: membersText.marriage.dissolve.row }));
    const buttons = alert.mock.calls[0][2] ?? [];
    await act(async () => buttons.find((button) => button.text === membersText.marriage.dissolve.confirm)?.onPress?.());

    await waitFor(() => expect(api.dissolveMarriage).toHaveBeenCalledWith(married.id));
    expect(hapticSuccess).toHaveBeenCalledTimes(1);
    expect(await screen.findByRole('button', { name: membersText.marriage.register })).toBeOnTheScreen();
  });

  it('asks with an accessible dialog on web and undoes once confirmed', async () => {
    jest.replaceProperty(Platform, 'OS', 'web');
    const { element, api } = memberForm(marriedApi(), married.id);
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: membersText.marriage.dissolve.row }));
    expect(screen.getByLabelText(membersText.marriage.dissolve.title('Ana Pérez')).props.role).toBe('alertdialog');
    expect(api.dissolveMarriage).not.toHaveBeenCalled();
    await fireEvent.press(screen.getByRole('button', { name: membersText.marriage.dissolve.confirm }));

    await waitFor(() => expect(api.dissolveMarriage).toHaveBeenCalledWith(married.id));
  });

  it('keeps the marriage when the web dialog is cancelled', async () => {
    jest.replaceProperty(Platform, 'OS', 'web');
    const { element, api } = memberForm(marriedApi(), married.id);
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: membersText.marriage.dissolve.row }));
    await fireEvent.press(screen.getByRole('button', { name: membersText.marriage.dissolve.cancel }));

    expect(api.dissolveMarriage).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: membersText.marriage.dissolve.row })).toBeOnTheScreen();
  });

  it.each([
    ['MEMBER_NOT_MARRIED', 409],
    ['COMMUNITY_DEACTIVATED', 409],
    ['FORBIDDEN', 403],
  ])('explains %s when undoing is refused and keeps the row', async (code, status) => {
    jest.replaceProperty(Platform, 'OS', 'web');
    const dissolveMarriage = jest.fn().mockResolvedValue({ ok: false, status, code });
    const api = fakeMembersApi({
      get: jest.fn().mockResolvedValue({ ok: true, member: married }),
      dissolveMarriage,
    });
    const { element } = memberForm(api, married.id);
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: membersText.marriage.dissolve.row }));
    await fireEvent.press(screen.getByRole('button', { name: membersText.marriage.dissolve.confirm }));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${membersText.errors[code]}`);
    expect(screen.getByRole('button', { name: membersText.marriage.dissolve.row })).toBeOnTheScreen();
    expect(hapticFailure).toHaveBeenCalledTimes(1);
  });

  it('keeps the marriage controls labelled, 48 px tall and texts at least 18 px', async () => {
    const { element } = memberForm();
    await renderAs('MODERATOR', element);

    const button = await screen.findByRole('button', { name: membersText.marriage.register });

    expect(button.props.accessibilityLabel).toBeTruthy();
    expect(minHeightOf(button)).toBeGreaterThanOrEqual(48);
    expect(fontSizeOf(screen.getByText(membersText.marriage.row))).toBeGreaterThanOrEqual(18);
    expect(fontSizeOf(screen.getByText(membersText.marriage.single))).toBeGreaterThanOrEqual(18);
    expect(useReloadOnFocus).toHaveBeenCalled();
  });
});
