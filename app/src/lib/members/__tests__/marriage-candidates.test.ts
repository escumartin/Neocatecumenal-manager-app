import { marriageCandidatesOf } from '../marriage-candidates';
import { ana, luis, marta, married } from '@/screens/members/support/test-support';

describe('marriageCandidatesOf', () => {
  it('offers the other members and never the member itself', () => {
    expect(marriageCandidatesOf(ana, [ana, luis, marta]).map((candidate) => candidate.value)).toEqual([luis.id, marta.id]);
  });

  it('leaves out the members who already have a spouse', () => {
    const taken = { ...luis, spouse: { id: married.id, givenName: 'Eva' } };

    expect(marriageCandidatesOf(ana, [ana, taken, marta]).map((candidate) => candidate.value)).toEqual([marta.id]);
  });

  it('orders the candidates by name and labels them with the full name', () => {
    expect(marriageCandidatesOf(ana, [marta, ana, luis])).toEqual([
      { value: luis.id, label: 'Luis Álvarez' },
      { value: marta.id, label: 'Marta' },
    ]);
  });

  it('returns nothing when nobody is left to marry', () => {
    expect(marriageCandidatesOf(ana, [ana])).toEqual([]);
  });
});
