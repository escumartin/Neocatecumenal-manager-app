import { act, renderHook, waitFor } from '@testing-library/react-native';
import { useMemberDataExport } from '../use-member-data-export';
import { fakeRandomGroupsApi, memberUsedDraws } from '@/screens/groups/support/test-support';
import { ana, exportOf, fakeMembersApi, married } from '@/screens/members/support/test-support';

describe('useMemberDataExport', () => {
  it('joins the member data copy with the used draws of the member', async () => {
    const api = fakeMembersApi({ exportData: jest.fn().mockResolvedValue({ ok: true, data: exportOf(married) }) });
    const groupsApi = fakeRandomGroupsApi();

    const { result } = await renderHook(() => useMemberDataExport(married.id, api, groupsApi));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.data).toEqual({ ...exportOf(married), usedDraws: memberUsedDraws });
    expect(api.exportData).toHaveBeenCalledWith(married.id);
    expect(groupsApi.exportMemberUsed).toHaveBeenCalledWith(married.id);
  });

  it('starts loading', async () => {
    const api = fakeMembersApi({ exportData: jest.fn().mockReturnValue(new Promise(() => undefined)) });

    const { result } = await renderHook(() => useMemberDataExport(ana.id, api, fakeRandomGroupsApi()));

    expect(result.current.status).toBe('loading');
    expect(result.current.data).toBeNull();
  });

  it.each([
    ['the member data is refused', fakeMembersApi({ exportData: jest.fn().mockResolvedValue({ ok: false, status: 409 }) }), fakeRandomGroupsApi()],
    ['the member data fails', fakeMembersApi({ exportData: jest.fn().mockRejectedValue(new Error('network down')) }), fakeRandomGroupsApi()],
    ['the used draws are refused', fakeMembersApi(), fakeRandomGroupsApi({ exportMemberUsed: jest.fn().mockResolvedValue({ ok: false, status: 500 }) })],
    ['the used draws fail', fakeMembersApi(), fakeRandomGroupsApi({ exportMemberUsed: jest.fn().mockRejectedValue(new Error('network down')) })],
  ])('offers no partial copy when %s', async (_name, api, groupsApi) => {
    const { result } = await renderHook(() => useMemberDataExport(ana.id, api, groupsApi));

    await waitFor(() => expect(result.current.status).toBe('error'));
    expect(result.current.data).toBeNull();
  });

  it('loads both again on reload', async () => {
    const exportData = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, data: exportOf(ana) });
    const api = fakeMembersApi({ exportData });
    const groupsApi = fakeRandomGroupsApi();
    const { result } = await renderHook(() => useMemberDataExport(ana.id, api, groupsApi));
    await waitFor(() => expect(result.current.status).toBe('error'));

    await act(async () => result.current.reload());

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(groupsApi.exportMemberUsed).toHaveBeenCalledTimes(2);
  });
});
