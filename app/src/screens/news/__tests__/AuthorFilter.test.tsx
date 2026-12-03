import { fireEvent, screen } from '@testing-library/react-native';
import { NewsTabScreen } from '../news-tab';
import { fakeNewsApi } from '../support/test-support';
import { communitiesText } from '@/i18n/es/communities';
import { newsText } from '@/i18n/es/news';
import { communities, fakeCommunitiesApi, renderAs } from '@/screens/bookings/support/test-support';

function tab(api = fakeNewsApi()) {
  return <NewsTabScreen api={api} communitiesApi={fakeCommunitiesApi()} />;
}

describe('news author filter', () => {
  it('offers an administrator all, the parish and every community, with all selected', async () => {
    await renderAs('ADMINISTRATOR', tab());

    expect(await screen.findByRole('radio', { name: newsText.filter.all })).toBeChecked();
    expect(screen.getByRole('radio', { name: newsText.author.parish })).not.toBeChecked();
    for (const community of communities) {
      expect(await screen.findByRole('radio', { name: communitiesText.option(community.number) })).toBeOnTheScreen();
    }
  });

  it.each(['MODERATOR', 'REGISTERED'] as const)('does not offer %s any filter', async (role) => {
    await renderAs(role, tab());
    await screen.findByText(newsText.author.parish);

    expect(screen.queryByRole('radio', { name: newsText.filter.all })).not.toBeOnTheScreen();
    expect(screen.queryByRole('radiogroup', { name: newsText.filter.title })).not.toBeOnTheScreen();
  });

  it('asks only for the news of the parish', async () => {
    const api = fakeNewsApi();
    await renderAs('ADMINISTRATOR', tab(api));

    await fireEvent.press(await screen.findByRole('radio', { name: newsText.author.parish }));

    await screen.findByRole('radio', { name: newsText.author.parish, checked: true });
    expect(api.list).toHaveBeenLastCalledWith({ page: 0, size: 20, authorKind: 'PARISH' });
  });

  it('asks only for the news of a community', async () => {
    const api = fakeNewsApi();
    await renderAs('ADMINISTRATOR', tab(api));

    await fireEvent.press(await screen.findByRole('radio', { name: communitiesText.option(communities[1].number) }));

    await screen.findByRole('radio', { name: communitiesText.option(communities[1].number), checked: true });
    expect(api.list).toHaveBeenLastCalledWith({
      page: 0,
      size: 20,
      authorKind: 'COMMUNITY',
      authorCommunityId: communities[1].id,
    });
  });

  it('goes back to every author', async () => {
    const api = fakeNewsApi();
    await renderAs('ADMINISTRATOR', tab(api));
    await fireEvent.press(await screen.findByRole('radio', { name: newsText.author.parish }));
    await screen.findByRole('radio', { name: newsText.author.parish, checked: true });

    await fireEvent.press(screen.getByRole('radio', { name: newsText.filter.all }));

    await screen.findByRole('radio', { name: newsText.filter.all, checked: true });
    expect(api.list).toHaveBeenLastCalledWith({ page: 0, size: 20 });
  });
});
