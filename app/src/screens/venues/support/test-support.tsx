import type { VenuesApi } from '@/lib/api/venues-api';

export const seaView = { id: '6f1c1f1e-0000-4000-8000-000000000061', kind: 'HOTEL' as const, name: 'Hotel ficticio', active: true };
export const oldMill = {
  id: '6f1c1f1e-0000-4000-8000-000000000062',
  kind: 'RESTAURANT' as const,
  name: 'Restaurante ficticio',
  active: true,
};

export function fakeVenuesAdminApi(overrides: Partial<VenuesApi> = {}): VenuesApi {
  return {
    list: jest.fn().mockResolvedValue({ ok: true, venues: [seaView, oldMill] }),
    create: jest.fn(),
    rename: jest.fn(),
    deactivate: jest.fn(),
    ...overrides,
  };
}
