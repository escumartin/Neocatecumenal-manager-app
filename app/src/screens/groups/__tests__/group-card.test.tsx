import { render, screen } from '@testing-library/react-native';
import { GroupCard } from '../group-card';
import { groupsText } from '@/i18n/es/groups';
import { fontSizeOf } from '@/screens/bookings/support/layout-checks';

const couple = { givenName: 'Ana', surnames: 'Pérez', marriedWithNext: true };
const spouse = { givenName: 'Luis', surnames: 'Gómez' };
const single = { givenName: 'Marta' };

describe('group card', () => {
  it('shows a couple that shares the group as one line marked as a marriage in words', async () => {
    await render(<GroupCard group={{ number: 1, members: [couple, spouse, single] }} />);

    expect(screen.getByText('Ana Pérez y Luis Gómez (matrimonio)')).toBeOnTheScreen();
    expect(screen.getByText('Marta')).toBeOnTheScreen();
    expect(screen.queryByText('Luis Gómez')).not.toBeOnTheScreen();
  });

  it('keeps the couple at the position of the first spouse', async () => {
    await render(<GroupCard group={{ number: 1, members: [{ givenName: 'Bea' }, couple, spouse, single] }} />);

    const lines = screen.getAllByText(/./).map((node) => node.props.children as string);

    expect(lines).toEqual([groupsText.group(1), 'Bea', 'Ana Pérez y Luis Gómez (matrimonio)', 'Marta']);
  });

  it('shows two couples of the same group on their own lines', async () => {
    const members = [
      { givenName: 'Ana', marriedWithNext: true },
      { givenName: 'Luis' },
      { givenName: 'Eva', marriedWithNext: true },
      { givenName: 'Raúl' },
    ];
    await render(<GroupCard group={{ number: 2, members }} />);

    expect(screen.getByText('Ana y Luis (matrimonio)')).toBeOnTheScreen();
    expect(screen.getByText('Eva y Raúl (matrimonio)')).toBeOnTheScreen();
  });

  it('shows only the names of the members', async () => {
    await render(<GroupCard group={{ number: 1, members: [couple, spouse] }} />);

    expect(screen.queryByText(/true|undefined/)).not.toBeOnTheScreen();
  });

  it('keeps showing plain names and the empty group as before', async () => {
    await render(<GroupCard group={{ number: 3, members: [] }} />);

    expect(screen.getByText(groupsText.emptyGroup)).toBeOnTheScreen();
  });

  it('keeps namesakes that are not a couple', async () => {
    await render(<GroupCard group={{ number: 1, members: [single, single] }} />);

    expect(screen.getAllByText('Marta')).toHaveLength(2);
  });

  it('uses text of at least 18 px for the couple line', async () => {
    await render(<GroupCard group={{ number: 1, members: [couple, spouse] }} />);

    expect(fontSizeOf(screen.getByText('Ana Pérez y Luis Gómez (matrimonio)'))).toBeGreaterThanOrEqual(18);
  });
});
