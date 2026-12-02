import { act, renderHook } from '@testing-library/react-native';
import { useUpdateEvent } from '../use-update-event';
import { fakeEventsApi, wordEvent } from '@/screens/events/support/test-support';

const input = { version: 0, title: 'Penitencial', readings: 'Salmo 51' };

describe('useUpdateEvent', () => {
  it('sends the changes with the scope and returns the edited event', async () => {
    const api = fakeEventsApi();
    const { result } = await renderHook(() => useUpdateEvent(api));

    let outcome;
    await act(async () => {
      outcome = await result.current.update(wordEvent.id, input, 'OCCURRENCE');
    });

    expect(api.update).toHaveBeenCalledWith(wordEvent.id, input, 'OCCURRENCE');
    expect(outcome).toEqual({ ok: true, event: { ...wordEvent, version: 1 } });
    expect(result.current.submitting).toBe(false);
  });

  it('is submitting while the server answers', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const api = fakeEventsApi({ update: jest.fn().mockReturnValue(new Promise((resolve) => (finish = resolve))) });
    const { result } = await renderHook(() => useUpdateEvent(api));

    let pending: Promise<unknown> = Promise.resolve();
    await act(async () => {
      pending = result.current.update(wordEvent.id, input);
    });
    expect(result.current.submitting).toBe(true);

    await act(async () => {
      finish({ ok: true, event: wordEvent });
      await pending;
    });
    expect(result.current.submitting).toBe(false);
  });

  it('returns the failure of the server', async () => {
    const failure = { ok: false as const, status: 409, code: 'CONCURRENT_MODIFICATION' };
    const api = fakeEventsApi({ update: jest.fn().mockResolvedValue(failure) });
    const { result } = await renderHook(() => useUpdateEvent(api));

    let outcome;
    await act(async () => {
      outcome = await result.current.update(wordEvent.id, input);
    });

    expect(outcome).toEqual(failure);
  });

  it('stops submitting when the call is rejected', async () => {
    const api = fakeEventsApi({ update: jest.fn().mockRejectedValue(new Error('network down')) });
    const { result } = await renderHook(() => useUpdateEvent(api));

    await act(async () => {
      await expect(result.current.update(wordEvent.id, input)).rejects.toThrow('network down');
    });

    expect(result.current.submitting).toBe(false);
  });

  it('sends once when submitted twice while the server answers', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const api = fakeEventsApi({ update: jest.fn().mockReturnValue(new Promise((resolve) => (finish = resolve))) });
    const { result } = await renderHook(() => useUpdateEvent(api));

    let first: Promise<unknown> = Promise.resolve();
    let second: unknown;
    await act(async () => {
      first = result.current.update(wordEvent.id, input);
      second = await result.current.update(wordEvent.id, input);
    });
    await act(async () => {
      finish({ ok: true, event: wordEvent });
      await first;
    });

    expect(api.update).toHaveBeenCalledTimes(1);
    expect(second).toBeNull();
  });
});
