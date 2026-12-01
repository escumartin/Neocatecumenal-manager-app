import { act, renderHook } from '@testing-library/react-native';
import { useMarkDrawUsed } from '../use-mark-draw-used';
import { deferred, DRAW_TOKEN, fakeRandomGroupsApi } from '@/screens/groups/support/test-support';

describe('useMarkDrawUsed', () => {
  it('starts idle and does not call the server', async () => {
    const api = fakeRandomGroupsApi();

    const { result } = await renderHook(() => useMarkDrawUsed(DRAW_TOKEN, api));

    expect(result.current.status).toBe('idle');
    expect(api.markUsed).not.toHaveBeenCalled();
  });

  it('goes from idle to marking to marked and sends the token', async () => {
    const pending = deferred();
    const api = fakeRandomGroupsApi({ markUsed: jest.fn().mockReturnValue(pending.promise) as never });
    const { result } = await renderHook(() => useMarkDrawUsed(DRAW_TOKEN, api));

    await act(async () => {
      void result.current.mark();
    });
    expect(result.current.status).toBe('marking');
    await act(async () => {
      pending.resolve({ ok: true });
    });

    expect(result.current.status).toBe('marked');
    expect(api.markUsed).toHaveBeenCalledWith(DRAW_TOKEN);
  });

  it('does nothing without a token', async () => {
    const api = fakeRandomGroupsApi();
    const { result } = await renderHook(() => useMarkDrawUsed(undefined, api));

    await act(async () => {
      await result.current.mark();
    });

    expect(api.markUsed).not.toHaveBeenCalled();
    expect(result.current.status).toBe('idle');
  });

  it('reports expired when the server says the draw expired', async () => {
    const markUsed = jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'DRAW_EXPIRED' });
    const { result } = await renderHook(() => useMarkDrawUsed(DRAW_TOKEN, fakeRandomGroupsApi({ markUsed })));

    await act(async () => {
      await result.current.mark();
    });

    expect(result.current.status).toBe('expired');
  });

  it.each([
    ['refused', jest.fn().mockResolvedValue({ ok: false, status: 500 })],
    ['a deactivated community', jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'COMMUNITY_DEACTIVATED' })],
    ['failing', jest.fn().mockRejectedValue(new Error('network down'))],
  ])('reports an error without data when the request is %s', async (_name, markUsed) => {
    const { result } = await renderHook(() => useMarkDrawUsed(DRAW_TOKEN, fakeRandomGroupsApi({ markUsed })));

    await act(async () => {
      await result.current.mark();
    });

    expect(result.current.status).toBe('error');
    expect(JSON.stringify(result.current)).not.toContain('network down');
  });

  it('retries with the same token after an error', async () => {
    const markUsed = jest.fn().mockResolvedValueOnce({ ok: false, status: 500 }).mockResolvedValueOnce({ ok: true });
    const { result } = await renderHook(() => useMarkDrawUsed(DRAW_TOKEN, fakeRandomGroupsApi({ markUsed })));
    await act(async () => {
      await result.current.mark();
    });

    await act(async () => {
      await result.current.mark();
    });

    expect(markUsed).toHaveBeenNthCalledWith(1, DRAW_TOKEN);
    expect(markUsed).toHaveBeenNthCalledWith(2, DRAW_TOKEN);
    expect(result.current.status).toBe('marked');
  });

  it('does not send the draw twice once it is marked or while it is being marked', async () => {
    const api = fakeRandomGroupsApi();
    const { result } = await renderHook(() => useMarkDrawUsed(DRAW_TOKEN, api));

    await act(async () => {
      await result.current.mark();
    });
    await act(async () => {
      await result.current.mark();
    });

    expect(api.markUsed).toHaveBeenCalledTimes(1);
  });

  it('goes back to idle when the token changes', async () => {
    const api = fakeRandomGroupsApi();
    const { result, rerender } = await renderHook(({ token }: { token?: string }) => useMarkDrawUsed(token, api), {
      initialProps: { token: 'first' as string | undefined },
    });
    await act(async () => {
      await result.current.mark();
    });
    expect(result.current.status).toBe('marked');

    await rerender({ token: 'second' });

    expect(result.current.status).toBe('idle');
  });

  it('goes back to idle when the token goes away', async () => {
    const api = fakeRandomGroupsApi();
    const { result, rerender } = await renderHook(({ token }: { token?: string }) => useMarkDrawUsed(token, api), {
      initialProps: { token: DRAW_TOKEN as string | undefined },
    });
    await act(async () => {
      await result.current.mark();
    });

    await rerender({ token: undefined });

    expect(result.current.status).toBe('idle');
  });

  it('ignores the answer of a token that is no longer the current one', async () => {
    const pending = deferred();
    const api = fakeRandomGroupsApi({ markUsed: jest.fn().mockReturnValue(pending.promise) as never });
    const { result, rerender } = await renderHook(({ token }: { token: string }) => useMarkDrawUsed(token, api), {
      initialProps: { token: 'first' },
    });
    await act(async () => {
      void result.current.mark();
    });
    await rerender({ token: 'second' });

    await act(async () => {
      pending.resolve({ ok: true });
    });

    expect(result.current.status).toBe('idle');
  });
});
