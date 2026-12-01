import type { MemberUsedRandomGroups, RandomGroup, RandomGroupsApi, UsedRandomGroups } from '@/lib/api/random-groups-api';

export const ana = { givenName: 'Ana', surnames: 'Pérez' };
export const luis = { givenName: 'Luis', surnames: 'Álvarez' };
export const marta = { givenName: 'Marta' };

export const threeGroups: RandomGroup[] = [
  { number: 2, members: [ana, marta] },
  { number: 1, members: [luis] },
  { number: 3, members: [] },
];

export const anaWithSpouse = { givenName: 'Ana', surnames: 'Pérez', marriedWithNext: true };
export const luisGomez = { givenName: 'Luis', surnames: 'Gómez' };

export const coupleGroups: RandomGroup[] = [
  { number: 1, members: [anaWithSpouse, luisGomez, marta] },
  { number: 2, members: [luis] },
];

export const usedDraws: UsedRandomGroups[] = [
  { id: 'used-2', markedAt: '2026-11-30T10:00:00Z', groups: [{ number: 1, members: [luis] }, { number: 2, members: [ana, marta] }] },
  { id: 'used-1', markedAt: '2026-11-02T18:30:00Z', groups: [{ number: 1, members: [ana] }, { number: 2, members: [] }] },
];

export const memberUsedDraws: MemberUsedRandomGroups[] = [
  { markedAt: '2026-11-30T10:00:00Z', groupNumber: 2, companions: [marta, luis] },
  { markedAt: '2026-11-02T18:30:00Z', groupNumber: 1, companions: [] },
];

export const DRAW_TOKEN = 'opaque-draw-token';

export const emptyGroups: RandomGroup[] = [
  { number: 1, members: [] },
  { number: 2, members: [] },
];

export function fakeRandomGroupsApi(overrides: Partial<RandomGroupsApi> = {}): RandomGroupsApi {
  return {
    draw: jest.fn().mockImplementation(async () => ({
      ok: true,
      groups: threeGroups.map((group) => ({ ...group })),
      unevenSizes: false,
    })),
    markUsed: jest.fn().mockResolvedValue({ ok: true }),
    listUsed: jest.fn().mockResolvedValue({ ok: true, draws: usedDraws.map((draw) => ({ ...draw })) }),
    deleteUsed: jest.fn().mockResolvedValue({ ok: true }),
    exportMemberUsed: jest.fn().mockResolvedValue({ ok: true, draws: memberUsedDraws.map((draw) => ({ ...draw })) }),
    ...overrides,
  };
}

export function deferred<T = unknown>() {
  let resolve: (value: T) => void = () => undefined;
  const promise = new Promise<T>((r) => (resolve = r));
  return { promise, resolve };
}
