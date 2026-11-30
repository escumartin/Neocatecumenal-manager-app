import { PortalHost } from '@rn-primitives/portal';
import { render } from '@testing-library/react-native';
import type { ReactElement } from 'react';
import { SessionProvider, type SessionApi } from '@/hooks/session/use-session';
import { createApiClient } from '@/lib/api/client';
import { createRandomGroupsApi } from '@/lib/api/random-groups-api';
import { sessionEvents } from '@/lib/api/session-events';
import { SessionGuard } from '@/screens/auth/session-guard';

export function apiAnswering(status: number, code: string) {
  const fetch = jest.fn().mockResolvedValue(
    new Response(JSON.stringify({ code }), { status, headers: { 'Content-Type': 'application/problem+json' } }),
  );
  return createRandomGroupsApi(
    createApiClient({
      baseUrl: 'http://localhost',
      readToken: async () => null,
      onUnauthorized: sessionEvents.unauthorized,
      onPendingStep: sessionEvents.pendingStep,
      fetch,
    }),
  );
}

export async function renderGuarded(element: ReactElement, role: string | null = 'REGISTERED') {
  const me = {
    userId: '6f1c1f1e-0000-4000-8000-000000000001',
    accessId: 111111,
    name: 'Test User',
    role,
    communityId: '6f1c1f1e-0000-4000-8000-000000000031',
    communityNumber: 12,
    pendingSteps: [],
    currentPrivacyNoticeVersion: '1',
  };
  const sessionApi = {
    logIn: jest.fn(),
    logOut: jest.fn(),
    getMe: jest.fn().mockResolvedValue(role ? { ok: true, me } : { ok: false, status: 401 }),
  } as unknown as SessionApi;
  const store = { read: jest.fn().mockResolvedValue(null), save: jest.fn(), clear: jest.fn() };
  return render(
    <SessionProvider api={sessionApi} store={store}>
      <SessionGuard>{element}</SessionGuard>
      <PortalHost />
    </SessionProvider>,
  );
}
