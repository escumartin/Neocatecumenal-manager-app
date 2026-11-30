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
});
