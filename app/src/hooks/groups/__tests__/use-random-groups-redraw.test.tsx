import { act, renderHook } from '@testing-library/react-native';
import { useRandomGroups } from '../use-random-groups';
import { deferred, fakeRandomGroupsApi, threeGroups } from '@/screens/groups/support/test-support';

const otherGroups = [
  { number: 1, members: [{ givenName: 'Eva' }] },
  { number: 2, members: [{ givenName: 'Raúl' }] },
];

describe('useRandomGroups redraw', () => {
  it('draws again with the same number and replaces the result', async () => {
    const draw = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, groups: threeGroups })
      .mockResolvedValueOnce({ ok: true, groups: otherGroups });
    const { result } = await renderHook(() => useRandomGroups(undefined, fakeRandomGroupsApi({ draw })));
    await act(async () => {
      await result.current.generate(4);
    });

    await act(async () => {
      await result.current.redraw();
    });

    expect(draw).toHaveBeenNthCalledWith(2, 4, undefined, true);
    expect(result.current.groups).toEqual(otherGroups);
  });

  it('does nothing when there is nothing drawn yet', async () => {
    const api = fakeRandomGroupsApi();
    const { result } = await renderHook(() => useRandomGroups(undefined, api));

    await act(async () => {
      await result.current.redraw();
    });

    expect(api.draw).not.toHaveBeenCalled();
    expect(result.current.status).toBe('idle');
  });

  it('draws with the new number when generating again with another one', async () => {
    const api = fakeRandomGroupsApi();
    const { result } = await renderHook(() => useRandomGroups(undefined, api));
    await act(async () => {
      await result.current.generate(2);
    });

    await act(async () => {
      await result.current.generate(5);
    });
    await act(async () => {
      await result.current.redraw();
    });

    expect(api.draw).toHaveBeenNthCalledWith(2, 5, undefined, true);
    expect(api.draw).toHaveBeenNthCalledWith(3, 5, undefined, true);
  });

  it('keeps only the answer to the last request when several are pending', async () => {
    const first = deferred();
    const second = deferred();
    const draw = jest.fn().mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);
    const { result } = await renderHook(() => useRandomGroups(undefined, fakeRandomGroupsApi({ draw })));

    await act(async () => {
      void result.current.generate(2);
      void result.current.generate(2);
    });
    await act(async () => {
      second.resolve({ ok: true, groups: otherGroups });
    });
    await act(async () => {
      first.resolve({ ok: true, groups: threeGroups });
    });

    expect(result.current.groups).toEqual(otherGroups);
    expect(result.current.status).toBe('ready');
  });

  it('ignores a late failure of an older request', async () => {
    const first = deferred();
    const second = deferred();
    const draw = jest.fn().mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);
    const { result } = await renderHook(() => useRandomGroups(undefined, fakeRandomGroupsApi({ draw })));

    await act(async () => {
      void result.current.generate(2);
      void result.current.generate(2);
    });
    await act(async () => {
      second.resolve({ ok: true, groups: otherGroups });
    });
    await act(async () => {
      first.resolve({ ok: false, status: 500 });
    });

    expect(result.current.status).toBe('ready');
    expect(result.current.groups).toEqual(otherGroups);
  });

  it('drops the previous result while drawing and when the request fails', async () => {
    const draw = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, groups: threeGroups })
      .mockRejectedValueOnce(new Error('network down'));
    const { result } = await renderHook(() => useRandomGroups(undefined, fakeRandomGroupsApi({ draw })));
    await act(async () => {
      await result.current.generate(3);
    });

    await act(async () => {
      await result.current.redraw();
    });

    expect(result.current.status).toBe('error');
    expect(result.current.groups).toEqual([]);
  });

  it('draws again with the same couples option as the shown result', async () => {
    const api = fakeRandomGroupsApi();
    const { result } = await renderHook(() => useRandomGroups(undefined, api));
    await act(async () => {
      await result.current.generate(4, false);
    });

    await act(async () => {
      await result.current.redraw();
    });

    expect(api.draw).toHaveBeenNthCalledWith(2, 4, undefined, false);
  });
});
