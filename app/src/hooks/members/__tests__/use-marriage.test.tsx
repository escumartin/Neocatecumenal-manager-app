import { renderHook } from '@testing-library/react-native';
import { useMarriage } from '../use-marriage';
import { ana, fakeMembersApi, luis, married } from '@/screens/members/support/test-support';

describe('useMarriage', () => {
  it('registers the marriage of the member with the chosen spouse', async () => {
    const api = fakeMembersApi();
    const { result } = await renderHook(() => useMarriage(ana.id, api));

    const outcome = await result.current.registerMarriage(luis.id);

    expect(api.registerMarriage).toHaveBeenCalledWith(ana.id, luis.id);
    expect(outcome).toEqual({ ok: true, member: married });
  });

  it('dissolves the marriage of the member', async () => {
    const api = fakeMembersApi();
    const { result } = await renderHook(() => useMarriage(married.id, api));

    const outcome = await result.current.dissolveMarriage();

    expect(api.dissolveMarriage).toHaveBeenCalledWith(married.id);
    expect(outcome).toEqual({ ok: true });
  });

  it('hands back the refusal of the server untouched', async () => {
    const refusal = { ok: false, status: 409, code: 'MEMBER_ALREADY_MARRIED' };
    const api = fakeMembersApi({ registerMarriage: jest.fn().mockResolvedValue(refusal) });
    const { result } = await renderHook(() => useMarriage(ana.id, api));

    expect(await result.current.registerMarriage(luis.id)).toEqual(refusal);
  });

  it('keeps the same functions while the member and the api do not change', async () => {
    const api = fakeMembersApi();
    const { result, rerender } = await renderHook(() => useMarriage(ana.id, api));
    const first = result.current;

    await rerender({});

    expect(result.current.registerMarriage).toBe(first.registerMarriage);
    expect(result.current.dissolveMarriage).toBe(first.dissolveMarriage);
  });
});
