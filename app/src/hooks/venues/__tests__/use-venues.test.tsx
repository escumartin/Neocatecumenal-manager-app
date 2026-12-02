import { act, renderHook, waitFor } from '@testing-library/react-native';
import { useVenues } from '../use-venues';
import type { VenuesApi } from '@/lib/api/venues-api';

const hotel = { id: '6f1c1f1e-0000-4000-8000-000000000061', kind: 'HOTEL' as const, name: 'Hotel ficticio', active: true };
const restaurant = {
  id: '6f1c1f1e-0000-4000-8000-000000000062',
  kind: 'RESTAURANT' as const,
  name: 'Restaurante ficticio',
  active: true,
};

function fakeApi(overrides: Partial<VenuesApi> = {}): VenuesApi {
  return {
    list: jest.fn().mockResolvedValue({ ok: true, venues: [hotel, restaurant] }),
    create: jest.fn(),
    rename: jest.fn(),
    deactivate: jest.fn(),
    ...overrides,
  };
}

describe('useVenues', () => {
  it('loads the active hotels and restaurants', async () => {
    const api = fakeApi();
    const { result } = await renderHook(() => useVenues(api));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.venues).toEqual([hotel, restaurant]);
  });

  it('does not load anything while disabled', async () => {
    const api = fakeApi();

    const { result } = await renderHook(() => useVenues(api, false));

    expect(result.current.status).toBe('idle');
    expect(api.list).not.toHaveBeenCalled();
  });

  it('reports an error when the list cannot be loaded', async () => {
    const api = fakeApi({ list: jest.fn().mockResolvedValue({ ok: false, status: 500 }) });

    const { result } = await renderHook(() => useVenues(api));

    await waitFor(() => expect(result.current.status).toBe('error'));
    expect(result.current.venues).toEqual([]);
  });

  it('reports an error when the call throws', async () => {
    const api = fakeApi({ list: jest.fn().mockRejectedValue(new Error('network down')) });

    const { result } = await renderHook(() => useVenues(api));

    await waitFor(() => expect(result.current.status).toBe('error'));
  });

  it('reloads the list after an error', async () => {
    const api = fakeApi({
      list: jest
        .fn()
        .mockResolvedValueOnce({ ok: false, status: 500 })
        .mockResolvedValueOnce({ ok: true, venues: [hotel] }),
    });
    const { result } = await renderHook(() => useVenues(api));
    await waitFor(() => expect(result.current.status).toBe('error'));

    await act(async () => {
      await result.current.reload();
    });

    expect(result.current.status).toBe('ready');
    expect(result.current.venues).toEqual([hotel]);
  });

  it('adds a created venue to the list', async () => {
    const created = { ...hotel, id: '6f1c1f1e-0000-4000-8000-000000000063', name: 'Hotel nuevo' };
    const api = fakeApi({ create: jest.fn().mockResolvedValue({ ok: true, venue: created }) });
    const { result } = await renderHook(() => useVenues(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    await act(async () => {
      await result.current.create('HOTEL', 'Hotel nuevo');
    });

    expect(api.create).toHaveBeenCalledWith('HOTEL', 'Hotel nuevo');
    expect(result.current.venues).toEqual([hotel, restaurant, created]);
  });

  it('keeps the list when a creation is refused and returns the failure', async () => {
    const refused = { ok: false, status: 409, code: 'VENUE_NAME_TAKEN' };
    const api = fakeApi({ create: jest.fn().mockResolvedValue(refused) });
    const { result } = await renderHook(() => useVenues(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    let outcome;
    await act(async () => {
      outcome = await result.current.create('HOTEL', 'Hotel ficticio');
    });

    expect(outcome).toEqual(refused);
    expect(result.current.venues).toEqual([hotel, restaurant]);
  });

  it('replaces a renamed venue in the list', async () => {
    const renamed = { ...hotel, name: 'Hotel nuevo' };
    const api = fakeApi({ rename: jest.fn().mockResolvedValue({ ok: true, venue: renamed }) });
    const { result } = await renderHook(() => useVenues(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    await act(async () => {
      await result.current.rename(hotel.id, 'Hotel nuevo');
    });

    expect(api.rename).toHaveBeenCalledWith(hotel.id, 'Hotel nuevo');
    expect(result.current.venues).toEqual([renamed, restaurant]);
  });

  it('removes a deactivated venue from the list', async () => {
    const api = fakeApi({ deactivate: jest.fn().mockResolvedValue({ ok: true }) });
    const { result } = await renderHook(() => useVenues(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    await act(async () => {
      await result.current.deactivate(hotel.id);
    });

    expect(api.deactivate).toHaveBeenCalledWith(hotel.id);
    expect(result.current.venues).toEqual([restaurant]);
  });

  it('keeps the venue and returns the failure when the deactivation is refused', async () => {
    const refused = { ok: false, status: 409, code: 'VENUE_HAS_ACTIVE_BOOKINGS', activeBookings: 2 };
    const api = fakeApi({ deactivate: jest.fn().mockResolvedValue(refused) });
    const { result } = await renderHook(() => useVenues(api));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    let outcome;
    await act(async () => {
      outcome = await result.current.deactivate(hotel.id);
    });

    expect(outcome).toEqual(refused);
    expect(result.current.venues).toEqual([hotel, restaurant]);
  });
});
