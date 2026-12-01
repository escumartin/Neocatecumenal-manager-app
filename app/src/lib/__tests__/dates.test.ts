import { localDateOf } from '../dates';

describe('localDateOf', () => {
  const originalZone = process.env.TZ;

  beforeAll(() => {
    process.env.TZ = 'Europe/Madrid';
  });

  afterAll(() => {
    if (originalZone === undefined) {
      delete process.env.TZ;
    } else {
      process.env.TZ = originalZone;
    }
  });

  it('shows the Spanish date of an instant between 00:00 and 02:00 in Spain in summer', () => {
    expect(localDateOf('2026-07-14T22:30:00Z')).toBe('15/07/2026');
  });

  it('shows the Spanish date of an instant between 00:00 and 01:00 in Spain in winter', () => {
    expect(localDateOf('2026-11-30T23:30:00Z')).toBe('01/12/2026');
  });

  it('keeps the same date for an instant at midday', () => {
    expect(localDateOf('2026-11-30T10:00:00Z')).toBe('30/11/2026');
  });
});
