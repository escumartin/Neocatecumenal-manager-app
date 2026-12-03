import { act, renderHook, waitFor } from '@testing-library/react-native';
import { useDeleteNews } from '../use-delete-news';
import { useNews } from '../use-news';
import { useNewsPage } from '../use-news-page';
import { usePublishNews } from '../use-publish-news';
import { useUpdateNews } from '../use-update-news';
import { fakeNewsApi, parishDetail, parishNews } from '@/screens/news/support/test-support';

const input = { title: 'Misa', body: 'Texto' };

describe('usePublishNews', () => {
  it('publishes the news item and returns the answer', async () => {
    const api = fakeNewsApi();
    const { result } = await renderHook(() => usePublishNews(api));

    let outcome;
    await act(async () => {
      outcome = await result.current.publish(input);
    });

    expect(api.publish).toHaveBeenCalledWith(input);
    expect(outcome).toEqual({ ok: true, news: { ...parishDetail, canManage: true } });
    expect(result.current.submitting).toBe(false);
  });

  it('is submitting while the server answers and ignores a second call', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const api = fakeNewsApi({ publish: jest.fn().mockReturnValue(new Promise((resolve) => (finish = resolve))) });
    const { result } = await renderHook(() => usePublishNews(api));

    let first: Promise<unknown> = Promise.resolve();
    let second: unknown;
    await act(async () => {
      first = result.current.publish(input);
      second = await result.current.publish(input);
    });

    expect(result.current.submitting).toBe(true);
    expect(second).toBeNull();
    expect(api.publish).toHaveBeenCalledTimes(1);

    await act(async () => {
      finish({ ok: false, status: 500 });
      await first;
    });
    expect(result.current.submitting).toBe(false);
  });

  it('refreshes the list after publishing', async () => {
    const api = fakeNewsApi();
    const { result } = await renderHook(() => ({ page: useNewsPage(api), publish: usePublishNews(api) }));
    await waitFor(() => expect(result.current.page.status).toBe('ready'));

    await act(async () => {
      await result.current.publish.publish(input);
    });

    await waitFor(() => expect(api.list).toHaveBeenCalledTimes(2));
  });

  it('does not refresh the list when publishing fails', async () => {
    const api = fakeNewsApi({ publish: jest.fn().mockResolvedValue({ ok: false, status: 422 }) });
    const { result } = await renderHook(() => ({ page: useNewsPage(api), publish: usePublishNews(api) }));
    await waitFor(() => expect(result.current.page.status).toBe('ready'));

    await act(async () => {
      await result.current.publish.publish(input);
    });

    expect(api.list).toHaveBeenCalledTimes(1);
  });
});

describe('useUpdateNews', () => {
  it('updates the news item with the version', async () => {
    const api = fakeNewsApi();
    const { result } = await renderHook(() => useUpdateNews(api));

    let outcome;
    await act(async () => {
      outcome = await result.current.update(parishDetail.id, { version: 0, ...input });
    });

    expect(api.update).toHaveBeenCalledWith(parishDetail.id, { version: 0, ...input });
    expect(outcome).toMatchObject({ ok: true });
    expect(result.current.submitting).toBe(false);
  });

  it('returns the failure of the server', async () => {
    const failure = { ok: false as const, status: 409, code: 'CONCURRENT_MODIFICATION' };
    const api = fakeNewsApi({ update: jest.fn().mockResolvedValue(failure) });
    const { result } = await renderHook(() => useUpdateNews(api));

    let outcome;
    await act(async () => {
      outcome = await result.current.update(parishDetail.id, { version: 0, ...input });
    });

    expect(outcome).toEqual(failure);
  });

  it('reloads the open news item after an edit', async () => {
    const api = fakeNewsApi();
    const { result } = await renderHook(() => ({
      detail: useNews(parishDetail.id, api),
      update: useUpdateNews(api),
    }));
    await waitFor(() => expect(result.current.detail.status).toBe('ready'));

    await act(async () => {
      await result.current.update.update(parishDetail.id, { version: 0, ...input });
    });

    await waitFor(() => expect(api.get).toHaveBeenCalledTimes(2));
  });
});

describe('useDeleteNews', () => {
  it('deletes the news item', async () => {
    const api = fakeNewsApi();
    const { result } = await renderHook(() => useDeleteNews(api));

    let outcome;
    await act(async () => {
      outcome = await result.current.remove(parishNews.id);
    });

    expect(api.remove).toHaveBeenCalledWith(parishNews.id);
    expect(outcome).toEqual({ ok: true });
    expect(result.current.deleting).toBe(false);
  });

  it('is deleting while the server answers', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const api = fakeNewsApi({ remove: jest.fn().mockReturnValue(new Promise((resolve) => (finish = resolve))) });
    const { result } = await renderHook(() => useDeleteNews(api));

    let pending: Promise<unknown> = Promise.resolve();
    await act(async () => {
      pending = result.current.remove(parishNews.id);
    });
    expect(result.current.deleting).toBe(true);

    await act(async () => {
      finish({ ok: true });
      await pending;
    });
    expect(result.current.deleting).toBe(false);
  });

  it('refreshes the list after deleting', async () => {
    const api = fakeNewsApi();
    const { result } = await renderHook(() => ({ page: useNewsPage(api), remove: useDeleteNews(api) }));
    await waitFor(() => expect(result.current.page.status).toBe('ready'));

    await act(async () => {
      await result.current.remove.remove(parishNews.id);
    });

    await waitFor(() => expect(api.list).toHaveBeenCalledTimes(2));
  });

  it('refreshes the list when the news item no longer exists', async () => {
    const api = fakeNewsApi({ remove: jest.fn().mockResolvedValue({ ok: false, status: 404, code: 'NOT_FOUND' }) });
    const { result } = await renderHook(() => ({ page: useNewsPage(api), remove: useDeleteNews(api) }));
    await waitFor(() => expect(result.current.page.status).toBe('ready'));

    let outcome;
    await act(async () => {
      outcome = await result.current.remove.remove(parishNews.id);
    });

    expect(outcome).toEqual({ ok: false, status: 404, code: 'NOT_FOUND' });
    await waitFor(() => expect(api.list).toHaveBeenCalledTimes(2));
  });

  it('does not refresh the list when the server refuses', async () => {
    const api = fakeNewsApi({ remove: jest.fn().mockResolvedValue({ ok: false, status: 403, code: 'FORBIDDEN' }) });
    const { result } = await renderHook(() => ({ page: useNewsPage(api), remove: useDeleteNews(api) }));
    await waitFor(() => expect(result.current.page.status).toBe('ready'));

    await act(async () => {
      await result.current.remove.remove(parishNews.id);
    });

    expect(api.list).toHaveBeenCalledTimes(1);
  });
});
