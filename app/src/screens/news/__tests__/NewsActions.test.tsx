import { fireEvent, render, screen } from '@testing-library/react-native';
import { NewsDetailsScreen } from '../news-details';
import { NewsTabScreen } from '../news-tab';
import { fakeNewsApi, managedDetail, parishDetail } from '../support/test-support';
import { newsText } from '@/i18n/es/news';
import { fakeCommunitiesApi, renderAs } from '@/screens/bookings/support/test-support';
import { minHeightOf } from '@/screens/bookings/support/layout-checks';

function tab(api = fakeNewsApi(), props: Record<string, unknown> = {}) {
  return <NewsTabScreen api={api} communitiesApi={fakeCommunitiesApi()} {...props} />;
}

function detail(news = managedDetail, overrides: Parameters<typeof fakeNewsApi>[0] = {}, props: Record<string, unknown> = {}) {
  const api = fakeNewsApi({ get: jest.fn().mockResolvedValue({ ok: true, news }), ...overrides });
  const handlers = { onEdit: jest.fn(), onDeleted: jest.fn() };
  return { api, ...handlers, element: <NewsDetailsScreen newsId={news.id} api={api} {...handlers} {...props} /> };
}

describe('news list actions', () => {
  it.each(['MODERATOR', 'ADMINISTRATOR'] as const)('offers %s a button to publish a news item', async (role) => {
    const onCreate = jest.fn();
    await renderAs(role, tab(fakeNewsApi(), { onCreate }));

    await fireEvent.press(await screen.findByRole('button', { name: newsText.list.create }));

    expect(onCreate).toHaveBeenCalled();
    expect(minHeightOf(screen.getByRole('button', { name: newsText.list.create }))).toBeGreaterThanOrEqual(48);
  });

  it('offers a registered user no way to publish', async () => {
    await renderAs('REGISTERED', tab());
    await screen.findByText(newsText.author.parish);

    expect(screen.queryByRole('button', { name: newsText.list.create })).not.toBeOnTheScreen();
  });
});

describe('news detail actions', () => {
  it('offers edit and delete when the caller can manage the item', async () => {
    const { element, onEdit } = detail();
    await render(element);

    await fireEvent.press(await screen.findByRole('button', { name: newsText.detail.edit }));

    expect(screen.getByRole('button', { name: newsText.detail.delete })).toBeOnTheScreen();
    expect(onEdit).toHaveBeenCalledWith(managedDetail.id);
    for (const label of [newsText.detail.edit, newsText.detail.delete]) {
      expect(minHeightOf(screen.getByRole('button', { name: label }))).toBeGreaterThanOrEqual(48);
    }
  });

  it('offers neither when the caller cannot manage the item', async () => {
    await render(detail(parishDetail).element);
    await screen.findByText(parishDetail.title);

    expect(screen.queryByRole('button', { name: newsText.detail.edit })).not.toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: newsText.detail.delete })).not.toBeOnTheScreen();
  });

  it('asks for confirmation naming the item before deleting', async () => {
    const { element, api } = detail();
    await renderAs('MODERATOR', element);

    await fireEvent.press(await screen.findByRole('button', { name: newsText.detail.delete }));

    expect(await screen.findByText(newsText.delete.title(managedDetail.title))).toBeOnTheScreen();
    expect(screen.getByText(newsText.delete.warning)).toBeOnTheScreen();
    expect(api.remove).not.toHaveBeenCalled();
  });

  it('keeps the item when the confirmation is declined', async () => {
    const { element, api, onDeleted } = detail();
    await renderAs('MODERATOR', element);
    await fireEvent.press(await screen.findByRole('button', { name: newsText.detail.delete }));

    await fireEvent.press(await screen.findByRole('button', { name: newsText.delete.keep }));

    expect(api.remove).not.toHaveBeenCalled();
    expect(onDeleted).not.toHaveBeenCalled();
    expect(screen.queryByText(newsText.delete.warning)).not.toBeOnTheScreen();
  });

  it('deletes the item for good once confirmed and reports it', async () => {
    const { element, api, onDeleted } = detail();
    await renderAs('MODERATOR', element);
    await fireEvent.press(await screen.findByRole('button', { name: newsText.detail.delete }));

    await fireEvent.press(await screen.findByRole('button', { name: newsText.delete.confirm }));

    expect(api.remove).toHaveBeenCalledWith(managedDetail.id);
    expect(onDeleted).toHaveBeenCalled();
  });

  it('shows the problem and keeps the dialog when the server refuses', async () => {
    const { element, onDeleted } = detail(managedDetail, {
      remove: jest.fn().mockResolvedValue({ ok: false, status: 403, code: 'FORBIDDEN' }),
    });
    await renderAs('MODERATOR', element);
    await fireEvent.press(await screen.findByRole('button', { name: newsText.detail.delete }));

    await fireEvent.press(await screen.findByRole('button', { name: newsText.delete.confirm }));

    expect(await screen.findByText(`⚠ ${newsText.errors.FORBIDDEN}`)).toBeOnTheScreen();
    expect(onDeleted).not.toHaveBeenCalled();
  });

  it('says the item no longer exists when it was already deleted', async () => {
    const { element, onDeleted } = detail(managedDetail, {
      remove: jest.fn().mockResolvedValue({ ok: false, status: 404, code: 'NOT_FOUND' }),
    });
    await renderAs('MODERATOR', element);
    await fireEvent.press(await screen.findByRole('button', { name: newsText.detail.delete }));

    await fireEvent.press(await screen.findByRole('button', { name: newsText.delete.confirm }));

    expect(await screen.findByText(`⚠ ${newsText.detail.notFound}`)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: newsText.delete.confirm })).not.toBeOnTheScreen();
    expect(onDeleted).not.toHaveBeenCalled();
  });

  it('does not say the item no longer exists while its own deletion reloads it', async () => {
    const get = jest
      .fn()
      .mockResolvedValueOnce({ ok: true, news: managedDetail })
      .mockResolvedValue({ ok: false, status: 404, code: 'NOT_FOUND' });
    const { element, onDeleted } = detail(managedDetail, { get });
    let shownNotFound = true;
    onDeleted.mockImplementation(() => {
      shownNotFound = screen.queryByText(`⚠ ${newsText.detail.notFound}`) !== null;
    });
    await renderAs('MODERATOR', element);
    await fireEvent.press(await screen.findByRole('button', { name: newsText.detail.delete }));

    await fireEvent.press(await screen.findByRole('button', { name: newsText.delete.confirm }));

    expect(onDeleted).toHaveBeenCalled();
    expect(shownNotFound).toBe(false);
  });
});
