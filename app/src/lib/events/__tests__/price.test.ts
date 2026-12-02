import { parsePrice } from '../price';

describe('parsePrice', () => {
  it.each([
    ['15', '15.00'],
    ['15.5', '15.50'],
    ['15,5', '15.50'],
    ['15.50', '15.50'],
    ['15,05', '15.05'],
    ['0', '0.00'],
    ['0,00', '0.00'],
    ['  15  ', '15.00'],
    ['99999.99', '99999.99'],
    ['99999,99', '99999.99'],
  ])('accepts %s as %s', (input, expected) => {
    expect(parsePrice(input)).toBe(expected);
  });

  it.each(['', '   ', '-1', '-0,50', '15.005', '15,123', '100000', '100000.00', 'abc', '1,2,3', '.5', '5.', '1e3'])(
    'rejects %j',
    (input) => {
      expect(parsePrice(input)).toBeNull();
    },
  );
});
