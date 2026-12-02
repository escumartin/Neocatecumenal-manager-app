import { act, renderHook, waitFor } from '@testing-library/react-native';
import { useUpcomingEvents } from '../use-upcoming-events';
import { convivenceEvent, eventPage, fakeEventsApi, wordEvent } from '@/screens/events/support/test-support';

describe('useUpcomingEvents', () => {
  it('loads the upcoming events in the order the server sends them', async () => {
    const api = fakeEventsApi();

    const { result } = await renderHook(() => useUpcomingEvents(api));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.events).toEqual([wordEvent, convivenceEvent]);
    expect(api.list).toHaveBeenCalledWith({ page: 0, size: 100 });
  });

  it('is loading while the server answers', async () => {
    const api = fakeEventsApi({ list: jest.fn().mockReturnValue(new Promise(() => undefined)) });

    const { result } = await renderHook(() => useUpcomingEvents(api));

    expect(result.current.status).toBe('loading');
  });

  it('does not call the server while it is disabled', async () => {
    const api = fakeEventsApi();

    const { result } = await renderHook(() => useUpcomingEvents(api, { enabled: false }));

    expect(result.current.status).toBe('idle');
    expect(api.list).not.toHaveBeenCalled();
  });

  it('asks for the chosen community', async () => {
    const api = fakeEventsApi();

    await renderHook(() => useUpcomingEvents(api, { communityId: 'community-2' }));

    await waitFor(() => expect(api.list).toHaveBeenCalledWith({ communityId: 'community-2', page: 0, size: 100 }));
  });

  it('reports an error when the server fails', async () => {
    const api = fakeEventsApi({ list: jest.fn().mockResolvedValue({ ok: false, status: 500 }) });

    const { result } = await renderHook(() => useUpcomingEvents(api));

    await waitFor(() => expect(result.current.status).toBe('error'));
    expect(result.current.events).toEqual([]);
  });

  it('reports an error when the call is rejected', async () => {
    const api = fakeEventsApi({ list: jest.fn().mockRejectedValue(new Error('network down')) });

    const { result } = await renderHook(() => useUpcomingEvents(api));

    await waitFor(() => expect(result.current.status).toBe('error'));
  });

  it('reloads after an error', async () => {
    const list = jest.fn().mockResolvedValueOnce({ ok: false, status: 500 }).mockResolvedValueOnce(eventPage([wordEvent]));
    const api = fakeEventsApi({ list });
    const { result } = await renderHook(() => useUpcomingEvents(api));
    await waitFor(() => expect(result.current.status).toBe('error'));

    await act(() => result.current.reload());

    expect(result.current.status).toBe('ready');
    expect(result.current.events).toEqual([wordEvent]);
  });

  it('appends the next page when there are more events than loaded', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(eventPage([wordEvent], 0, 2))
      .mockResolvedValueOnce(eventPage([convivenceEvent], 1, 2));
    const api = fakeEventsApi({ list });
    const { result } = await renderHook(() => useUpcomingEvents(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.hasMore).toBe(true);

    await act(() => result.current.loadMore());

    expect(list).toHaveBeenLastCalledWith({ page: 1, size: 100 });
    expect(result.current.events).toEqual([wordEvent, convivenceEvent]);
    expect(result.current.hasMore).toBe(false);
  });

  it('has nothing more to load when the first page holds everything', async () => {
    const api = fakeEventsApi();
    const { result } = await renderHook(() => useUpcomingEvents(api));

    await waitFor(() => expect(result.current.status).toBe('ready'));

    expect(result.current.hasMore).toBe(false);
  });

  it('is loading more while the next page is on its way', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const list = jest
      .fn()
      .mockResolvedValueOnce(eventPage([wordEvent], 0, 2))
      .mockReturnValueOnce(new Promise((resolve) => (finish = resolve)));
    const api = fakeEventsApi({ list });
    const { result } = await renderHook(() => useUpcomingEvents(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    let pending: Promise<unknown> = Promise.resolve();
    await act(async () => {
      pending = result.current.loadMore();
    });
    expect(result.current.loadingMore).toBe(true);

    await act(async () => {
      finish(eventPage([convivenceEvent], 1, 2));
      await pending;
    });
    expect(result.current.loadingMore).toBe(false);
  });

  it('keeps the loaded events and reports the error when the next page fails', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(eventPage([wordEvent], 0, 2))
      .mockResolvedValueOnce({ ok: false, status: 500 });
    const api = fakeEventsApi({ list });
    const { result } = await renderHook(() => useUpcomingEvents(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    await act(() => result.current.loadMore());

    expect(result.current.loadMoreError).toBe(true);
    expect(result.current.loadingMore).toBe(false);
    expect(result.current.status).toBe('ready');
    expect(result.current.events).toEqual([wordEvent]);
    expect(result.current.hasMore).toBe(true);
  });

  it('reports the error when the next page call is rejected and clears it on a successful retry', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(eventPage([wordEvent], 0, 2))
      .mockRejectedValueOnce(new Error('network down'))
      .mockResolvedValueOnce(eventPage([convivenceEvent], 1, 2));
    const api = fakeEventsApi({ list });
    const { result } = await renderHook(() => useUpcomingEvents(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));
    await act(() => result.current.loadMore());
    expect(result.current.loadMoreError).toBe(true);

    await act(() => result.current.loadMore());

    expect(result.current.loadMoreError).toBe(false);
    expect(result.current.events).toEqual([wordEvent, convivenceEvent]);
  });
});
