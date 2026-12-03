import { authorLabel } from '../author-label';

describe('authorLabel', () => {
  it('names the parish when the parish is the author', () => {
    expect(authorLabel({ kind: 'PARISH' })).toBe('Parroquia');
  });

  it('names the community by its number', () => {
    expect(
      authorLabel({ kind: 'COMMUNITY', communityId: '6f1c1f1e-0000-4000-8000-000000000011', communityNumber: 3 }),
    ).toBe('Comunidad 3');
  });

  it('names a community without number by the generic label', () => {
    expect(authorLabel({ kind: 'COMMUNITY', communityId: '6f1c1f1e-0000-4000-8000-000000000011' })).toBe('Comunidad');
  });
});
