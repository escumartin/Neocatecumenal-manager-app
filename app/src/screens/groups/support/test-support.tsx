import type { RandomGroup, RandomGroupsApi } from '@/lib/api/random-groups-api';

export const ana = { givenName: 'Ana', surnames: 'Pérez' };
export const luis = { givenName: 'Luis', surnames: 'Álvarez' };
export const marta = { givenName: 'Marta' };

export const threeGroups: RandomGroup[] = [
  { number: 2, members: [ana, marta] },
  { number: 1, members: [luis] },
  { number: 3, members: [] },
];

export const emptyGroups: RandomGroup[] = [
  { number: 1, members: [] },
  { number: 2, members: [] },
];

export function fakeRandomGroupsApi(overrides: Partial<RandomGroupsApi> = {}): RandomGroupsApi {
  return {
    draw: jest.fn().mockImplementation(async () => ({ ok: true, groups: threeGroups.map((group) => ({ ...group })) })),
    ...overrides,
  };
}

export function deferred<T = unknown>() {
  let resolve: (value: T) => void = () => undefined;
  const promise = new Promise<T>((r) => (resolve = r));
  return { promise, resolve };
}
