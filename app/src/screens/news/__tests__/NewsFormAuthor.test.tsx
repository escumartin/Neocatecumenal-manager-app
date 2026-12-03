import { fireEvent, screen } from '@testing-library/react-native';
import { NewsFormScreen } from '../news-form';
import { fakeNewsApi, managedDetail } from '../support/test-support';
import { communitiesText } from '@/i18n/es/communities';
import { newsText } from '@/i18n/es/news';
import { communities, fakeCommunitiesApi, renderAs } from '@/screens/bookings/support/test-support';

function formWith(api = fakeNewsApi(), props: Record<string, unknown> = {}) {
  return <NewsFormScreen api={api} communitiesApi={fakeCommunitiesApi()} {...props} />;
}

async function fill() {
  await fireEvent.changeText(await screen.findByLabelText(newsText.form.title), 'Misa');
  await fireEvent.changeText(screen.getByLabelText(newsText.form.body), 'Texto');
}

describe('news form: choosing the author', () => {
  it('offers an administrator the parish and every community, with the parish selected', async () => {
    await renderAs('ADMINISTRATOR', formWith());

    expect(await screen.findByRole('radio', { name: newsText.author.parish })).toBeChecked();
    for (const community of communities) {
      expect(await screen.findByRole('radio', { name: communitiesText.option(community.number) })).not.toBeChecked();
    }
  });

  it('does not offer a moderator any author', async () => {
    await renderAs('MODERATOR', formWith());
    await screen.findByLabelText(newsText.form.title);

    expect(screen.queryByRole('radiogroup', { name: newsText.form.author })).not.toBeOnTheScreen();
    expect(screen.queryByRole('radio', { name: newsText.author.parish })).not.toBeOnTheScreen();
  });

  it('publishes as the parish by default for an administrator', async () => {
    const api = fakeNewsApi();
    await renderAs('ADMINISTRATOR', formWith(api));
    await fill();

    await fireEvent.press(screen.getByRole('button', { name: newsText.form.submit }));

    expect(api.publish).toHaveBeenCalledWith({ title: 'Misa', body: 'Texto', authorKind: 'PARISH' });
  });

  it('publishes as the chosen community', async () => {
    const api = fakeNewsApi();
    await renderAs('ADMINISTRATOR', formWith(api));
    await fill();

    await fireEvent.press(await screen.findByRole('radio', { name: communitiesText.option(communities[1].number) }));
    await fireEvent.press(screen.getByRole('button', { name: newsText.form.submit }));

    expect(api.publish).toHaveBeenCalledWith({
      title: 'Misa',
      body: 'Texto',
      authorKind: 'COMMUNITY',
      communityId: communities[1].id,
    });
  });

  it('shows the answer of the server about the author under the choice', async () => {
    const publish = jest.fn().mockResolvedValue({ ok: false, status: 422, code: 'COMMUNITY_DEACTIVATED' });
    await renderAs('ADMINISTRATOR', formWith(fakeNewsApi({ publish })));
    await fill();

    await fireEvent.press(screen.getByRole('button', { name: newsText.form.submit }));

    expect(await screen.findByText(`⚠ ${newsText.form.fieldErrors.COMMUNITY_DEACTIVATED}`)).toBeOnTheScreen();
  });

  it('lets a moderator publish without sending any author', async () => {
    const api = fakeNewsApi();
    await renderAs('MODERATOR', formWith(api));
    await fill();

    await fireEvent.press(screen.getByRole('button', { name: newsText.form.submit }));

    expect(api.publish).toHaveBeenCalledWith({ title: 'Misa', body: 'Texto' });
  });

  it('does not let an administrator change the author when editing', async () => {
    const api = fakeNewsApi();
    await renderAs('ADMINISTRATOR', formWith(api, { news: managedDetail }));
    await screen.findByLabelText(newsText.form.title);

    expect(screen.queryByRole('radiogroup', { name: newsText.form.author })).not.toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('button', { name: newsText.form.save }));

    expect(api.update).toHaveBeenCalledWith(managedDetail.id, {
      version: managedDetail.version,
      title: managedDetail.title,
      body: managedDetail.body,
    });
  });
});
