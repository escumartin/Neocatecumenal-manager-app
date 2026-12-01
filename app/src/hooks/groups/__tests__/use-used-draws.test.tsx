import { act, renderHook, waitFor } from '@testing-library/react-native';
import { useUsedDraws } from '../use-used-draws';
import { deferred, fakeRandomGroupsApi, usedDraws } from '@/screens/groups/support/test-support';

describe('useUsedDraws', () => {
  it('loads the used draws of the community', async () => {
    const api = fakeRandomGroupsApi();

    const { result } = await renderHook(() => useUsedDraws('community-a', api));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.draws).toEqual(usedDraws);
    expect(api.listUsed).toHaveBeenCalledWith('community-a');
  });

  it('starts loading', async () => {
    const pending = deferred();
    const api = fakeRandomGroupsApi({ listUsed: jest.fn().mockReturnValue(pending.promise) as never });

    const { result } = await renderHook(() => useUsedDraws(undefined, api));

    expect(result.current.status).toBe('loading');
    expect(result.current.draws).toEqual([]);
  });

  it('does not load while disabled', async () => {
    const api = fakeRandomGroupsApi();

    const { result } = await renderHook(() => useUsedDraws(undefined, api, false));

    expect(result.current.status).toBe('idle');
    expect(api.listUsed).not.toHaveBeenCalled();
  });

  it('reports empty when there are no draws', async () => {
    const api = fakeRandomGroupsApi({ listUsed: jest.fn().mockResolvedValue({ ok: true, draws: [] }) });

    const { result } = await renderHook(() => useUsedDraws(undefined, api));

    await waitFor(() => expect(result.current.status).toBe('empty'));
  });

  it.each([
    ['refused', jest.fn().mockResolvedValue({ ok: false, status: 403 })],
    ['failing', jest.fn().mockRejectedValue(new Error('network down'))],
  ])('reports an error without data when the request is %s', async (_name, listUsed) => {
    const api = fakeRandomGroupsApi({ listUsed });

    const { result } = await renderHook(() => useUsedDraws(undefined, api));

    await waitFor(() => expect(result.current.status).toBe('error'));
    expect(result.current.draws).toEqual([]);
    expect(JSON.stringify(result.current)).not.toContain('network down');
  });

  it('shows loading and no stale draws when the community changes', async () => {
    const api = fakeRandomGroupsApi({
      listUsed: jest
        .fn()
        .mockResolvedValueOnce({ ok: true, draws: usedDraws })
        .mockReturnValueOnce(new Promise(() => undefined)),
    });
    const { result, rerender } = await renderHook(({ id }: { id: string }) => useUsedDraws(id, api), {
      initialProps: { id: 'a' },
    });
    await waitFor(() => expect(result.current.status).toBe('ready'));

    await rerender({ id: 'b' });

    expect(result.current.status).toBe('loading');
    expect(result.current.draws).toEqual([]);
  });

  it('deletes a draw and loads the list again', async () => {
    const listUsed = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, draws: usedDraws })
      .mockResolvedValueOnce({ ok: true, draws: [usedDraws[1]] });
    const api = fakeRandomGroupsApi({ listUsed });
    const { result } = await renderHook(() => useUsedDraws('community-a', api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    let outcome: unknown;
    await act(async () => {
      outcome = await result.current.remove('used-2');
    });

    expect(outcome).toEqual({ ok: true });
    expect(api.deleteUsed).toHaveBeenCalledWith('used-2');
    expect(listUsed).toHaveBeenCalledTimes(2);
    expect(result.current.draws).toEqual([usedDraws[1]]);
  });

  it('keeps the list and reports the code when the delete is refused', async () => {
    const deleteUsed = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'COMMUNITY_DEACTIVATED' });
    const api = fakeRandomGroupsApi({ deleteUsed });
    const { result } = await renderHook(() => useUsedDraws('community-a', api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    let outcome: unknown;
    await act(async () => {
      outcome = await result.current.remove('used-2');
    });

    expect(outcome).toEqual({ ok: false, status: 409, code: 'COMMUNITY_DEACTIVATED' });
    expect(api.listUsed).toHaveBeenCalledTimes(1);
    expect(result.current.draws).toEqual(usedDraws);
  });

  it('reports a failure of the delete request itself', async () => {
    const api = fakeRandomGroupsApi({ deleteUsed: jest.fn().mockRejectedValue(new Error('network down')) });
    const { result } = await renderHook(() => useUsedDraws('community-a', api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    let outcome: unknown;
    await act(async () => {
      outcome = await result.current.remove('used-2');
    });

    expect(outcome).toEqual({ ok: false, status: 0 });
  });

  it('reloads on demand', async () => {
    const api = fakeRandomGroupsApi();
    const { result } = await renderHook(() => useUsedDraws('community-a', api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    await act(async () => result.current.reload());

    expect(api.listUsed).toHaveBeenCalledTimes(2);
  });
});
