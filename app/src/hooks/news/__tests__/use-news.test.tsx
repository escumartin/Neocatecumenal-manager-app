import { act, renderHook, waitFor } from '@testing-library/react-native';
import { useNews } from '../use-news';
import { fakeNewsApi, parishDetail } from '@/screens/news/support/test-support';

describe('useNews', () => {
  it('loads the news item', async () => {
    const api = fakeNewsApi();

    const { result } = await renderHook(() => useNews(parishDetail.id, api));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.news).toEqual(parishDetail);
    expect(api.get).toHaveBeenCalledWith(parishDetail.id);
  });

  it('is loading while the server answers', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockReturnValue(new Promise(() => undefined)) });

    const { result } = await renderHook(() => useNews(parishDetail.id, api));

    expect(result.current.status).toBe('loading');
    expect(result.current.news).toBeNull();
  });

  it('reports a deleted or expired item as not found', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockResolvedValue({ ok: false, status: 404, code: 'NOT_FOUND' }) });

    const { result } = await renderHook(() => useNews(parishDetail.id, api));

    await waitFor(() => expect(result.current.status).toBe('notFound'));
    expect(result.current.news).toBeNull();
  });

  it('reports any other failure as an error', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockResolvedValue({ ok: false, status: 500 }) });

    const { result } = await renderHook(() => useNews(parishDetail.id, api));

    await waitFor(() => expect(result.current.status).toBe('error'));
  });

  it('reports an error when the request is rejected', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockRejectedValue(new Error('network down')) });

    const { result } = await renderHook(() => useNews(parishDetail.id, api));

    await waitFor(() => expect(result.current.status).toBe('error'));
    expect(result.current.news).toBeNull();
  });

  it('reloads the item after an error', async () => {
    const get = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, news: parishDetail });
    const api = fakeNewsApi({ get });
    const { result } = await renderHook(() => useNews(parishDetail.id, api));
    await waitFor(() => expect(result.current.status).toBe('error'));

    await act(() => result.current.reload());

    expect(result.current.status).toBe('ready');
    expect(result.current.news).toEqual(parishDetail);
  });

  it('reports not found when a reload finds the item gone', async () => {
    const get = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, news: parishDetail })
      .mockResolvedValueOnce({ ok: false, status: 404, code: 'NOT_FOUND' });
    const api = fakeNewsApi({ get });
    const { result } = await renderHook(() => useNews(parishDetail.id, api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    await act(() => result.current.reload());

    expect(result.current.status).toBe('notFound');
    expect(result.current.news).toBeNull();
  });
});
