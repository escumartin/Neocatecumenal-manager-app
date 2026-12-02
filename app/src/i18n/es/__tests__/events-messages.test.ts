import { bookingsText } from '../bookings';
import { eventsText, messageForEventFailure } from '../events';

describe('messageForEventFailure', () => {
  it.each([
    ['title', 'REQUIRED'],
    ['title', 'TOO_LONG'],
    ['type', 'INVALID_FORMAT'],
    ['startTime', 'START_NOT_IN_FUTURE'],
    ['endTime', 'END_NOT_AFTER_START'],
    ['communityId', 'COMMUNITY_REQUIRED'],
    ['communityId', 'COMMUNITY_NOT_FOUND'],
    ['date', 'INVALID_FORMAT'],
    ['date', 'DAY_NOT_ALLOWED'],
    ['title', 'TITLE_NOT_ALLOWED'],
    ['readings', 'REQUIRED'],
    ['readings', 'TOO_LONG'],
    ['place', 'PLACE_REQUIRED'],
    ['readings', 'FIELD_NOT_ALLOWED'],
    ['scope', 'RECURRENCE_NOT_ALLOWED'],
    ['body', 'REQUIRED'],
    ['body', 'TOO_LONG'],
    ['price', 'REQUIRED'],
    ['price', 'PRICE_INVALID'],
    ['participantCommunityIds', 'PARTICIPANTS_REQUIRED'],
    ['participantCommunityIds', 'OWN_COMMUNITY_REQUIRED'],
    ['participantCommunityIds', 'COMMUNITY_NOT_FOUND'],
    ['participantCommunityIds', 'COMMUNITY_DEACTIVATED'],
    ['bookingCommunityId', 'HOLDER_NOT_PARTICIPANT'],
    ['place', 'PLACE_NOT_ALLOWED'],
    ['startDate', 'DAY_NOT_ALLOWED'],
    ['endDate', 'DAY_NOT_ALLOWED'],
    ['recurrence', 'RECURRENCE_NOT_ALLOWED'],
    ['recurrence.until', 'REQUIRED'],
    ['recurrence.until', 'RECURRENCE_UNTIL_BEFORE_DATE'],
    ['recurrence.until', 'RECURRENCE_TOO_LONG'],
  ])('explains the field error %s %s', (field, code) => {
    const message = messageForEventFailure({
      code: 'VALIDATION_FAILED',
      fieldErrors: [{ field, code }],
    });

    expect(message).not.toBe(eventsText.errors.UNKNOWN);
    expect(message).not.toBe(eventsText.errors.VALIDATION_FAILED);
  });

  it('says the title is too long with its limit', () => {
    expect(
      messageForEventFailure({ code: 'VALIDATION_FAILED', fieldErrors: [{ field: 'title', code: 'TOO_LONG' }] }),
    ).toContain('120');
  });

  it('does not talk about a reason when the title is missing', () => {
    expect(
      messageForEventFailure({ code: 'VALIDATION_FAILED', fieldErrors: [{ field: 'title', code: 'REQUIRED' }] }),
    ).toBe(eventsText.fieldErrors.TITLE_REQUIRED);
  });

  it.each([
    'ROOM_INACTIVE',
    'FORBIDDEN',
    'NOT_FOUND',
    'VALIDATION_FAILED',
    'EVENT_ALREADY_STARTED',
    'CONCURRENT_MODIFICATION',
    'SERIES_SCHEDULE_LOCKED',
  ])('explains the error code %s', (code) => {
    const message = messageForEventFailure({ code });

    expect(message).toBe(eventsText.errors[code]);
    expect(message).not.toBe(eventsText.errors.UNKNOWN);
  });

  it('falls back to a generic message for an unknown code', () => {
    expect(messageForEventFailure({ code: 'SURPRISE' })).toBe(eventsText.errors.UNKNOWN);
    expect(messageForEventFailure({})).toBe(eventsText.errors.UNKNOWN);
  });

  it('lists every conflicting date of an occupied room', () => {
    const conflicts = [
      { date: '2030-05-11', startTime: '18:00', endTime: '20:00' },
      { date: '2030-05-18', startTime: '18:00', endTime: '20:00' },
    ];

    expect(messageForEventFailure({ code: 'ROOM_OCCUPIED', conflicts })).toBe(bookingsText.occupied.withDates(conflicts));
  });

  it('says the price is invalid with its rule', () => {
    expect(
      messageForEventFailure({ code: 'VALIDATION_FAILED', fieldErrors: [{ field: 'price', code: 'PRICE_INVALID' }] }),
    ).toBe(eventsText.fieldErrors.PRICE_INVALID);
  });

  it('lists the occupied days of a venue', () => {
    const message = messageForEventFailure({ code: 'VENUE_OCCUPIED', occupiedDays: ['2030-05-18', '2030-05-19'] });

    expect(message).toBe(eventsText.venueOccupied.withDays(['2030-05-18', '2030-05-19']));
    expect(message).toContain('18/05/2030');
    expect(message).toContain('19/05/2030');
  });

  it('asks to look again when a venue was taken without known days', () => {
    expect(messageForEventFailure({ code: 'VENUE_OCCUPIED', occupiedDays: [] })).toBe(
      eventsText.venueOccupied.withoutDays,
    );
  });

  it.each(['VENUE_INACTIVE', 'CONVIVENCE_MONTH_TAKEN'])('explains the error code %s', (code) => {
    expect(messageForEventFailure({ code })).toBe(eventsText.errors[code]);
  });

  it('asks to look again when the room was taken without known dates', () => {
    expect(messageForEventFailure({ code: 'ROOM_OCCUPIED', conflicts: [] })).toBe(bookingsText.occupied.withoutDates);
  });
});

