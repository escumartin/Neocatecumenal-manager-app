import { act, renderHook } from '@testing-library/react-native';
import { useDeleteEvent } from '../use-delete-event';
import { fakeEventsApi, wordEvent } from '@/screens/events/support/test-support';

describe('useDeleteEvent', () => {
  it('deletes the event with the scope', async () => {
    const api = fakeEventsApi();
    const { result } = await renderHook(() => useDeleteEvent(api));

    let outcome;
    await act(async () => {
      outcome = await result.current.remove(wordEvent.id, 'OCCURRENCE');
    });

    expect(api.remove).toHaveBeenCalledWith(wordEvent.id, 'OCCURRENCE');
    expect(outcome).toEqual({ ok: true });
    expect(result.current.deleting).toBe(false);
  });

  it('is deleting while the server answers', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const api = fakeEventsApi({ remove: jest.fn().mockReturnValue(new Promise((resolve) => (finish = resolve))) });
    const { result } = await renderHook(() => useDeleteEvent(api));

    let pending: Promise<unknown> = Promise.resolve();
    await act(async () => {
      pending = result.current.remove(wordEvent.id);
    });
    expect(result.current.deleting).toBe(true);

    await act(async () => {
      finish({ ok: true });
      await pending;
    });
    expect(result.current.deleting).toBe(false);
  });

  it('returns the failure of the server', async () => {
    const failure = { ok: false as const, status: 403, code: 'FORBIDDEN' };
    const api = fakeEventsApi({ remove: jest.fn().mockResolvedValue(failure) });
    const { result } = await renderHook(() => useDeleteEvent(api));

    let outcome;
    await act(async () => {
      outcome = await result.current.remove(wordEvent.id);
    });

    expect(outcome).toEqual(failure);
  });

  it('stops deleting when the call is rejected', async () => {
    const api = fakeEventsApi({ remove: jest.fn().mockRejectedValue(new Error('network down')) });
    const { result } = await renderHook(() => useDeleteEvent(api));

    await act(async () => {
      await expect(result.current.remove(wordEvent.id)).rejects.toThrow('network down');
    });

    expect(result.current.deleting).toBe(false);
  });

  it('deletes once when submitted twice while the server answers', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const api = fakeEventsApi({ remove: jest.fn().mockReturnValue(new Promise((resolve) => (finish = resolve))) });
    const { result } = await renderHook(() => useDeleteEvent(api));

    let first: Promise<unknown> = Promise.resolve();
    let second: unknown;
    await act(async () => {
      first = result.current.remove(wordEvent.id);
      second = await result.current.remove(wordEvent.id);
    });
    await act(async () => {
      finish({ ok: true });
      await first;
    });

    expect(api.remove).toHaveBeenCalledTimes(1);
    expect(second).toBeNull();
  });
});
