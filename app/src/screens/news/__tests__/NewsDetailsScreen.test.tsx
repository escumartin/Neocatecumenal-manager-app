import { fireEvent, render, screen } from '@testing-library/react-native';
import { NewsDetailsScreen } from '../news-details';
import { editedDetail, fakeNewsApi, markupDetail, parishDetail } from '../support/test-support';
import { newsText } from '@/i18n/es/news';
import { formatNewsMoment } from '@/lib/news/format-date';
import { fontSizeOf } from '@/screens/bookings/support/layout-checks';

describe('news details screen', () => {
  it('shows the title, the author, the date and the whole body', async () => {
    await render(<NewsDetailsScreen newsId={parishDetail.id} api={fakeNewsApi()} />);

    expect(await screen.findByText(parishDetail.title)).toBeOnTheScreen();
    expect(screen.getByText(newsText.author.parish)).toBeOnTheScreen();
    expect(screen.getByText(formatNewsMoment(parishDetail.publishedAt))).toBeOnTheScreen();
    expect(screen.getByText(parishDetail.body)).toBeOnTheScreen();
  });

  it('does not say edited for an item that was never edited', async () => {
    await render(<NewsDetailsScreen newsId={parishDetail.id} api={fakeNewsApi()} />);
    await screen.findByText(parishDetail.title);

    expect(screen.queryByText(/Editada/)).not.toBeOnTheScreen();
  });

  it('shows edited with the date and time of the last edition', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockResolvedValue({ ok: true, news: editedDetail }) });
    await render(<NewsDetailsScreen newsId={editedDetail.id} api={api} />);

    expect(await screen.findByText(newsText.detail.edited(formatNewsMoment(editedDetail.editedAt!)))).toBeOnTheScreen();
    expect(screen.getByText(newsText.author.communityNumber(3))).toBeOnTheScreen();
  });

  it('says the item no longer exists when the server answers not found', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockResolvedValue({ ok: false, status: 404, code: 'NOT_FOUND' }) });
    await render(<NewsDetailsScreen newsId={parishDetail.id} api={api} />);

    expect(await screen.findByText(`⚠ ${newsText.detail.notFound}`)).toBeOnTheScreen();
  });

  it('shows a loading state while the server answers', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockReturnValue(new Promise(() => undefined)) });
    await render(<NewsDetailsScreen newsId={parishDetail.id} api={api} />);

    expect(await screen.findByText(newsText.detail.loading)).toBeOnTheScreen();
  });

  it('offers a retry after a load error', async () => {
    const get = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, news: parishDetail });
    await render(<NewsDetailsScreen newsId={parishDetail.id} api={fakeNewsApi({ get })} />);

    expect(await screen.findByText(`⚠ ${newsText.detail.loadError}`)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: newsText.detail.retry }));

    expect(await screen.findByText(parishDetail.title)).toBeOnTheScreen();
  });

  it('shows markup and links literally', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockResolvedValue({ ok: true, news: markupDetail }) });
    await render(<NewsDetailsScreen newsId={markupDetail.id} api={api} />);

    expect(await screen.findByText('<script>alert(1)</script>')).toBeOnTheScreen();
    expect(screen.getByText(markupDetail.body)).toBeOnTheScreen();
    expect(screen.queryByRole('link')).not.toBeOnTheScreen();
  });

  it('keeps every text at 18 points or more', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockResolvedValue({ ok: true, news: editedDetail }) });
    await render(<NewsDetailsScreen newsId={editedDetail.id} api={api} />);
    await screen.findByText(editedDetail.title);

    for (const text of screen.getAllByText(/\S/)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});
