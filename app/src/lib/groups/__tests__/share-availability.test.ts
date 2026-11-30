import { isShareAvailable } from '../share-availability';

describe('share availability', () => {
  it.each(['ios', 'android'])('is always available on %s', (os) => {
    expect(isShareAvailable(os, undefined)).toBe(true);
  });

  it('is available on the web when the browser can share', () => {
    expect(isShareAvailable('web', { share: () => Promise.resolve() })).toBe(true);
  });

  it('is not available on the web when the browser cannot share', () => {
    expect(isShareAvailable('web', {})).toBe(false);
    expect(isShareAvailable('web', undefined)).toBe(false);
  });
});
