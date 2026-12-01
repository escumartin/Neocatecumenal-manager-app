import { groupsToText } from '../groups-text';

describe('groups text', () => {
  it('writes one block per group with its title and one name per line', () => {
    const text = groupsToText([
      { number: 1, members: [{ givenName: 'Ana', surnames: 'Pérez' }, { givenName: 'Marta' }] },
      { number: 2, members: [{ givenName: 'Luis', surnames: 'Álvarez' }] },
    ]);

    expect(text).toBe('Grupo 1\nAna Pérez\nMarta\n\nGrupo 2\nLuis Álvarez');
  });

  it('marks an empty group as empty', () => {
    expect(groupsToText([{ number: 1, members: [{ givenName: 'Ana' }] }, { number: 2, members: [] }])).toBe(
      'Grupo 1\nAna\n\nGrupo 2\n(vacío)',
    );
  });

  it('keeps both namesakes', () => {
    const text = groupsToText([
      { number: 1, members: [{ givenName: 'Ana', surnames: 'Pérez' }, { givenName: 'Ana', surnames: 'Pérez' }] },
    ]);

    expect(text.split('\n').filter((line) => line === 'Ana Pérez')).toHaveLength(2);
  });

  it('orders the blocks by group number', () => {
    const text = groupsToText([
      { number: 2, members: [{ givenName: 'Luis' }] },
      { number: 1, members: [{ givenName: 'Ana' }] },
    ]);

    expect(text.indexOf('Grupo 1')).toBeLessThan(text.indexOf('Grupo 2'));
  });

  it('carries nothing but titles, names and the empty mark', () => {
    const text = groupsToText([
      { number: 1, members: [{ givenName: 'Ana', surnames: 'Pérez' }] },
      { number: 2, members: [] },
    ]);

    expect(text.split('\n').filter(Boolean)).toEqual(['Grupo 1', 'Ana Pérez', 'Grupo 2', '(vacío)']);
  });

  it('gives an empty text for no groups', () => {
    expect(groupsToText([])).toBe('');
  });

  it('writes a couple that shares a group on one line marked as a marriage', () => {
    const text = groupsToText([
      {
        number: 1,
        members: [
          { givenName: 'Ana', surnames: 'Pérez', marriedWithNext: true },
          { givenName: 'Luis', surnames: 'Gómez' },
          { givenName: 'Marta' },
        ],
      },
    ]);

    expect(text).toBe('Grupo 1\nAna Pérez y Luis Gómez (matrimonio)\nMarta');
  });

  it('keeps a couple at the position of the first spouse', () => {
    const text = groupsToText([
      {
        number: 1,
        members: [
          { givenName: 'Bea' },
          { givenName: 'Carlos', marriedWithNext: true },
          { givenName: 'Diana' },
          { givenName: 'Eva' },
        ],
      },
    ]);

    expect(text.split('\n')).toEqual(['Grupo 1', 'Bea', 'Carlos y Diana (matrimonio)', 'Eva']);
  });

  it('writes several couples of the same group', () => {
    const text = groupsToText([
      {
        number: 1,
        members: [
          { givenName: 'Ana', marriedWithNext: true },
          { givenName: 'Luis' },
          { givenName: 'Eva', marriedWithNext: true },
          { givenName: 'Raúl' },
        ],
      },
    ]);

    expect(text.split('\n')).toEqual(['Grupo 1', 'Ana y Luis (matrimonio)', 'Eva y Raúl (matrimonio)']);
  });

  it('does not invent a couple when the last member claims a next one', () => {
    const text = groupsToText([{ number: 1, members: [{ givenName: 'Ana', marriedWithNext: true }] }]);

    expect(text).toBe('Grupo 1\nAna');
  });

  it('writes a member without the marriage flag as a plain name', () => {
    const text = groupsToText([
      { number: 1, members: [{ givenName: 'Ana', marriedWithNext: false }, { givenName: 'Luis' }] },
    ]);

    expect(text).toBe('Grupo 1\nAna\nLuis');
  });
});
