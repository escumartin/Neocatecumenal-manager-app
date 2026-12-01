import { act, renderHook } from '@testing-library/react-native';
import { useRandomGroups } from '../use-random-groups';
import { deferred, fakeRandomGroupsApi, threeGroups } from '@/screens/groups/support/test-support';

type Props = { communityId: string | undefined; enabled: boolean };

function hookWith(api = fakeRandomGroupsApi(), initial: Props = { communityId: 'community-a', enabled: true }) {
  return renderHook(({ communityId, enabled }: Props) => useRandomGroups(communityId, api, enabled), {
    initialProps: initial,
  });
}

describe('useRandomGroups community', () => {
  it('asks for the community it was given', async () => {
    const api = fakeRandomGroupsApi();
    const { result } = await hookWith(api);

    await act(async () => {
      await result.current.generate(3);
    });

    expect(api.draw).toHaveBeenCalledWith(3, 'community-a', true);
  });

  it('goes back to idle and drops the result when the community changes', async () => {
    const { result, rerender } = await hookWith();
    await act(async () => {
      await result.current.generate(3);
    });
    expect(result.current.status).toBe('ready');

    await rerender({ communityId: 'community-b', enabled: true });

    expect(result.current.status).toBe('idle');
    expect(result.current.groups).toEqual([]);
  });

  it('does not redraw a previous community after it changes', async () => {
    const api = fakeRandomGroupsApi();
    const { result, rerender } = await hookWith(api);
    await act(async () => {
      await result.current.generate(3);
    });
    await rerender({ communityId: 'community-b', enabled: true });

    await act(async () => {
      await result.current.redraw();
    });

    expect(api.draw).toHaveBeenCalledTimes(1);
  });

  it('discards an answer that arrives after the community changed', async () => {
    const pending = deferred();
    const api = fakeRandomGroupsApi({ draw: jest.fn().mockReturnValue(pending.promise) as never });
    const { result, rerender } = await hookWith(api);
    await act(async () => {
      void result.current.generate(3);
    });
    await rerender({ communityId: 'community-b', enabled: true });

    await act(async () => {
      pending.resolve({ ok: true, groups: threeGroups });
    });

    expect(result.current.status).toBe('idle');
    expect(result.current.groups).toEqual([]);
  });

  it('goes back to idle and drops the result when the session ends', async () => {
    const { result, rerender } = await hookWith();
    await act(async () => {
      await result.current.generate(3);
    });

    await rerender({ communityId: 'community-a', enabled: false });

    expect(result.current.status).toBe('idle');
    expect(result.current.groups).toEqual([]);
  });

  it('does not keep the result for a later session', async () => {
    const { result, rerender } = await hookWith();
    await act(async () => {
      await result.current.generate(3);
    });
    await rerender({ communityId: 'community-a', enabled: false });

    await rerender({ communityId: 'community-a', enabled: true });

    expect(result.current.status).toBe('idle');
    expect(result.current.groups).toEqual([]);
  });

  it('ignores an answer that arrives after the screen is gone', async () => {
    const pending = deferred();
    const error = jest.spyOn(console, 'error').mockImplementation(() => undefined);
    const api = fakeRandomGroupsApi({ draw: jest.fn().mockReturnValue(pending.promise) as never });
    const { result, unmount } = await hookWith(api);
    await act(async () => {
      void result.current.generate(3);
    });

    await unmount();
    await act(async () => {
      pending.resolve({ ok: true, groups: threeGroups });
    });

    expect(error).not.toHaveBeenCalled();
    error.mockRestore();
  });
});
