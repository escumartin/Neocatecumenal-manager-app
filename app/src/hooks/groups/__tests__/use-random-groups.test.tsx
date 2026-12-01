import { act, renderHook, waitFor } from '@testing-library/react-native';
import { useRandomGroups } from '../use-random-groups';
import { deferred, DRAW_TOKEN, emptyGroups, fakeRandomGroupsApi, threeGroups } from '@/screens/groups/support/test-support';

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
    expect(api.draw).toHaveBeenCalledWith(3, undefined, true);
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

  it('keeps couples together by default and sends false when asked', async () => {
    const api = fakeRandomGroupsApi();
    const { result } = await renderHook(() => useRandomGroups(undefined, api));

    await act(async () => {
      await result.current.generate(3);
    });
    await act(async () => {
      await result.current.generate(3, false);
    });

    expect(api.draw).toHaveBeenNthCalledWith(1, 3, undefined, true);
    expect(api.draw).toHaveBeenNthCalledWith(2, 3, undefined, false);
  });

  it('reports whether the sizes came out uneven', async () => {
    const draw = jest.fn().mockResolvedValue({ ok: true, groups: threeGroups, unevenSizes: true });
    const { result } = await renderHook(() => useRandomGroups(undefined, fakeRandomGroupsApi({ draw })));

    await act(async () => {
      await result.current.generate(3);
    });

    expect(result.current.unevenSizes).toBe(true);
  });

  it('treats a missing unevenSizes as even', async () => {
    const draw = jest.fn().mockResolvedValue({ ok: true, groups: threeGroups });
    const { result } = await renderHook(() => useRandomGroups(undefined, fakeRandomGroupsApi({ draw })));

    await act(async () => {
      await result.current.generate(3);
    });

    expect(result.current.unevenSizes).toBe(false);
  });

  it('holds the draw token of the result only in memory', async () => {
    const draw = jest.fn().mockResolvedValue({ ok: true, groups: threeGroups, drawToken: DRAW_TOKEN });
    const { result } = await renderHook(() => useRandomGroups(undefined, fakeRandomGroupsApi({ draw })));
    expect(result.current.drawToken).toBeUndefined();

    await act(async () => {
      await result.current.generate(3);
    });

    expect(result.current.drawToken).toBe(DRAW_TOKEN);
  });

  it('has no token when the answer carries none', async () => {
    const { result } = await renderHook(() => useRandomGroups(undefined, fakeRandomGroupsApi()));

    await act(async () => {
      await result.current.generate(3);
    });

    expect(result.current.status).toBe('ready');
    expect(result.current.drawToken).toBeUndefined();
  });

  it('drops the token while drawing again and when the new draw fails', async () => {
    const pending = deferred();
    const draw = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, groups: threeGroups, drawToken: DRAW_TOKEN })
      .mockReturnValueOnce(pending.promise);
    const { result } = await renderHook(() => useRandomGroups(undefined, fakeRandomGroupsApi({ draw })));
    await act(async () => {
      await result.current.generate(3);
    });

    await act(async () => {
      void result.current.generate(3);
    });
    expect(result.current.drawToken).toBeUndefined();
    await act(async () => {
      pending.resolve({ ok: false, status: 500 });
    });

    expect(result.current.status).toBe('error');
    expect(result.current.drawToken).toBeUndefined();
  });

  it('replaces the token with the one of the new draw', async () => {
    const draw = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, groups: threeGroups, drawToken: 'first' })
      .mockResolvedValueOnce({ ok: true, groups: threeGroups, drawToken: 'second' });
    const { result } = await renderHook(() => useRandomGroups(undefined, fakeRandomGroupsApi({ draw })));

    await act(async () => {
      await result.current.generate(3);
    });
    await act(async () => {
      await result.current.redraw();
    });

    expect(result.current.drawToken).toBe('second');
  });

  it('drops the token when the community changes', async () => {
    const draw = jest.fn().mockResolvedValue({ ok: true, groups: threeGroups, drawToken: DRAW_TOKEN });
    const api = fakeRandomGroupsApi({ draw });
    const { result, rerender } = await renderHook(({ id }: { id: string }) => useRandomGroups(id, api), {
      initialProps: { id: 'community-a' },
    });
    await act(async () => {
      await result.current.generate(3);
    });
    expect(result.current.drawToken).toBe(DRAW_TOKEN);

    await rerender({ id: 'community-b' });

    expect(result.current.drawToken).toBeUndefined();
    expect(result.current.status).toBe('idle');
  });
});
