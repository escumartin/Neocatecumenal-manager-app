import { act, renderHook, waitFor } from '@testing-library/react-native';
import { useNewsPage } from '../use-news-page';
import { communityNews, fakeNewsApi, markupNews, newsPage, parishNews } from '@/screens/news/support/test-support';

describe('useNewsPage', () => {
  it('loads the first page in the order the server sends it', async () => {
    const api = fakeNewsApi();

    const { result } = await renderHook(() => useNewsPage(api));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.items).toEqual([parishNews, communityNews]);
    expect(api.list).toHaveBeenCalledWith({ page: 0, size: 20 });
    expect(result.current.hasMore).toBe(false);
  });

  it('is loading while the server answers', async () => {
    const api = fakeNewsApi({ list: jest.fn().mockReturnValue(new Promise(() => undefined)) });

    const { result } = await renderHook(() => useNewsPage(api));

    expect(result.current.status).toBe('loading');
    expect(result.current.items).toEqual([]);
  });

  it('is ready and empty when there is no news', async () => {
    const api = fakeNewsApi({ list: jest.fn().mockResolvedValue(newsPage([])) });

    const { result } = await renderHook(() => useNewsPage(api));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.items).toEqual([]);
    expect(result.current.hasMore).toBe(false);
  });

  it('reports an error when the server fails', async () => {
    const api = fakeNewsApi({ list: jest.fn().mockResolvedValue({ ok: false, status: 500 }) });

    const { result } = await renderHook(() => useNewsPage(api));

    await waitFor(() => expect(result.current.status).toBe('error'));
    expect(result.current.items).toEqual([]);
  });

  it('reports an error when the call is rejected', async () => {
    const api = fakeNewsApi({ list: jest.fn().mockRejectedValue(new Error('network down')) });

    const { result } = await renderHook(() => useNewsPage(api));

    await waitFor(() => expect(result.current.status).toBe('error'));
  });

  it('reloads after an error', async () => {
    const list = jest.fn().mockResolvedValueOnce({ ok: false, status: 500 }).mockResolvedValueOnce(newsPage([parishNews]));
    const api = fakeNewsApi({ list });
    const { result } = await renderHook(() => useNewsPage(api));
    await waitFor(() => expect(result.current.status).toBe('error'));

    await act(() => result.current.reload());

    expect(result.current.status).toBe('ready');
    expect(result.current.items).toEqual([parishNews]);
  });

  it('appends the next page when there is more news than loaded', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(newsPage([parishNews], 0, 2))
      .mockResolvedValueOnce(newsPage([communityNews], 1, 2));
    const api = fakeNewsApi({ list });
    const { result } = await renderHook(() => useNewsPage(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.hasMore).toBe(true);

    await act(() => result.current.loadMore());

    expect(list).toHaveBeenLastCalledWith({ page: 1, size: 20 });
    expect(result.current.items).toEqual([parishNews, communityNews]);
    expect(result.current.hasMore).toBe(false);
  });

  it('drops an item that the next page repeats because the list shifted', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(newsPage([parishNews, communityNews], 0, 3))
      .mockResolvedValueOnce(newsPage([communityNews, markupNews], 1, 3));
    const api = fakeNewsApi({ list });
    const { result } = await renderHook(() => useNewsPage(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    await act(() => result.current.loadMore());

    expect(result.current.items.map((item) => item.id)).toEqual([parishNews.id, communityNews.id, markupNews.id]);
  });

  it('is loading more while the next page is on its way', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const list = jest
      .fn()
      .mockResolvedValueOnce(newsPage([parishNews], 0, 2))
      .mockReturnValueOnce(new Promise((resolve) => (finish = resolve)));
    const api = fakeNewsApi({ list });
    const { result } = await renderHook(() => useNewsPage(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    let pending: Promise<unknown> = Promise.resolve();
    await act(async () => {
      pending = result.current.loadMore();
    });
    expect(result.current.loadingMore).toBe(true);

    await act(async () => {
      finish(newsPage([communityNews], 1, 2));
      await pending;
    });
    expect(result.current.loadingMore).toBe(false);
  });

  it('keeps the loaded news and reports the error when the next page fails', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(newsPage([parishNews], 0, 2))
      .mockResolvedValueOnce({ ok: false, status: 500 });
    const api = fakeNewsApi({ list });
    const { result } = await renderHook(() => useNewsPage(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    await act(() => result.current.loadMore());

    expect(result.current.loadMoreError).toBe(true);
    expect(result.current.status).toBe('ready');
    expect(result.current.items).toEqual([parishNews]);
    expect(result.current.hasMore).toBe(true);
  });

  it('clears the next page error on a successful retry', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(newsPage([parishNews], 0, 2))
      .mockRejectedValueOnce(new Error('network down'))
      .mockResolvedValueOnce(newsPage([communityNews], 1, 2));
    const api = fakeNewsApi({ list });
    const { result } = await renderHook(() => useNewsPage(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));
    await act(() => result.current.loadMore());
    expect(result.current.loadMoreError).toBe(true);

    await act(() => result.current.loadMore());

    expect(result.current.loadMoreError).toBe(false);
    expect(result.current.items).toEqual([parishNews, communityNews]);
  });
});
