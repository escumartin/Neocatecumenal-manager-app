import { messageForVenuesFailure, venuesText } from '../venues';

describe('messageForVenuesFailure', () => {
  it('explains a repeated name', () => {
    expect(messageForVenuesFailure({ code: 'VENUE_NAME_TAKEN' })).toBe(venuesText.errors.VENUE_NAME_TAKEN);
  });

  it('explains a venue that is already deactivated', () => {
    expect(messageForVenuesFailure({ code: 'VENUE_INACTIVE' })).toBe(venuesText.errors.VENUE_INACTIVE);
  });

  it('tells how many bookings keep the venue from being deactivated', () => {
    const message = messageForVenuesFailure({ code: 'VENUE_HAS_ACTIVE_BOOKINGS', activeBookings: 3 });

    expect(message).toBe(venuesText.activeBookings(3));
    expect(message).toContain('3');
  });

  it('uses the singular for a single booking', () => {
    expect(venuesText.activeBookings(1)).not.toBe(venuesText.activeBookings(2));
    expect(venuesText.activeBookings(1)).toContain('1 reserva');
  });

  it('prefers the message of the first field error', () => {
    expect(
      messageForVenuesFailure({ code: 'VALIDATION_FAILED', fieldErrors: [{ code: 'TOO_LONG' }] }),
    ).toBe(venuesText.fieldErrors.TOO_LONG);
    expect(
      messageForVenuesFailure({ code: 'VALIDATION_FAILED', fieldErrors: [{ code: 'REQUIRED' }] }),
    ).toBe(venuesText.fieldErrors.REQUIRED);
  });

  it.each(['FORBIDDEN', 'NOT_FOUND'])('has a message for %s', (code) => {
    expect(messageForVenuesFailure({ code })).toBe(venuesText.errors[code]);
  });

  it.each(['BAD_REQUEST', 'INTERNAL_ERROR', undefined])('shows the generic message for %s', (code) => {
    expect(messageForVenuesFailure({ code })).toBe(venuesText.errors.UNKNOWN);
  });

  it('names both kinds of venue', () => {
    expect(venuesText.kind.HOTEL).toBe('Hotel');
    expect(venuesText.kind.RESTAURANT).toBe('Restaurante');
  });
});
