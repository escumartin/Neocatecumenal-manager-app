import { render, screen } from '@testing-library/react-native';
import { Text } from 'react-native';
import PublicLayout from '@/app/(public)/_layout';
import { SessionProvider, type SessionApi } from '@/hooks/session/use-session';
import { identity } from '@/i18n/es/identity';

const mockParams: { newsId?: string } = {};
const mockSegments: { current: string[] } = { current: ['(public)', 'inicio'] };

jest.mock('expo-router', () => {
  const { Text: MockText } = jest.requireActual('react-native');
  function MockStack() {
    return <MockText>public stack</MockText>;
  }
  function MockScreen() {
    return null;
  }
  function MockRedirect({ href }: { href: string }) {
    return <MockText>{`redirect:${href}`}</MockText>;
  }
  return {
    Stack: Object.assign(MockStack, { Screen: MockScreen }),
    Redirect: MockRedirect,
    useSegments: () => mockSegments.current,
    useGlobalSearchParams: () => mockParams,
  };
});

const me = {
  userId: '6f1c1f1e-0000-4000-8000-000000000001',
  accessId: 482913,
  name: 'Test User',
  role: 'REGISTERED' as const,
  communityId: '6f1c1f1e-0000-4000-8000-000000000002',
  communityNumber: 3,
  pendingSteps: [],
  currentPrivacyNoticeVersion: '1',
};

async function renderLayout(getMe: SessionApi['getMe']) {
  const api = { logIn: jest.fn(), logOut: jest.fn(), getMe } as unknown as SessionApi;
  const store = { read: jest.fn().mockResolvedValue(null), save: jest.fn(), clear: jest.fn() };
  await render(
    <SessionProvider api={api} store={store}>
      <PublicLayout />
      <Text>after</Text>
    </SessionProvider>,
  );
}

describe('public layout', () => {
  beforeEach(() => {
    mockSegments.current = ['(public)', 'inicio'];
    delete mockParams.newsId;
  });

  it('shows the public stack to a visitor without session', async () => {
    await renderLayout(jest.fn().mockResolvedValue({ ok: false, status: 401 }));

    expect(await screen.findByText('public stack')).toBeOnTheScreen();
  });

  it('sends a user with session to the root', async () => {
    await renderLayout(jest.fn().mockResolvedValue({ ok: true, me }));

    expect(await screen.findByText('redirect:/')).toBeOnTheScreen();
    expect(screen.queryByText('public stack')).toBeNull();
  });

  it('sends a user with session to the news item they opened from a public link', async () => {
    mockSegments.current = ['(public)', 'inicio', '[newsId]'];
    mockParams.newsId = '6f1c1f1e-0000-4000-8000-000000000081';
    await renderLayout(jest.fn().mockResolvedValue({ ok: true, me }));

    expect(await screen.findByText('redirect:/noticias/6f1c1f1e-0000-4000-8000-000000000081')).toBeOnTheScreen();
  });

  it('waits while the session is being checked', async () => {
    await renderLayout(jest.fn().mockReturnValue(new Promise(() => undefined)));

    expect(await screen.findByText(identity.loading)).toBeOnTheScreen();
    expect(screen.queryByText('public stack')).toBeNull();
    expect(screen.queryByText('redirect:/')).toBeNull();
  });

  it('keeps the public stack when the session cannot be checked', async () => {
    await renderLayout(jest.fn().mockRejectedValue(new Error('network down')));

    expect(await screen.findByText('public stack')).toBeOnTheScreen();
  });
});