describe('eventsText', () => {
  it('names both event types in Spanish', () => {
    expect(eventsText.types.WORD).toBe('Palabra');
    expect(eventsText.types.CONVIVENCE).toBe('Convivencia');
  });

  it('formats the date of an event as day, month and year', () => {
    expect(eventsText.moment.singleDay('2030-05-11', '18:00', '20:00')).toBe(
      '11/05/2030, de 18:00 a 20:00',
    );
  });

  it('announces the status of the booking request of a new event', () => {
    expect(eventsText.create.sent('PENDING')).toContain(bookingsText.status.PENDING);
  });
});

describe('messageForEventFailure for a title with control characters', () => {
  it('says the title has invalid characters', () => {
    expect(
      messageForEventFailure({
        code: 'VALIDATION_FAILED',
        fieldErrors: [{ field: 'title', code: 'INVALID_FORMAT' }],
      }),
    ).toBe('El título contiene caracteres no válidos.');
  });

  it('names all four event types in Spanish', () => {
    expect(eventsText.types.EUCHARIST).toBe('Eucaristía');
    expect(eventsText.types.PASSAGE).toBe('Paso');
  });
});

describe('texts of the weekly series and the Passage', () => {
  it('asks for the end date when the server reports it missing', () => {
    expect(
      messageForEventFailure({
        code: 'VALIDATION_FAILED',
        fieldErrors: [{ field: 'recurrence.until', code: 'REQUIRED' }],
      }),
    ).toBe(eventsText.fieldErrors.RECURRENCE_UNTIL_REQUIRED);
  });

  it('tells the limit of a series is one year', () => {
    expect(eventsText.fieldErrors.RECURRENCE_TOO_LONG).toContain('un año');
  });

  it('formats the locked moment of an occurrence', () => {
    expect(eventsText.series.lockedMoment('2030-05-13', '18:00', '20:00')).toBe('13/05/2030, de 18:00 a 20:00');
  });

  it('names both scopes of an edit and of a deletion', () => {
    expect(eventsText.series.scope.OCCURRENCE).toBe('Solo esta');
    expect(eventsText.series.scope.SERIES).toBe('Esta y todas las futuras');
    expect(eventsText.series.deleteScope.OCCURRENCE).toBe('Solo esta');
    expect(eventsText.series.deleteScope.SERIES).toBe('Esta y todas las futuras');
  });

  it('explains the day of a Passage', () => {
    expect(eventsText.dayNotAllowed.PASSAGE).toContain('viernes o sábado');
  });
});
