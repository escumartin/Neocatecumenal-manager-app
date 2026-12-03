import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { EditNewsScreen } from '../edit-news';
import { fakeNewsApi, managedDetail } from '../support/test-support';
import { newsText } from '@/i18n/es/news';
import { renderAs } from '@/screens/bookings/support/test-support';

describe('edit news screen', () => {
  it('loads the news item into the form', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockResolvedValue({ ok: true, news: managedDetail }) });
    await renderAs('MODERATOR', <EditNewsScreen newsId={managedDetail.id} api={api} />);

    expect((await screen.findByLabelText(newsText.form.title)).props.value).toBe(managedDetail.title);
    expect(api.get).toHaveBeenCalledWith(managedDetail.id);
  });

  it('says the news item no longer exists', async () => {
    const api = fakeNewsApi({ get: jest.fn().mockResolvedValue({ ok: false, status: 404, code: 'NOT_FOUND' }) });
    await renderAs('MODERATOR', <EditNewsScreen newsId={managedDetail.id} api={api} />);

    expect(await screen.findByText(`⚠ ${newsText.detail.notFound}`)).toBeOnTheScreen();
  });

  it('offers a retry when the load fails', async () => {
    const get = jest
      .fn()
      .mockResolvedValueOnce({ ok: false, status: 500 })
      .mockResolvedValueOnce({ ok: true, news: managedDetail });
    await renderAs('MODERATOR', <EditNewsScreen newsId={managedDetail.id} api={fakeNewsApi({ get })} />);

    await fireEvent.press(await screen.findByRole('button', { name: newsText.detail.retry }));

    expect(await screen.findByLabelText(newsText.form.title)).toBeOnTheScreen();
  });

  it('keeps the form mounted and reports the saved item once the update succeeds', async () => {
    const saved = { ...managedDetail, title: 'Título nuevo', version: managedDetail.version + 1 };
    const api = fakeNewsApi({
      get: jest.fn().mockResolvedValue({ ok: true, news: managedDetail }),
      update: jest.fn().mockResolvedValue({ ok: true, news: saved }),
    });
    const onSaved = jest.fn();
    await renderAs('MODERATOR', <EditNewsScreen newsId={managedDetail.id} api={api} onSaved={onSaved} />);
    await fireEvent.changeText(await screen.findByLabelText(newsText.form.title), 'Título nuevo');

    await fireEvent.press(screen.getByRole('button', { name: newsText.form.save }));

    await waitFor(() => expect(onSaved).toHaveBeenCalledWith(saved));
    expect(screen.getByLabelText(newsText.form.title)).toBeOnTheScreen();
    expect(screen.queryByText(newsText.detail.loading)).not.toBeOnTheScreen();
  });

  it('warns that the item changed when someone else saved first', async () => {
    const api = fakeNewsApi({
      get: jest.fn().mockResolvedValue({ ok: true, news: managedDetail }),
      update: jest.fn().mockResolvedValue({ ok: false, status: 409, code: 'CONCURRENT_MODIFICATION' }),
    });
    const onSaved = jest.fn();
    await renderAs('MODERATOR', <EditNewsScreen newsId={managedDetail.id} api={api} onSaved={onSaved} />);
    await fireEvent.changeText(await screen.findByLabelText(newsText.form.title), 'Título nuevo');

    await fireEvent.press(screen.getByRole('button', { name: newsText.form.save }));

    expect(await screen.findByText(`⚠ ${newsText.form.changed}`)).toBeOnTheScreen();
    expect(onSaved).not.toHaveBeenCalled();
  });
});
