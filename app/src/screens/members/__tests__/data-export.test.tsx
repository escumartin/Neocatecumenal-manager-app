import { fireEvent, screen } from '@testing-library/react-native';
import { Share } from 'react-native';
import { MemberDataExportScreen } from '../data-export';
import { ana, exportOf, fakeMembersApi, married } from '../support/test-support';
import { fakeRandomGroupsApi, memberUsedDraws } from '@/screens/groups/support/test-support';
import { renderAs } from '@/screens/communities/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';
import { membersText } from '@/i18n/es/members';
import { dataExportText } from '@/lib/members/data-export-text';

afterEach(() => {
  jest.clearAllMocks();
  jest.restoreAllMocks();
});

function marriedApi() {
  return fakeMembersApi({ exportData: jest.fn().mockResolvedValue({ ok: true, data: exportOf(married) }) });
}

describe('member data copy with marriage and used draws', () => {
  it('shows with whom the member is married', async () => {
    await renderAs(
      'MODERATOR',
      <MemberDataExportScreen memberId={married.id} api={marriedApi()} groupsApi={fakeRandomGroupsApi()} />,
    );

    expect(await screen.findByText(/Matrimonio: con Luis Álvarez/)).toBeOnTheScreen();
  });

  it('says single when the member has no marriage', async () => {
    await renderAs(
      'MODERATOR',
      <MemberDataExportScreen memberId={ana.id} api={fakeMembersApi()} groupsApi={fakeRandomGroupsApi()} />,
    );

    expect(await screen.findByText(/Sin matrimonio registrado/)).toBeOnTheScreen();
  });

  it('lists the used draws with date, group number and companions', async () => {
    await renderAs(
      'MODERATOR',
      <MemberDataExportScreen memberId={ana.id} api={fakeMembersApi()} groupsApi={fakeRandomGroupsApi()} />,
    );

    expect(await screen.findByText(/30\/11\/2026: grupo 2, con Marta, Luis Álvarez/)).toBeOnTheScreen();
    expect(screen.getByText(/02\/11\/2026: grupo 1, sin compañeros/)).toBeOnTheScreen();
  });

  it('shares the composed copy as text', async () => {
    const share = jest.spyOn(Share, 'share').mockResolvedValue({ action: 'sharedAction', activityType: undefined });
    await renderAs(
      'MODERATOR',
      <MemberDataExportScreen memberId={ana.id} api={fakeMembersApi()} groupsApi={fakeRandomGroupsApi()} />,
    );

    await fireEvent.press(await screen.findByRole('button', { name: membersText.dataExport.share }));

    expect(share).toHaveBeenCalledWith({
      message: dataExportText({ ...exportOf(ana), usedDraws: memberUsedDraws }),
      title: membersText.dataExport.title,
    });
  });

  it('offers no partial copy and a retry when the used draws cannot be loaded', async () => {
    const exportMemberUsed = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, draws: memberUsedDraws });
    await renderAs(
      'MODERATOR',
      <MemberDataExportScreen
        memberId={ana.id}
        api={fakeMembersApi()}
        groupsApi={fakeRandomGroupsApi({ exportMemberUsed })}
      />,
    );

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${membersText.dataExport.loadError}`);
    expect(screen.queryByRole('button', { name: membersText.dataExport.share })).not.toBeOnTheScreen();
    expect(screen.queryByText(/Copia de los datos de Ana Pérez/)).not.toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: membersText.retry }));

    expect(await screen.findByText(/Sin matrimonio registrado/)).toBeOnTheScreen();
  });

  it('offers no partial copy when the member data cannot be loaded', async () => {
    const api = fakeMembersApi({ exportData: jest.fn().mockResolvedValue({ ok: false, status: 500 }) });
    await renderAs('MODERATOR', <MemberDataExportScreen memberId={ana.id} api={api} groupsApi={fakeRandomGroupsApi()} />);

    expect(await screen.findByRole('alert')).toHaveTextContent(`⚠ ${membersText.dataExport.loadError}`);
    expect(screen.queryByText(/30\/11\/2026/)).not.toBeOnTheScreen();
  });

  it('keeps the controls labelled and at least 48 px tall and texts at least 18 px', async () => {
    await renderAs(
      'MODERATOR',
      <MemberDataExportScreen memberId={ana.id} api={fakeMembersApi()} groupsApi={fakeRandomGroupsApi()} />,
    );
    await screen.findByText(/Sin matrimonio registrado/);

    for (const control of screen.getAllByRole('button')) {
      expect(control.props.accessibilityLabel).toBeTruthy();
      expect(minHeightOf(control)).toBeGreaterThanOrEqual(48);
    }
    for (const text of screen.getAllByText(/./)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});
