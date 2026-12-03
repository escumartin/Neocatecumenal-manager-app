import { fireEvent, render, screen } from '@testing-library/react-native';
import { PublicHomeScreen } from '../public-home';
import { communityNews, fakeNewsApi, newsPage, parishNews } from '../support/test-support';
import { newsText } from '@/i18n/es/news';
import { minHeightOf } from '@/screens/bookings/support/layout-checks';

describe('public home screen', () => {
  it('lists the news without any session', async () => {
    await render(<PublicHomeScreen api={fakeNewsApi()} />);

    expect(await screen.findByText(parishNews.title)).toBeOnTheScreen();
    expect(screen.getByText(communityNews.title)).toBeOnTheScreen();
  });

  it('offers the log in button above the news', async () => {
    const onLogIn = jest.fn();
    await render(<PublicHomeScreen api={fakeNewsApi()} onLogIn={onLogIn} />);
    await screen.findByText(parishNews.title);

    await fireEvent.press(screen.getByRole('button', { name: newsText.publicHome.logIn }));

    expect(onLogIn).toHaveBeenCalledTimes(1);
  });

  it('keeps the log in button when there is no news', async () => {
    const api = fakeNewsApi({ list: jest.fn().mockResolvedValue(newsPage([])) });
    await render(<PublicHomeScreen api={api} />);

    expect(await screen.findByText(newsText.list.empty)).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: newsText.publicHome.logIn })).toBeOnTheScreen();
  });

  it('keeps the log in button when the news cannot be loaded and offers a retry', async () => {
    const api = fakeNewsApi({ list: jest.fn().mockResolvedValue({ ok: false, status: 500 }) });
    await render(<PublicHomeScreen api={api} />);

    expect(await screen.findByText(`⚠ ${newsText.list.loadError}`)).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: newsText.publicHome.logIn })).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: newsText.list.retry })).toBeOnTheScreen();
  });

  it('opens the item that is pressed', async () => {
    const onOpen = jest.fn();
    await render(<PublicHomeScreen api={fakeNewsApi()} onOpen={onOpen} />);

    await fireEvent.press(await screen.findByText(parishNews.title));

    expect(onOpen).toHaveBeenCalledWith(parishNews.id);
  });

  it('makes the log in button 48 points tall', async () => {
    await render(<PublicHomeScreen api={fakeNewsApi()} />);

    expect(minHeightOf(screen.getByRole('button', { name: newsText.publicHome.logIn }))).toBeGreaterThanOrEqual(48);
  });
});
