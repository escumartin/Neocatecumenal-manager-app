import { fireEvent, render, screen } from '@testing-library/react-native';
import { SessionProvider, type SessionApi } from '@/hooks/session/use-session';
import { NewsFormScreen } from '../news-form';
import { fakeNewsApi, managedDetail, parishDetail } from '../support/test-support';
import { newsText } from '@/i18n/es/news';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';
import { fakeCommunitiesApi, renderAs } from '@/screens/bookings/support/test-support';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';

jest.mock('@/lib/haptics', () => ({ hapticSuccess: jest.fn(), hapticFailure: jest.fn() }));

afterEach(() => {
  jest.clearAllMocks();
});

function formWith(api = fakeNewsApi(), props: Record<string, unknown> = {}) {
  const onSaved = jest.fn();
  return {
    api,
    onSaved,
    element: <NewsFormScreen api={api} communitiesApi={fakeCommunitiesApi()} onSaved={onSaved} {...props} />,
  };
}

async function fill(title: string, body: string) {
  await fireEvent.changeText(await screen.findByLabelText(newsText.form.title), title);
  await fireEvent.changeText(screen.getByLabelText(newsText.form.body), body);
}

async function submit(label: string = newsText.form.submit) {
  await fireEvent.press(screen.getByRole('button', { name: label }));
}

describe('news form screen: publishing', () => {
  it('asks for a title and a body and warns not to include personal data', async () => {
    await renderAs('MODERATOR', formWith().element);

    expect(await screen.findByRole('heading', { name: newsText.form.createTitle })).toBeOnTheScreen();
    expect(screen.getByLabelText(newsText.form.title)).toBeOnTheScreen();
    expect(screen.getByLabelText(newsText.form.body)).toBeOnTheScreen();
    expect(screen.getAllByText(newsText.form.privacyWarning).length).toBeGreaterThan(0);
  });

  it('shows its own loading message while the session is resolved', async () => {
    const sessionApi = {
      logIn: jest.fn(),
      logOut: jest.fn(),
      getMe: jest.fn().mockReturnValue(new Promise(() => undefined)),
    } as unknown as SessionApi;
    const store = { read: jest.fn().mockResolvedValue(null), save: jest.fn(), clear: jest.fn() };

    await render(<SessionProvider api={sessionApi} store={store}>{formWith().element}</SessionProvider>);

    expect(await screen.findByText(newsText.form.loading)).toBeOnTheScreen();
    expect(screen.queryByLabelText(newsText.form.title)).not.toBeOnTheScreen();
  });

  it('refuses a registered user without calling the server', async () => {
    const { element, api } = formWith();
    await renderAs('REGISTERED', element);

    expect(await screen.findByText(`⚠ ${newsText.form.forbidden}`)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: newsText.form.submit })).not.toBeOnTheScreen();
    expect(api.publish).not.toHaveBeenCalled();
  });

  it('sends the trimmed texts of a moderator and reports the saved item', async () => {
    const { element, api, onSaved } = formWith();
    await renderAs('MODERATOR', element);

    await fill('  Misa de fin de curso ', ' El sábado a las 20:00 ');
    await submit();

    expect(api.publish).toHaveBeenCalledWith({ title: 'Misa de fin de curso', body: 'El sábado a las 20:00' });
    expect(onSaved).toHaveBeenCalledWith({ ...parishDetail, canManage: true });
    expect(hapticSuccess).toHaveBeenCalled();
  });

  it('shows an error under the title and does not send when it is empty', async () => {
    const { element, api, onSaved } = formWith();
    await renderAs('MODERATOR', element);

    await fill('   ', 'Texto');
    await submit();

    expect(await screen.findByText(`⚠ ${newsText.form.fieldErrors.TITLE_REQUIRED}`)).toBeOnTheScreen();
    expect(api.publish).not.toHaveBeenCalled();
    expect(onSaved).not.toHaveBeenCalled();
    expect(hapticFailure).toHaveBeenCalled();
  });

  it('shows an error under the title when it is too long', async () => {
    const { element, api } = formWith();
    await renderAs('MODERATOR', element);

    await fill('a'.repeat(121), 'Texto');
    await submit();

    expect(await screen.findByText(`⚠ ${newsText.form.fieldErrors.TITLE_TOO_LONG}`)).toBeOnTheScreen();
    expect(api.publish).not.toHaveBeenCalled();
  });

  it('shows an error under the body when it is empty or too long', async () => {
    const { element, api } = formWith();
    await renderAs('MODERATOR', element);

    await fill('Misa', '  ');
    await submit();
    expect(await screen.findByText(`⚠ ${newsText.form.fieldErrors.BODY_REQUIRED}`)).toBeOnTheScreen();

    await fill('Misa', 'a'.repeat(4001));
    await submit();
    expect(await screen.findByText(`⚠ ${newsText.form.fieldErrors.BODY_TOO_LONG}`)).toBeOnTheScreen();
    expect(api.publish).not.toHaveBeenCalled();
  });

  it('shows the error of the server under the field it names', async () => {
    const publish = jest.fn().mockResolvedValue({
      ok: false,
      status: 422,
      code: 'VALIDATION_FAILED',
      fieldErrors: [{ field: 'body', code: 'INVALID_FORMAT' }],
    });
    const { element } = formWith(fakeNewsApi({ publish }));
    await renderAs('MODERATOR', element);

    await fill('Misa', 'Texto');
    await submit();

    expect(await screen.findByText(`⚠ ${newsText.form.fieldErrors.BODY_INVALID}`)).toBeOnTheScreen();
    expect(hapticFailure).toHaveBeenCalled();
  });

  it('sends only once when the button is pressed twice', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const publish = jest.fn().mockReturnValue(new Promise((resolve) => (finish = resolve)));
    const { element } = formWith(fakeNewsApi({ publish }));
    await renderAs('MODERATOR', element);
    await fill('Misa', 'Texto');

    await submit();
    await submit();

    expect(publish).toHaveBeenCalledTimes(1);
    expect(screen.getByText(newsText.form.submitting)).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: newsText.form.submit })).toBeDisabled();
    finish({ ok: false, status: 500 });
    expect(await screen.findByText(`⚠ ${newsText.errors.UNKNOWN}`)).toBeOnTheScreen();
  });

  it('says it could not complete the operation when the call is rejected', async () => {
    const { element } = formWith(fakeNewsApi({ publish: jest.fn().mockRejectedValue(new Error('network down')) }));
    await renderAs('MODERATOR', element);

    await fill('Misa', 'Texto');
    await submit();

    expect(await screen.findByText(`⚠ ${newsText.errors.UNKNOWN}`)).toBeOnTheScreen();
  });

  it('labels the fields and the button, with texts of 18 points and targets of 48 points', async () => {
    await renderAs('MODERATOR', formWith().element);
    await screen.findByLabelText(newsText.form.title);

    for (const label of [newsText.form.title, newsText.form.body, newsText.form.submit]) {
      expect(screen.getByLabelText(label)).toBeOnTheScreen();
      expect(minHeightOf(screen.getByLabelText(label))).toBeGreaterThanOrEqual(48);
    }
    for (const text of screen.getAllByText(/\S/)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
  });
});

