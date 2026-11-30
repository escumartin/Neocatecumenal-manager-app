import { act, renderHook, waitFor } from '@testing-library/react-native';
import { useRandomGroups } from '../use-random-groups';
import { deferred, emptyGroups, fakeRandomGroupsApi, threeGroups } from '@/screens/groups/support/test-support';

describe('useRandomGroups', () => {
  it('starts idle and does not call the server', async () => {
    const api = fakeRandomGroupsApi();

    const { result } = await renderHook(() => useRandomGroups(undefined, api));

    expect(result.current.status).toBe('idle');
    expect(result.current.groups).toEqual([]);
    expect(api.draw).not.toHaveBeenCalled();
  });

  it('goes from idle to loading to ready with the groups', async () => {
    const pending = deferred();
    const api = fakeRandomGroupsApi({ draw: jest.fn().mockReturnValue(pending.promise) as never });
    const { result } = await renderHook(() => useRandomGroups(undefined, api));

    await act(async () => {
      void result.current.generate(3);
    });
    expect(result.current.status).toBe('loading');

    await act(async () => {
      pending.resolve({ ok: true, groups: threeGroups });
    });

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.groups).toEqual(threeGroups);
    expect(api.draw).toHaveBeenCalledWith(3, undefined);
  });

  it('reports empty when every group has no members', async () => {
    const api = fakeRandomGroupsApi({ draw: jest.fn().mockResolvedValue({ ok: true, groups: emptyGroups }) });
    const { result } = await renderHook(() => useRandomGroups(undefined, api));

    await act(async () => {
      await result.current.generate(2);
    });

    expect(result.current.status).toBe('empty');
    expect(result.current.groups).toEqual(emptyGroups);
  });

  it.each([
    ['refused', jest.fn().mockResolvedValue({ ok: false, status: 500 })],
    ['failing', jest.fn().mockRejectedValue(new Error('network down'))],
  ])('reports an error without data when the request is %s', async (_name, draw) => {
    const api = fakeRandomGroupsApi({ draw });
    const { result } = await renderHook(() => useRandomGroups(undefined, api));

    await act(async () => {
      await result.current.generate(2);
    });

    expect(result.current.status).toBe('error');
    expect(result.current.groups).toEqual([]);
    expect(JSON.stringify(result.current)).not.toContain('network down');
  });
});
