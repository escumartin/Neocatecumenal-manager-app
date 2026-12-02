import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Alert, Platform } from 'react-native';
import { VenuesAdminScreen } from '../venues-admin';
import { fakeVenuesAdminApi, oldMill, seaView } from '../support/test-support';
import { venuesText } from '@/i18n/es/venues';
import { hapticSuccess } from '@/lib/haptics';
import { renderAs } from '@/screens/bookings/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';

jest.mock('@/lib/haptics', () => ({ hapticSuccess: jest.fn(), hapticFailure: jest.fn() }));

afterEach(() => {
  jest.clearAllMocks();
  jest.restoreAllMocks();
});

function row(name: string) {
  return screen.findByRole('button', { name: new RegExp(name) });
}

async function startDeactivation(name: string) {
  await fireEvent(await row(name), 'longPress');
}

function useWebDialog() {
  jest.replaceProperty(Platform, 'OS', 'web');
}

describe('venues admin screen', () => {
  it('lists the active hotels and restaurants with their kind for an administrator', async () => {
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={fakeVenuesAdminApi()} />);

    expect(
      await screen.findByRole('button', { name: `${seaView.name}, ${venuesText.kind.HOTEL}` }),
    ).toBeOnTheScreen();
    expect(
      screen.getByRole('button', { name: `${oldMill.name}, ${venuesText.kind.RESTAURANT}` }),
    ).toBeOnTheScreen();
  });

  it.each(['MODERATOR', 'REGISTERED'] as const)('refuses %s without calling the server', async (role) => {
    const api = fakeVenuesAdminApi();
    await renderAs(role, <VenuesAdminScreen api={api} />);

    expect(await screen.findByText(`⚠ ${venuesText.forbidden}`)).toBeOnTheScreen();
    expect(screen.queryByText(seaView.name)).not.toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: venuesText.add.submit })).not.toBeOnTheScreen();
    expect(api.list).not.toHaveBeenCalled();
  });

  it('shows an empty state when there are no venues', async () => {
    const api = fakeVenuesAdminApi({ list: jest.fn().mockResolvedValue({ ok: true, venues: [] }) });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);

    expect(await screen.findByText(venuesText.empty)).toBeOnTheScreen();
  });

  it('shows an error with a retry action when the list cannot be loaded', async () => {
    const api = fakeVenuesAdminApi({
      list: jest
        .fn()
        .mockResolvedValueOnce({ ok: false, status: 500 })
        .mockResolvedValueOnce({ ok: true, venues: [seaView] }),
    });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${venuesText.loadError}`);
    await fireEvent.press(screen.getByRole('button', { name: venuesText.retry }));

    expect(await screen.findByText(seaView.name)).toBeOnTheScreen();
  });

  it('adds a hotel by default with the trimmed name and clears the field', async () => {
    const created = { id: '6f1c1f1e-0000-4000-8000-000000000063', kind: 'HOTEL' as const, name: 'Hotel nuevo', active: true };
    const api = fakeVenuesAdminApi({ create: jest.fn().mockResolvedValue({ ok: true, venue: created }) });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);

    expect(await screen.findByRole('radio', { name: venuesText.kind.HOTEL })).toBeChecked();
    await fireEvent.changeText(screen.getByLabelText(venuesText.add.name), '  Hotel nuevo ');
    await fireEvent.press(screen.getByRole('button', { name: venuesText.add.submit }));

    expect(await screen.findByText('Hotel nuevo')).toBeOnTheScreen();
    expect(api.create).toHaveBeenCalledWith('HOTEL', 'Hotel nuevo');
    expect(screen.getByLabelText(venuesText.add.name).props.value).toBe('');
  });

  it('adds the venue once when the done key is pressed twice while the server answers', async () => {
    const api = fakeVenuesAdminApi({ create: jest.fn().mockReturnValue(new Promise(() => undefined)) });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);
    const field = await screen.findByLabelText(venuesText.add.name);

    await fireEvent.changeText(field, 'Aula');
    await fireEvent(field, 'submitEditing');
    await fireEvent(field, 'submitEditing');

    expect(api.create).toHaveBeenCalledTimes(1);
  });

  it('adds a restaurant when its kind is chosen', async () => {
    const created = { id: '6f1c1f1e-0000-4000-8000-000000000064', kind: 'RESTAURANT' as const, name: 'Mesón', active: true };
    const api = fakeVenuesAdminApi({ create: jest.fn().mockResolvedValue({ ok: true, venue: created }) });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);

    await fireEvent.press(await screen.findByRole('radio', { name: venuesText.kind.RESTAURANT }));
    await fireEvent.changeText(screen.getByLabelText(venuesText.add.name), 'Mesón');
    await fireEvent.press(screen.getByRole('button', { name: venuesText.add.submit }));

    await waitFor(() => expect(api.create).toHaveBeenCalledWith('RESTAURANT', 'Mesón'));
  });

  it('submits the name with the done key', async () => {
    const created = { id: '6f1c1f1e-0000-4000-8000-000000000063', kind: 'HOTEL' as const, name: 'Aula', active: true };
    const api = fakeVenuesAdminApi({ create: jest.fn().mockResolvedValue({ ok: true, venue: created }) });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);
    const field = await screen.findByLabelText(venuesText.add.name);

    expect(field.props.returnKeyType).toBe('done');
    await fireEvent.changeText(field, 'Aula');
    await fireEvent(field, 'submitEditing');

    expect(api.create).toHaveBeenCalledWith('HOTEL', 'Aula');
  });

  it('asks for a name without calling the server when the field is blank', async () => {
    const api = fakeVenuesAdminApi();
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);

    await fireEvent.changeText(await screen.findByLabelText(venuesText.add.name), '   ');
    await fireEvent.press(screen.getByRole('button', { name: venuesText.add.submit }));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${venuesText.fieldErrors.REQUIRED}`);
    expect(api.create).not.toHaveBeenCalled();
  });

  it('explains a repeated name and keeps what was typed', async () => {
    const api = fakeVenuesAdminApi({
      create: jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'VENUE_NAME_TAKEN' }),
    });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);

    await fireEvent.changeText(await screen.findByLabelText(venuesText.add.name), 'Hotel ficticio');
    await fireEvent.press(screen.getByRole('button', { name: venuesText.add.submit }));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${venuesText.errors.VENUE_NAME_TAKEN}`);
    expect(screen.getByLabelText(venuesText.add.name).props.value).toBe('Hotel ficticio');
  });

  it('renames a venue starting from its current name without offering to change its kind', async () => {
    const renamed = { ...seaView, name: 'Hotel nuevo' };
    const api = fakeVenuesAdminApi({ rename: jest.fn().mockResolvedValue({ ok: true, venue: renamed }) });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);

    await fireEvent.press(await row(seaView.name));
    const field = screen.getByLabelText(venuesText.rename.name);
    expect(field.props.value).toBe(seaView.name);
    expect(screen.getAllByRole('radio')).toHaveLength(2);
    await fireEvent.changeText(field, ' Hotel nuevo ');
    await fireEvent.press(screen.getByRole('button', { name: venuesText.rename.save }));

    expect(await screen.findByText('Hotel nuevo')).toBeOnTheScreen();
    expect(api.rename).toHaveBeenCalledWith(seaView.id, 'Hotel nuevo');
    expect(screen.queryByLabelText(venuesText.rename.name)).not.toBeOnTheScreen();
  });

  it('cancels a rename without calling the server', async () => {
    const api = fakeVenuesAdminApi();
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);
    await fireEvent.press(await row(seaView.name));

    await fireEvent.press(screen.getByRole('button', { name: venuesText.rename.cancel }));

    expect(screen.queryByLabelText(venuesText.rename.name)).not.toBeOnTheScreen();
    expect(api.rename).not.toHaveBeenCalled();
  });

  it('explains a rename to a name already taken and keeps the editor open', async () => {
    const api = fakeVenuesAdminApi({
      rename: jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'VENUE_NAME_TAKEN' }),
    });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);
    await fireEvent.press(await row(seaView.name));

    await fireEvent.changeText(screen.getByLabelText(venuesText.rename.name), 'Otro');
    await fireEvent.press(screen.getByRole('button', { name: venuesText.rename.save }));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${venuesText.errors.VENUE_NAME_TAKEN}`);
    expect(screen.getByLabelText(venuesText.rename.name)).toBeOnTheScreen();
  });

  it('asks for confirmation with an alert dialog before deactivating and does not call the server yet', async () => {
    useWebDialog();
    const api = fakeVenuesAdminApi();
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);

    await startDeactivation(seaView.name);

    expect(screen.getByLabelText(venuesText.deactivate.title(seaView.name)).props.role).toBe('alertdialog');
    expect(screen.getByText(venuesText.deactivate.warning)).toBeOnTheScreen();
    expect(venuesText.deactivate.warning).toContain('definitiva');
    expect(api.deactivate).not.toHaveBeenCalled();
  });

  it('keeps the venue when the deactivation is cancelled', async () => {
    useWebDialog();
    const api = fakeVenuesAdminApi();
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);
    await startDeactivation(seaView.name);

    await fireEvent.press(screen.getByRole('button', { name: venuesText.deactivate.cancel }));

    expect(screen.queryByLabelText(venuesText.deactivate.title(seaView.name))).not.toBeOnTheScreen();
    expect(screen.getByText(seaView.name)).toBeOnTheScreen();
    expect(api.deactivate).not.toHaveBeenCalled();
  });

  it('removes the venue from the list once the deactivation is confirmed', async () => {
    useWebDialog();
    const api = fakeVenuesAdminApi({ deactivate: jest.fn().mockResolvedValue({ ok: true }) });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);
    await startDeactivation(seaView.name);

    await fireEvent.press(screen.getByRole('button', { name: venuesText.deactivate.confirm }));

    await waitFor(() => expect(screen.queryByText(seaView.name)).not.toBeOnTheScreen());
    expect(api.deactivate).toHaveBeenCalledWith(seaView.id);
    expect(screen.getByText(oldMill.name)).toBeOnTheScreen();
  });

  it('tells how many bookings keep the venue from being deactivated', async () => {
    useWebDialog();
    const api = fakeVenuesAdminApi({
      deactivate: jest
        .fn()
        .mockResolvedValue({ ok: false, status: 409, code: 'VENUE_HAS_ACTIVE_BOOKINGS', activeBookings: 2 }),
    });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);
    await startDeactivation(seaView.name);

    await fireEvent.press(screen.getByRole('button', { name: venuesText.deactivate.confirm }));

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${venuesText.activeBookings(2)}`);
    expect(screen.getByText(seaView.name)).toBeOnTheScreen();
  });

  it('reports a failure and closes the confirmation when the deactivation request throws', async () => {
    useWebDialog();
    const api = fakeVenuesAdminApi({ deactivate: jest.fn().mockRejectedValue(new Error('network down')) });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);
    await startDeactivation(seaView.name);

    await fireEvent.press(screen.getByRole('button', { name: venuesText.deactivate.confirm }));

    expect(await screen.findByText(`⚠ ${venuesText.errors.UNKNOWN}`)).toBeOnTheScreen();
    expect(screen.queryByLabelText(venuesText.deactivate.title(seaView.name))).not.toBeOnTheScreen();
  });

  it('asks with a native alert when deactivating from the editor', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
    const api = fakeVenuesAdminApi();
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);
    await fireEvent.press(await row(seaView.name));

    await fireEvent.press(screen.getByRole('button', { name: venuesText.deactivate.action }));

    expect(alert).toHaveBeenCalledWith(
      venuesText.deactivate.title(seaView.name),
      venuesText.deactivate.warning,
      expect.arrayContaining([expect.objectContaining({ style: 'destructive' })]),
    );
    expect(api.deactivate).not.toHaveBeenCalled();
  });

  it('deactivates from the editor after confirming in the dialog', async () => {
    useWebDialog();
    const api = fakeVenuesAdminApi({ deactivate: jest.fn().mockResolvedValue({ ok: true }) });
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={api} />);
    await fireEvent.press(await row(seaView.name));

    await fireEvent.press(screen.getByRole('button', { name: venuesText.deactivate.action }));
    await fireEvent.press(screen.getByRole('button', { name: venuesText.deactivate.confirm }));

    await waitFor(() => expect(screen.queryByText(seaView.name)).not.toBeOnTheScreen());
    expect(hapticSuccess).toHaveBeenCalledTimes(1);
  });

  it('hints that a row can be held and tells how to deactivate in the footer of the list', async () => {
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={fakeVenuesAdminApi()} />);

    expect((await row(seaView.name)).props.accessibilityHint).toBe(venuesText.deactivateHint);
    expect(screen.getByText(venuesText.deactivateTip)).toBeOnTheScreen();
  });

  it('gives every button a role, a label and a height of at least 48 points', async () => {
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={fakeVenuesAdminApi()} />);
    await screen.findByText(seaView.name);
    await fireEvent.press(await row(oldMill.name));

    const buttons = screen.getAllByRole('button');

    expect(buttons.length).toBeGreaterThanOrEqual(4);
    for (const button of buttons) {
      expect(button.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(button)).toBeGreaterThanOrEqual(48);
    }
  });

  it('labels every field and keeps its height of at least 48 points', async () => {
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={fakeVenuesAdminApi()} />);
    await screen.findByText(seaView.name);
    await fireEvent.press(await row(seaView.name));

    for (const label of [venuesText.add.name, venuesText.rename.name]) {
      expect(minHeightOf(screen.getByLabelText(label))).toBeGreaterThanOrEqual(48);
    }
  });

  it('renders every text at 18 points or more', async () => {
    useWebDialog();
    await renderAs('ADMINISTRATOR', <VenuesAdminScreen api={fakeVenuesAdminApi()} />);
    await screen.findByText(seaView.name);
    await startDeactivation(seaView.name);

    const texts = screen.getAllByText(/\S/);

    expect(texts.length).toBeGreaterThan(8);
    for (const text of texts) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});
