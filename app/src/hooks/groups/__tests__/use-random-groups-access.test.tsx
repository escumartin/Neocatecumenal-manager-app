import { act, renderHook } from '@testing-library/react-native';
import { useRandomGroups } from '../use-random-groups';
import { fakeRandomGroupsApi } from '@/screens/groups/support/test-support';

async function generateWith(failure: { status: number; code?: string }) {
  const api = fakeRandomGroupsApi({ draw: jest.fn().mockResolvedValue({ ok: false, ...failure }) });
  const { result } = await renderHook(() => useRandomGroups(undefined, api));
  await act(async () => {
    await result.current.generate(2);
  });
  return result.current;
}

describe('useRandomGroups access', () => {
  it('stays idle without data when the session is gone', async () => {
    const state = await generateWith({ status: 401, code: 'UNAUTHENTICATED' });

    expect(state.status).toBe('idle');
    expect(state.groups).toEqual([]);
  });

  it.each(['PRIVACY_NOTICE_PENDING', 'PRIVACY_NOTICE_OUTDATED', 'PASSWORD_CHANGE_REQUIRED'])(
    'stays idle without data when %s asks to finish a first-access step',
    async (code) => {
      const state = await generateWith({ status: 403, code });

      expect(state.status).toBe('idle');
      expect(state.groups).toEqual([]);
    },
  );

  it('reports a deactivated community without groups', async () => {
    const state = await generateWith({ status: 409, code: 'COMMUNITY_DEACTIVATED' });

    expect(state.status).toBe('deactivated');
    expect(state.groups).toEqual([]);
  });

  it('reports forbidden without groups', async () => {
    const state = await generateWith({ status: 403, code: 'FORBIDDEN' });

    expect(state.status).toBe('forbidden');
    expect(state.groups).toEqual([]);
  });

  it('keeps reporting an error for any other refusal', async () => {
    const state = await generateWith({ status: 500 });

    expect(state.status).toBe('error');
  });
});
