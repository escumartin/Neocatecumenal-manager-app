import { formatNewsMoment } from '../format-date';

describe('formatNewsMoment', () => {
  it('shows the date and the time in Madrid during summer time', () => {
    expect(formatNewsMoment('2030-05-13T16:30:00Z')).toBe('13/05/2030, 18:30');
  });

  it('shows the date and the time in Madrid during winter time', () => {
    expect(formatNewsMoment('2030-01-15T17:30:00Z')).toBe('15/01/2030, 18:30');
  });

  it('moves to the next day when UTC midnight is already past in Madrid', () => {
    expect(formatNewsMoment('2030-05-13T22:30:00Z')).toBe('14/05/2030, 00:30');
  });

  it('keeps the day of a UTC midnight instant', () => {
    expect(formatNewsMoment('2030-05-13T00:00:00Z')).toBe('13/05/2030, 02:00');
  });

  it('follows the spring clock change', () => {
    expect(formatNewsMoment('2030-03-31T00:59:00Z')).toBe('31/03/2030, 01:59');
    expect(formatNewsMoment('2030-03-31T01:00:00Z')).toBe('31/03/2030, 03:00');
  });

  it('follows the autumn clock change', () => {
    expect(formatNewsMoment('2030-10-27T00:30:00Z')).toBe('27/10/2030, 02:30');
    expect(formatNewsMoment('2030-10-27T01:30:00Z')).toBe('27/10/2030, 02:30');
  });

  it('pads single digits and never shows hour 24', () => {
    expect(formatNewsMoment('2030-01-05T23:05:00Z')).toBe('06/01/2030, 00:05');
  });
});
