import { render, screen } from '@testing-library/react-native';
import LegacyBookingsRoute from '@/app/(app)/reservas/index';
import LegacyBookingsSubroute from '@/app/(app)/reservas/[...rest]';

const mockParams: { rest?: string[] } = {};

jest.mock('expo-router', () => {
  const { Text: MockText } = jest.requireActual('react-native');
  return {
    Redirect: ({ href }: { href: string }) => <MockText>{`redirect:${href}`}</MockText>,
    useLocalSearchParams: () => mockParams,
  };
});

afterEach(() => {
  delete mockParams.rest;
});

describe('legacy bookings route', () => {
  it('redirects /reservas to the bookings under management', async () => {
    await render(<LegacyBookingsRoute />);

    expect(screen.getByText('redirect:/gestion/reservas')).toBeOnTheScreen();
  });

  it.each([
    [['nueva'], '/gestion/reservas/nueva'],
    [['pendientes'], '/gestion/reservas/pendientes'],
    [['a', 'b'], '/gestion/reservas/a/b'],
  ])('redirects the old subroute %j to its equivalent under management', async (rest, expected) => {
    mockParams.rest = rest;

    await render(<LegacyBookingsSubroute />);

    expect(screen.getByText(`redirect:${expected}`)).toBeOnTheScreen();
  });

  it('falls back to the bookings under management when there is no subroute', async () => {
    await render(<LegacyBookingsSubroute />);

    expect(screen.getByText('redirect:/gestion/reservas')).toBeOnTheScreen();
  });
});
