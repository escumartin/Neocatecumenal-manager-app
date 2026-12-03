import { fireEvent, render, screen } from '@testing-library/react-native';
import { Text } from 'react-native';
import { NewsListScreen } from '../news-list';
import { communityNews, fakeNewsApi, markupNews, newsPage, parishNews } from '../support/test-support';
import { newsText } from '@/i18n/es/news';
import { formatNewsMoment } from '@/lib/news/format-date';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';

describe('news list screen', () => {
  it('lists the news in the order the server sends them', async () => {
    await render(<NewsListScreen api={fakeNewsApi()} onOpen={jest.fn()} />);

    await screen.findByText(parishNews.title);
    const rows = screen.getAllByTestId('list-row');

    expect(rows).toHaveLength(2);
    expect(rows[0].props.accessibilityLabel).toContain(parishNews.title);
    expect(rows[1].props.accessibilityLabel).toContain(communityNews.title);
  });

  it('shows the title, the date, the author and the excerpt of each item', async () => {
    await render(<NewsListScreen api={fakeNewsApi()} />);

    expect(await screen.findByText(parishNews.title)).toBeOnTheScreen();
    expect(screen.getByText(formatNewsMoment(parishNews.publishedAt))).toBeOnTheScreen();
    expect(screen.getByText(newsText.author.parish)).toBeOnTheScreen();
    expect(screen.getByText(newsText.author.communityNumber(3))).toBeOnTheScreen();
    expect(screen.getByText(communityNews.excerpt)).toBeOnTheScreen();
  });

  it('says clearly that there is no news', async () => {
    const api = fakeNewsApi({ list: jest.fn().mockResolvedValue(newsPage([])) });
    await render(<NewsListScreen api={api} />);

    expect(await screen.findByText(newsText.list.empty)).toBeOnTheScreen();
  });

  it('shows a loading state while the server answers', async () => {
    const api = fakeNewsApi({ list: jest.fn().mockReturnValue(new Promise(() => undefined)) });
    await render(<NewsListScreen api={api} />);

    expect(await screen.findByText(newsText.list.loading)).toBeOnTheScreen();
  });

  it('offers a retry after a load error', async () => {
    const list = jest.fn().mockResolvedValueOnce({ ok: false, status: 500 }).mockResolvedValueOnce(newsPage([parishNews]));
    await render(<NewsListScreen api={fakeNewsApi({ list })} />);

    expect(await screen.findByText(`⚠ ${newsText.list.loadError}`)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: newsText.list.retry }));

    expect(await screen.findByText(parishNews.title)).toBeOnTheScreen();
  });

  it('opens the item that is pressed', async () => {
    const onOpen = jest.fn();
    await render(<NewsListScreen api={fakeNewsApi()} onOpen={onOpen} />);

    await fireEvent.press(await screen.findByText(communityNews.title));

    expect(onOpen).toHaveBeenCalledWith(communityNews.id);
  });

  it('does not announce the rows as buttons when nothing can be opened', async () => {
    await render(<NewsListScreen api={fakeNewsApi()} />);
    await screen.findByText(parishNews.title);

    expect(screen.queryAllByRole('button', { name: new RegExp(parishNews.title) })).toHaveLength(0);
  });

  it('loads the next page with a button when there is more news', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(newsPage([parishNews], 0, 2))
      .mockResolvedValueOnce(newsPage([communityNews], 1, 2));
    await render(<NewsListScreen api={fakeNewsApi({ list })} />);
    await screen.findByText(parishNews.title);

    await fireEvent.press(screen.getByRole('button', { name: newsText.list.loadMore }));

    expect(await screen.findByText(communityNews.title)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: newsText.list.loadMore })).not.toBeOnTheScreen();
  });

  it('shows a loading state in the footer while the next page is on its way', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(newsPage([parishNews], 0, 2))
      .mockReturnValueOnce(new Promise(() => undefined));
    await render(<NewsListScreen api={fakeNewsApi({ list })} />);
    await screen.findByText(parishNews.title);

    await fireEvent.press(screen.getByRole('button', { name: newsText.list.loadMore }));

    expect(await screen.findByText(newsText.list.loadingMore)).toBeOnTheScreen();
    expect(screen.getByText(parishNews.title)).toBeOnTheScreen();
  });

  it('shows an error in the footer with a retry when the next page fails and keeps the news', async () => {
    const list = jest
      .fn()
      .mockResolvedValueOnce(newsPage([parishNews], 0, 2))
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce(newsPage([communityNews], 1, 2));
    await render(<NewsListScreen api={fakeNewsApi({ list })} />);
    await screen.findByText(parishNews.title);
    await fireEvent.press(screen.getByRole('button', { name: newsText.list.loadMore }));

    expect(await screen.findByText(`⚠ ${newsText.list.loadMoreError}`)).toBeOnTheScreen();
    expect(screen.getByText(parishNews.title)).toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('button', { name: newsText.list.retry }));

    expect(await screen.findByText(communityNews.title)).toBeOnTheScreen();
  });

  it('shows a given header above the list', async () => {
    await render(<NewsListScreen api={fakeNewsApi()} header={<Text>cabecera</Text>} />);

    expect(await screen.findByText('cabecera')).toBeOnTheScreen();
  });

  it('shows markup characters literally', async () => {
    const api = fakeNewsApi({ list: jest.fn().mockResolvedValue(newsPage([markupNews])) });
    await render(<NewsListScreen api={api} />);

    expect(await screen.findByText('<script>alert(1)</script>')).toBeOnTheScreen();
    expect(screen.getByText('**negrita** [x](javascript:alert(1)) https://example.test/ruta')).toBeOnTheScreen();
  });

  it('keeps every text at 18 points or more and every target at 48 points or more', async () => {
    const list = jest.fn().mockResolvedValue(newsPage([parishNews, communityNews], 0, 3));
    await render(<NewsListScreen api={fakeNewsApi({ list })} onOpen={jest.fn()} />);
    await screen.findByText(parishNews.title);

    for (const text of screen.getAllByText(/\S/)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
    for (const target of [...screen.getAllByTestId('list-row'), screen.getByRole('button', { name: newsText.list.loadMore })]) {
      expect(minHeightOf(target)).toBeGreaterThanOrEqual(48);
    }
  });
});