describe('news form screen: editing', () => {
  it('shows the current texts of the news item', async () => {
    await renderAs('MODERATOR', formWith(fakeNewsApi(), { news: managedDetail }).element);

    expect(await screen.findByRole('heading', { name: newsText.form.editTitle })).toBeOnTheScreen();
    expect(screen.getByLabelText(newsText.form.title).props.value).toBe(managedDetail.title);
    expect(screen.getByLabelText(newsText.form.body).props.value).toBe(managedDetail.body);
  });

  it('sends the version read together with the new texts', async () => {
    const { element, api, onSaved } = formWith(fakeNewsApi(), { news: managedDetail });
    await renderAs('MODERATOR', element);

    await fill('Título nuevo', 'Cuerpo nuevo');
    await submit(newsText.form.save);

    expect(api.update).toHaveBeenCalledWith(managedDetail.id, {
      version: managedDetail.version,
      title: 'Título nuevo',
      body: 'Cuerpo nuevo',
    });
    expect(api.publish).not.toHaveBeenCalled();
    expect(onSaved).toHaveBeenCalled();
  });

  it('warns that the item changed, reloads it and keeps the next save on the new version', async () => {
    const fresh = { ...managedDetail, title: 'Título de otro', body: 'Cuerpo de otro', version: 5 };
    const api = fakeNewsApi({
      update: jest
        .fn()
        .mockResolvedValueOnce({ ok: false, status: 409, code: 'CONCURRENT_MODIFICATION' })
        .mockResolvedValueOnce({ ok: true, news: fresh }),
      get: jest.fn().mockResolvedValue({ ok: true, news: fresh }),
    });
    const { element } = formWith(api, { news: managedDetail });
    await renderAs('MODERATOR', element);

    await fill('Mi título', 'Mi cuerpo');
    await submit(newsText.form.save);

    expect(await screen.findByText(`⚠ ${newsText.form.changed}`)).toBeOnTheScreen();
    expect(api.get).toHaveBeenCalledWith(managedDetail.id);
    expect(screen.getByLabelText(newsText.form.title).props.value).toBe('Título de otro');
    expect(screen.getByLabelText(newsText.form.body).props.value).toBe('Cuerpo de otro');

    await submit(newsText.form.save);
    expect(api.update).toHaveBeenLastCalledWith(managedDetail.id, { version: 5, title: 'Título de otro', body: 'Cuerpo de otro' });
  });

  it('says the news item no longer exists when it was deleted meanwhile', async () => {
    const api = fakeNewsApi({ update: jest.fn().mockResolvedValue({ ok: false, status: 404, code: 'NOT_FOUND' }) });
    const { element, onSaved } = formWith(api, { news: managedDetail });
    await renderAs('MODERATOR', element);

    await fill('Título', 'Cuerpo');
    await submit(newsText.form.save);

    expect(await screen.findByText(`⚠ ${newsText.errors.NOT_FOUND}`)).toBeOnTheScreen();
    expect(onSaved).not.toHaveBeenCalled();
  });
});
