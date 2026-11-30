import { fireEvent, screen } from '@testing-library/react-native';
import * as Clipboard from 'expo-clipboard';
import { Platform, Share } from 'react-native';
import { GroupsScreen } from '../index';
import { fakeRandomGroupsApi } from '../support/test-support';
import { groupsText } from '@/i18n/es/groups';
import { renderAs } from '@/screens/communities/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';

jest.mock('expo-clipboard', () => ({ setStringAsync: jest.fn().mockResolvedValue(true) }));

const expectedText = 'Grupo 1\nLuis Álvarez\n\nGrupo 2\nAna Pérez\nMarta\n\nGrupo 3\n(vacío)';

async function showResult() {
  await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);
  await fireEvent.press(screen.getByRole('button', { name: groupsText.generate }));
  await screen.findAllByTestId('group-card');
}

beforeEach(() => {
  jest.spyOn(Share, 'share').mockResolvedValue({ action: 'sharedAction', activityType: undefined });
});

afterEach(() => {
  jest.restoreAllMocks();
  jest.clearAllMocks();
});

describe('groups screen share', () => {
  it('offers nothing to copy or share before a result is shown', async () => {
    await renderAs('REGISTERED', <GroupsScreen api={fakeRandomGroupsApi()} />);

    expect(screen.queryByRole('button', { name: groupsText.copy })).not.toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: groupsText.share })).not.toBeOnTheScreen();
  });

  it('copies the groups as text and confirms it', async () => {
    await showResult();

    await fireEvent.press(screen.getByRole('button', { name: groupsText.copy }));

    expect(Clipboard.setStringAsync).toHaveBeenCalledWith(expectedText);
    expect(await screen.findByText(groupsText.copied)).toBeOnTheScreen();
    expect(screen.getByText(groupsText.copied).props.role).toBe('status');
    expect(screen.getByText(groupsText.copied).props.accessibilityLiveRegion).toBe('polite');
  });

  it('tells when the text could not be copied', async () => {
    jest.mocked(Clipboard.setStringAsync).mockRejectedValueOnce(new Error('denied'));
    await showResult();

    await fireEvent.press(screen.getByRole('button', { name: groupsText.copy }));

    expect(await screen.findByText(new RegExp(groupsText.copyError))).toBeOnTheScreen();
    expect(screen.queryByText(groupsText.copied)).not.toBeOnTheScreen();
  });

  it('opens the share sheet with the same text', async () => {
    await showResult();

    await fireEvent.press(screen.getByRole('button', { name: groupsText.share }));

    expect(Share.share).toHaveBeenCalledWith({ message: expectedText });
  });

  it('tells when the text could not be shared', async () => {
    jest.mocked(Share.share).mockRejectedValueOnce(new Error('cancelled by system'));
    await showResult();

    await fireEvent.press(screen.getByRole('button', { name: groupsText.share }));

    expect(await screen.findByText(new RegExp(groupsText.shareError))).toBeOnTheScreen();
  });

  it('hides sharing but keeps copying when the platform cannot share', async () => {
    jest.replaceProperty(Platform, 'OS', 'web');
    await showResult();

    expect(screen.queryByRole('button', { name: groupsText.share })).not.toBeOnTheScreen();
    expect(screen.getByRole('button', { name: groupsText.copy })).toBeOnTheScreen();
  });

  it('gives both actions a label, 48 px and 18 px text', async () => {
    await showResult();

    for (const label of [groupsText.copy, groupsText.share]) {
      expect(minHeightOf(screen.getByRole('button', { name: label }))).toBeGreaterThanOrEqual(48);
      expect(fontSizeOf(screen.getByText(label))).toBeGreaterThanOrEqual(18);
    }
  });

  it('drops the confirmation when the groups are drawn again', async () => {
    await showResult();
    await fireEvent.press(screen.getByRole('button', { name: groupsText.copy }));
    await screen.findByText(groupsText.copied);

    await fireEvent.press(screen.getByRole('button', { name: groupsText.redraw }));

    await screen.findAllByTestId('group-card');
    expect(screen.queryByText(groupsText.copied)).not.toBeOnTheScreen();
  });
});
