import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { MemberMarriage } from '../marriage';
import { ana, fakeMembersApi, luis, marta, married } from '../support/test-support';
import { renderAs, twelve } from '@/screens/communities/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';
import { membersText } from '@/i18n/es/members';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';

jest.mock('@/lib/haptics', () => ({ hapticSuccess: jest.fn(), hapticFailure: jest.fn() }));

afterEach(() => jest.clearAllMocks());

function screenOf(api = fakeMembersApi()) {
  const onRegistered = jest.fn();
  return {
    api,
    onRegistered,
    element: <MemberMarriage memberId={ana.id} api={api} onRegistered={onRegistered} />,
  };
}

async function chooseLuisAndConfirm() {
  await fireEvent.press(await screen.findByRole('radio', { name: 'Luis Álvarez' }));
  await fireEvent.press(screen.getByRole('button', { name: membersText.marriage.confirm }));
}

describe('marriage screen', () => {
  it('offers the unmarried members of the community of the member', async () => {
    const { element, api } = screenOf();
    await renderAs('MODERATOR', element);

    expect(await screen.findByRole('radio', { name: 'Luis Álvarez' })).toBeOnTheScreen();
    expect(screen.getByRole('radio', { name: 'Marta' })).toBeOnTheScreen();
    expect(screen.queryByRole('radio', { name: 'Ana Pérez' })).not.toBeOnTheScreen();
    expect(api.list).toHaveBeenCalledWith(twelve.id);
  });

  it('registers the marriage with the chosen spouse, gives haptic feedback and goes back', async () => {
    const { element, api, onRegistered } = screenOf();
    await renderAs('MODERATOR', element);

    await chooseLuisAndConfirm();

    await waitFor(() => expect(onRegistered).toHaveBeenCalledTimes(1));
    expect(api.registerMarriage).toHaveBeenCalledWith(ana.id, luis.id);
    expect(hapticSuccess).toHaveBeenCalledTimes(1);
  });

  it('asks to choose a spouse without calling the server', async () => {
    const { element, api } = screenOf();
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: membersText.marriage.confirm }));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${membersText.marriage.chooseSpouse}`);
    expect(api.registerMarriage).not.toHaveBeenCalled();
    expect(hapticFailure).toHaveBeenCalledTimes(1);
  });

  it.each([
    ['MEMBER_ALREADY_MARRIED', 409, undefined],
    ['COMMUNITY_DEACTIVATED', 409, undefined],
    ['FORBIDDEN', 403, undefined],
    ['SPOUSE_IS_SAME_MEMBER', 422, [{ field: 'spouseId', code: 'SPOUSE_IS_SAME_MEMBER' }]],
    ['MEMBER_NOT_IN_COMMUNITY', 422, [{ field: 'spouseId', code: 'MEMBER_NOT_IN_COMMUNITY' }]],
  ])('explains %s and stays on the screen', async (code, status, fieldErrors) => {
    const registerMarriage = jest
      .fn()
      .mockResolvedValue({ ok: false, status, code, ...(fieldErrors ? { fieldErrors } : {}) });
    const { element, onRegistered } = screenOf(fakeMembersApi({ registerMarriage }));
    await renderAs('MODERATOR', element);

    await chooseLuisAndConfirm();

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${membersText.errors[code]}`);
    expect(onRegistered).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: membersText.marriage.confirm })).not.toBeDisabled();
    expect(hapticFailure).toHaveBeenCalledTimes(1);
  });

  it('tells the deactivated community apart from the already married member', () => {
    expect(membersText.errors.COMMUNITY_DEACTIVATED).not.toBe(membersText.errors.MEMBER_ALREADY_MARRIED);
    expect(membersText.errors.MEMBER_ALREADY_MARRIED).toBeTruthy();
    expect(membersText.errors.COMMUNITY_DEACTIVATED).not.toMatch(/altas/);
  });

  it('explains a failure of the request itself', async () => {
    const registerMarriage = jest.fn().mockRejectedValue(new Error('network down'));
    const { element } = screenOf(fakeMembersApi({ registerMarriage }));
    await renderAs('MODERATOR', element);

    await chooseLuisAndConfirm();

    expect(await screen.findByText(`⚠ ${membersText.errors.UNKNOWN}`)).toBeOnTheScreen();
    expect(screen.queryByText(/network down/)).not.toBeOnTheScreen();
  });

  it('disables the button while the marriage is being registered', async () => {
    const { element } = screenOf(fakeMembersApi({ registerMarriage: jest.fn().mockReturnValue(new Promise(() => undefined)) }));
    await renderAs('MODERATOR', element);

    await chooseLuisAndConfirm();

    expect(await screen.findByText(membersText.marriage.saving)).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: membersText.marriage.confirm })).toBeDisabled();
  });

  it('shows the loading state while the members arrive', async () => {
    const list = jest.fn().mockReturnValue(new Promise(() => undefined));
    const { element } = screenOf(fakeMembersApi({ list }));
    await renderAs('MODERATOR', element);

    expect(await screen.findByText(membersText.marriage.loading)).toBeOnTheScreen();
  });

  it('shows an error with a retry when the members cannot be loaded', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, members: [ana, marta] });
    const { element } = screenOf(fakeMembersApi({ list }));
    await renderAs('MODERATOR', element);

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${membersText.marriage.loadError}`);
    await fireEvent.press(screen.getByRole('button', { name: membersText.retry }));

    expect(await screen.findByRole('radio', { name: 'Marta' })).toBeOnTheScreen();
  });

  it('explains a deactivated community without retry or registration', async () => {
    const list = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'COMMUNITY_DEACTIVATED' });
    const { element } = screenOf(fakeMembersApi({ list }));
    await renderAs('MODERATOR', element);

    expect(await screen.findByText(membersText.errors.COMMUNITY_DEACTIVATED)).toBeOnTheScreen();
    expect(screen.queryByText(membersText.marriage.loadError)).not.toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: membersText.retry })).not.toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: membersText.marriage.confirm })).not.toBeOnTheScreen();
  });

  it('says nobody is left to marry and hides the registration', async () => {
    const list = jest.fn().mockResolvedValue({ ok: true, members: [ana] });
    const { element } = screenOf(fakeMembersApi({ list }));
    await renderAs('MODERATOR', element);

    expect(await screen.findByText(membersText.marriage.empty)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: membersText.marriage.confirm })).not.toBeOnTheScreen();
  });

  it('leaves out the members who already have a spouse', async () => {
    const taken = { ...luis, spouse: { id: married.id, givenName: 'Eva' } };
    const list = jest.fn().mockResolvedValue({ ok: true, members: [ana, taken, marta] });
    const { element } = screenOf(fakeMembersApi({ list }));
    await renderAs('MODERATOR', element);

    expect(await screen.findByRole('radio', { name: 'Marta' })).toBeOnTheScreen();
    expect(screen.queryByRole('radio', { name: 'Luis Álvarez' })).not.toBeOnTheScreen();
  });

  it('shows an error when the member cannot be loaded', async () => {
    const get = jest.fn().mockResolvedValue({ ok: false, status: 404, code: 'NOT_FOUND' });
    const { element } = screenOf(fakeMembersApi({ get }));
    await renderAs('MODERATOR', element);

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${membersText.form.loadError}`);
  });

  it('does not offer the registration to a member who is already married', async () => {
    const get = jest.fn().mockResolvedValue({ ok: true, member: married });
    const { element } = screenOf(fakeMembersApi({ get }));
    await renderAs('MODERATOR', element);

    expect(await screen.findByText(membersText.marriage.alreadyMarried)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: membersText.marriage.confirm })).not.toBeOnTheScreen();
  });

  it('keeps controls labelled, at least 48 px tall and texts at least 18 px', async () => {
    const { element } = screenOf();
    await renderAs('MODERATOR', element);
    await fireEvent.press(await screen.findByRole('radio', { name: 'Marta' }));

    for (const control of [...screen.getAllByRole('button'), ...screen.getAllByRole('radio')]) {
      expect(control.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(control)).toBeGreaterThanOrEqual(48);
    }
    for (const text of screen.getAllByText(/./)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});
