import { formatMoment } from '../format-moment';
import { formatPrice } from '../format-price';

describe('formatMoment', () => {
  it('shows the day and the slot of a one-day event', () => {
    expect(formatMoment({ date: '2030-05-13', startTime: '18:00', endTime: '20:00' })).toBe(
      '13/05/2030, de 18:00 a 20:00',
    );
  });

  it('shows the first and last day of a whole-days event', () => {
    expect(formatMoment({ date: '2030-05-17', endDate: '2030-05-19' })).toBe('Del 17/05/2030 al 19/05/2030');
  });

  it('shows only the day when the event has no times', () => {
    expect(formatMoment({ date: '2030-05-13' })).toBe('13/05/2030');
  });

  it('keeps the day of a whole-days event that crosses a month', () => {
    expect(formatMoment({ date: '2030-05-31', endDate: '2030-06-02' })).toBe('Del 31/05/2030 al 02/06/2030');
  });
});

describe('formatPrice', () => {
  it.each([
    ['15.00', '15,00 €'],
    ['0', '0,00 €'],
    ['0.5', '0,50 €'],
    ['99999.99', '99999,99 €'],
    ['7.25', '7,25 €'],
  ])('formats %s as %s', (price, expected) => {
    expect(formatPrice(price)).toBe(expected);
  });
});
