import {
  EVENT_FORM_TYPES,
  dayNotAllowedKey,
  fieldsFor,
  findEventFormProblem,
  isWeekendEvent,
  toEventFormValues,
  toCreateInput,
  toUpdateInput,
  validateEventForm,
  type EventFormSelection,
  type EventFormValues,
} from '../event-form-rules';

const valid: EventFormValues = {
  type: 'WORD',
  title: 'Palabra',
  roomId: 'room-1',
  venueId: null,
  communityId: null,
  date: '2030-05-13',
  startTime: '18:00',
  endTime: '20:00',
  readings: 'Salmo 1',
  body: '',
  price: '',
  modality: 'ONE_DAY',
  participantIds: [],
  holderId: null,
  repeatUntil: null,
};

const eucharist: EventFormValues = {
  ...valid,
  type: 'EUCHARIST',
  title: 'Eucaristía',
  roomId: null,
  date: '2030-05-18',
  startTime: '19:00',
  endTime: '21:00',
  readings: '',
  participantIds: ['community-1', 'community-2'],
};

const convivence: EventFormValues = {
  ...valid,
  type: 'CONVIVENCE',
  title: 'Convivencia',
  roomId: null,
  date: '2030-05-19',
  startTime: '10:00',
  endTime: '18:00',
  readings: '',
  body: 'Traer comida',
  price: '15,50',
};

const weekend: EventFormValues = {
  ...convivence,
  modality: 'WEEKEND',
  date: '2030-05-18',
  startTime: '',
  endTime: '',
  venueId: 'venue-1',
};

describe('event form fields', () => {
  it('offers the Word, the Eucharist, the Convivence and the Passage', () => {
    expect(EVENT_FORM_TYPES).toEqual(['WORD', 'EUCHARIST', 'CONVIVENCE', 'PASSAGE']);
  });

  it('asks a Word for title, room, day, slot and readings', () => {
    expect(fieldsFor('WORD')).toEqual(['title', 'room', 'date', 'startTime', 'endTime', 'readings']);
  });

  it('does not ask a Word for a body or a price', () => {
    expect(fieldsFor('WORD')).not.toContain('body');
    expect(fieldsFor('WORD')).not.toContain('price');
  });
});

describe('validateEventForm for a Word', () => {
  it('accepts a complete Word on a weekday', () => {
    expect(validateEventForm(valid)).toBeNull();
  });

  it.each(['2030-05-13', '2030-05-14', '2030-05-15', '2030-05-16', '2030-05-17'])('accepts the weekday %s', (date) => {
    expect(validateEventForm({ ...valid, date })).toBeNull();
  });

  it.each(['2030-05-18', '2030-05-19'])('rejects the weekend day %s with the day code', (date) => {
    expect(validateEventForm({ ...valid, date })).toEqual({ field: 'date', code: 'DAY_NOT_ALLOWED' });
  });

  it.each(['Palabra', 'palabra', 'PALABRA', 'Penitencial', ' penitencial '])('accepts the title %s', (title) => {
    expect(validateEventForm({ ...valid, title })).toBeNull();
  });

  it('rejects another title with its code', () => {
    expect(validateEventForm({ ...valid, title: 'Misa' })).toEqual({ field: 'title', code: 'TITLE_NOT_ALLOWED' });
  });

  it('asks for a title when it is blank', () => {
    expect(validateEventForm({ ...valid, title: '   ' })).toEqual({ field: 'title', code: 'TITLE_REQUIRED' });
  });

  it('asks for a room', () => {
    expect(validateEventForm({ ...valid, roomId: null })).toEqual({ field: 'room', code: 'ROOM_REQUIRED' });
  });

  it('asks for the readings when blank', () => {
    expect(validateEventForm({ ...valid, readings: '  ' })).toEqual({ field: 'readings', code: 'READINGS_REQUIRED' });
  });

  it('rejects readings of more than 1000 characters', () => {
    expect(validateEventForm({ ...valid, readings: 'x'.repeat(1001) })).toEqual({
      field: 'readings',
      code: 'READINGS_TOO_LONG',
    });
  });

  it('accepts readings of exactly 1000 characters', () => {
    expect(validateEventForm({ ...valid, readings: 'x'.repeat(1000) })).toBeNull();
  });

  it('asks for a valid date', () => {
    expect(validateEventForm({ ...valid, date: '' })).toEqual({ field: 'date', code: 'INVALID_FORMAT' });
  });

  it('asks for a valid start time', () => {
    expect(validateEventForm({ ...valid, startTime: '' })).toEqual({ field: 'startTime', code: 'INVALID_FORMAT' });
  });

  it('asks for a valid end time', () => {
    expect(validateEventForm({ ...valid, endTime: '25:00' })).toEqual({ field: 'endTime', code: 'INVALID_FORMAT' });
  });

  it('asks for a community when the caller must choose one', () => {
    expect(validateEventForm(valid, { mustChooseCommunity: true })).toEqual({
      field: 'community',
      code: 'COMMUNITY_REQUIRED',
    });
  });

  it('accepts a chosen community', () => {
    expect(validateEventForm({ ...valid, communityId: 'community-1' }, { mustChooseCommunity: true })).toBeNull();
  });

  it('reports the first problem in the order of the form', () => {
    expect(validateEventForm({ ...valid, title: 'Misa', roomId: null, date: '2030-05-18' })).toEqual({
      field: 'title',
      code: 'TITLE_NOT_ALLOWED',
    });
  });
});

describe('event form payloads', () => {
  it('builds the creation payload of a Word with trimmed texts', () => {
    expect(toCreateInput({ ...valid, title: ' Palabra ', readings: ' Salmo 1 ' })).toEqual({
      type: 'WORD',
      title: 'Palabra',
      roomId: 'room-1',
      date: '2030-05-13',
      startTime: '18:00',
      endTime: '20:00',
      readings: 'Salmo 1',
    });
  });

  it('adds the chosen community to the creation payload', () => {
    expect(toCreateInput({ ...valid, communityId: 'community-1' }).communityId).toBe('community-1');
  });

  it('builds the update payload with the version read', () => {
    expect(toUpdateInput(valid, 3)).toEqual({
      version: 3,
      title: 'Palabra',
      roomId: 'room-1',
      date: '2030-05-13',
      startTime: '18:00',
      endTime: '20:00',
      readings: 'Salmo 1',
    });
  });
});

describe('event form fields by type', () => {
  it('asks a Eucharist for participants, an optional place, a day and a slot', () => {
    expect(fieldsFor('EUCHARIST')).toEqual([
      'title',
      'participants',
      'holder',
      'room',
      'venue',
      'date',
      'startTime',
      'endTime',
    ]);
  });

  it('asks a one-day Convivence for a modality, an optional place, a slot, a body and a price', () => {
    expect(fieldsFor('CONVIVENCE')).toEqual([
      'title',
      'modality',
      'room',
      'venue',
      'date',
      'startTime',
      'endTime',
      'body',
      'price',
    ]);
  });

  it('asks a weekend Convivence for a venue and no room or slot', () => {
    expect(fieldsFor('CONVIVENCE', 'WEEKEND')).toEqual(['title', 'modality', 'venue', 'date', 'body', 'price']);
  });

  it('does not ask a Eucharist for readings, a body or a price', () => {
    expect(fieldsFor('EUCHARIST')).not.toContain('readings');
    expect(fieldsFor('EUCHARIST')).not.toContain('body');
    expect(fieldsFor('EUCHARIST')).not.toContain('price');
  });
});

describe('validateEventForm for a Eucharist', () => {
  it('accepts a Eucharist on a Saturday without a place', () => {
    expect(validateEventForm(eucharist)).toBeNull();
  });

  it('accepts a Eucharist with a room or with a venue', () => {
    expect(validateEventForm({ ...eucharist, roomId: 'room-1' })).toBeNull();
    expect(validateEventForm({ ...eucharist, venueId: 'venue-1' })).toBeNull();
  });

  it.each(['2030-05-13', '2030-05-17', '2030-05-19'])('rejects the day %s with the day code', (date) => {
    expect(validateEventForm({ ...eucharist, date })).toEqual({ field: 'date', code: 'DAY_NOT_ALLOWED' });
  });

  it('accepts any non-blank title', () => {
    expect(validateEventForm({ ...eucharist, title: 'Misa de la comunidad' })).toBeNull();
    expect(validateEventForm({ ...eucharist, title: ' ' })).toEqual({ field: 'title', code: 'TITLE_REQUIRED' });
  });

  it('asks for at least one participant', () => {
    expect(validateEventForm({ ...eucharist, participantIds: [] })).toEqual({
      field: 'participants',
      code: 'PARTICIPANTS_REQUIRED',
    });
  });

  it('asks a moderator to keep their own community among the participants', () => {
    expect(
      validateEventForm({ ...eucharist, participantIds: ['community-2'] }, { ownCommunityId: 'community-1' }),
    ).toEqual({ field: 'participants', code: 'OWN_COMMUNITY_REQUIRED' });
  });

  it('accepts a moderator whose community participates', () => {
    expect(validateEventForm(eucharist, { ownCommunityId: 'community-1' })).toBeNull();
  });

  it('asks for a holder that participates', () => {
    expect(validateEventForm({ ...eucharist, roomId: 'room-1', holderId: 'community-3' })).toEqual({
      field: 'holder',
      code: 'HOLDER_NOT_PARTICIPANT',
    });
    expect(validateEventForm({ ...eucharist, roomId: 'room-1', holderId: 'community-2' })).toBeNull();
  });

  it('builds the creation payload with the participants and the room', () => {
    expect(toCreateInput({ ...eucharist, roomId: 'room-1' })).toEqual({
      type: 'EUCHARIST',
      title: 'Eucaristía',
      roomId: 'room-1',
      date: '2030-05-18',
      startTime: '19:00',
      endTime: '21:00',
      participantCommunityIds: ['community-1', 'community-2'],
    });
  });

  it('adds the chosen holder only when there is a place', () => {
    expect(toCreateInput({ ...eucharist, roomId: 'room-1', holderId: 'community-2' }).bookingCommunityId).toBe(
      'community-2',
    );
    expect(toCreateInput({ ...eucharist, holderId: 'community-2' }).bookingCommunityId).toBeUndefined();
  });

  it('builds the creation payload with a venue instead of a room', () => {
    const input = toCreateInput({ ...eucharist, venueId: 'venue-1' });

    expect(input.venueId).toBe('venue-1');
    expect(input.roomId).toBeUndefined();
  });

  it('builds the update payload with the participants', () => {
    expect(toUpdateInput({ ...eucharist, roomId: 'room-1' }, 2)).toEqual({
      version: 2,
      title: 'Eucaristía',
      roomId: 'room-1',
      date: '2030-05-18',
      startTime: '19:00',
      endTime: '21:00',
      participantCommunityIds: ['community-1', 'community-2'],
    });
  });
});

describe('validateEventForm for a Convivence', () => {
  it('accepts a one-day Convivence on a Sunday without a place', () => {
    expect(validateEventForm(convivence)).toBeNull();
  });

  it('accepts a one-day Convivence with a room or a venue', () => {
    expect(validateEventForm({ ...convivence, roomId: 'room-1' })).toBeNull();
    expect(validateEventForm({ ...convivence, venueId: 'venue-1' })).toBeNull();
  });

  it.each(['2030-05-13', '2030-05-18'])('rejects the one-day Convivence on %s', (date) => {
    expect(validateEventForm({ ...convivence, date })).toEqual({ field: 'date', code: 'DAY_NOT_ALLOWED' });
  });

  it('accepts a weekend Convivence that starts on a Saturday in a venue', () => {
    expect(validateEventForm(weekend)).toBeNull();
  });

  it('rejects a weekend Convivence that does not start on a Saturday', () => {
    expect(validateEventForm({ ...weekend, date: '2030-05-19' })).toEqual({ field: 'date', code: 'DAY_NOT_ALLOWED' });
  });

  it('asks a weekend Convivence for a venue', () => {
    expect(validateEventForm({ ...weekend, venueId: null })).toEqual({ field: 'venue', code: 'PLACE_REQUIRED' });
  });

  it('ignores the slot of a weekend Convivence', () => {
    expect(validateEventForm({ ...weekend, startTime: 'x', endTime: 'y' })).toBeNull();
  });

  it('asks for a body', () => {
    expect(validateEventForm({ ...convivence, body: '  ' })).toEqual({ field: 'body', code: 'BODY_REQUIRED' });
  });

  it('rejects a body of more than 2000 characters and accepts exactly 2000', () => {
    expect(validateEventForm({ ...convivence, body: 'x'.repeat(2001) })).toEqual({
      field: 'body',
      code: 'BODY_TOO_LONG',
    });
    expect(validateEventForm({ ...convivence, body: 'x'.repeat(2000) })).toBeNull();
  });

  it('asks for a price', () => {
    expect(validateEventForm({ ...convivence, price: ' ' })).toEqual({ field: 'price', code: 'PRICE_REQUIRED' });
  });

  it.each(['-1', '15.005', 'abc', '100000'])('rejects the price %s', (price) => {
    expect(validateEventForm({ ...convivence, price })).toEqual({ field: 'price', code: 'PRICE_INVALID' });
  });

  it.each(['0', '15', '15,50', '99999.99'])('accepts the price %s', (price) => {
    expect(validateEventForm({ ...convivence, price })).toBeNull();
  });

  it('builds the one-day creation payload with the body and the normalized price', () => {
    expect(toCreateInput({ ...convivence, roomId: 'room-1' })).toEqual({
      type: 'CONVIVENCE',
      title: 'Convivencia',
      roomId: 'room-1',
      date: '2030-05-19',
      startTime: '10:00',
      endTime: '18:00',
      body: 'Traer comida',
      price: '15.50',
    });
  });

  it('builds the weekend creation payload with the following Sunday and no times', () => {
    expect(toCreateInput(weekend)).toEqual({
      type: 'CONVIVENCE',
      title: 'Convivencia',
      venueId: 'venue-1',
      date: '2030-05-18',
      endDate: '2030-05-19',
      body: 'Traer comida',
      price: '15.50',
    });
  });

  it('moves the end of a weekend across the end of the month', () => {
    expect(toCreateInput({ ...weekend, date: '2032-01-31' }).endDate).toBe('2032-02-01');
  });

  it('builds the weekend update payload with the version read', () => {
    expect(toUpdateInput(weekend, 4)).toEqual({
      version: 4,
      title: 'Convivencia',
      venueId: 'venue-1',
      date: '2030-05-18',
      endDate: '2030-05-19',
      body: 'Traer comida',
      price: '15.50',
    });
  });
});

const passage: EventFormValues = {
  ...valid,
  type: 'PASSAGE',
  title: 'Paso',
  roomId: null,
  venueId: 'hotel-1',
  date: '2030-05-17',
  startTime: '',
  endTime: '',
  readings: '',
};

describe('event form fields for a Passage', () => {
  it('asks only for a title, a hotel and the first day', () => {
    expect(fieldsFor('PASSAGE')).toEqual(['title', 'venue', 'date']);
  });
});

describe('validateEventForm for a Passage', () => {
  it.each(['2030-05-17', '2030-05-18'])('accepts a weekend starting on the %s', (date) => {
    expect(validateEventForm({ ...passage, date })).toBeNull();
  });

  it.each(['2030-05-13', '2030-05-16', '2030-05-19'])('rejects a start on the %s with the day code', (date) => {
    expect(validateEventForm({ ...passage, date })).toEqual({ field: 'date', code: 'DAY_NOT_ALLOWED' });
  });

  it('asks for a hotel', () => {
    expect(validateEventForm({ ...passage, venueId: null })).toEqual({ field: 'venue', code: 'PLACE_REQUIRED' });
  });

  it('asks for a title', () => {
    expect(validateEventForm({ ...passage, title: ' ' })).toEqual({ field: 'title', code: 'TITLE_REQUIRED' });
  });

  it('accepts any non-blank title', () => {
    expect(validateEventForm({ ...passage, title: 'Paso de comunidades' })).toBeNull();
  });

  it('ignores the slot because a Passage lasts whole days', () => {
    expect(validateEventForm({ ...passage, startTime: 'x', endTime: 'y' })).toBeNull();
  });

  it('rejects a malformed date', () => {
    expect(validateEventForm({ ...passage, date: '17/05/2030' })).toEqual({ field: 'date', code: 'INVALID_FORMAT' });
  });

  it('builds a creation payload ending on the Sunday that follows a Friday', () => {
    expect(toCreateInput(passage)).toEqual({
      type: 'PASSAGE',
      title: 'Paso',
      venueId: 'hotel-1',
      date: '2030-05-17',
      endDate: '2030-05-19',
    });
  });

  it('builds a creation payload ending on the day after a Saturday', () => {
    expect(toCreateInput({ ...passage, date: '2030-05-18' }).endDate).toBe('2030-05-19');
  });

  it('moves the end across the end of the month', () => {
    expect(toCreateInput({ ...passage, date: '2032-01-30' }).endDate).toBe('2032-02-01');
  });

  it('builds the update payload with the version read and no content', () => {
    expect(toUpdateInput(passage, 2)).toEqual({
      version: 2,
      title: 'Paso',
      venueId: 'hotel-1',
      date: '2030-05-17',
      endDate: '2030-05-19',
    });
  });
});

describe('validateEventForm for a weekly Word', () => {
  const weekly = { ...valid, repeatUntil: '2030-07-01' };

  it('accepts a Word that repeats until a later date', () => {
    expect(validateEventForm(weekly)).toBeNull();
  });

  it('accepts a Word that does not repeat', () => {
    expect(validateEventForm({ ...valid, repeatUntil: null })).toBeNull();
  });

  it('asks for the end date when the repetition is on and the field is blank or malformed', () => {
    expect(validateEventForm({ ...valid, repeatUntil: '' })).toEqual({
      field: 'repeatUntil',
      code: 'RECURRENCE_UNTIL_REQUIRED',
    });
    expect(validateEventForm({ ...valid, repeatUntil: '01/07/2030' })).toEqual({
      field: 'repeatUntil',
      code: 'RECURRENCE_UNTIL_REQUIRED',
    });
  });

  it('rejects an end date before the first day', () => {
    expect(validateEventForm({ ...valid, repeatUntil: '2030-05-12' })).toEqual({
      field: 'repeatUntil',
      code: 'RECURRENCE_UNTIL_BEFORE_DATE',
    });
  });

  it('accepts exactly one year after the first day and rejects one day more', () => {
    expect(validateEventForm({ ...valid, repeatUntil: '2031-05-13' })).toBeNull();
    expect(validateEventForm({ ...valid, repeatUntil: '2031-05-14' })).toEqual({
      field: 'repeatUntil',
      code: 'RECURRENCE_TOO_LONG',
    });
  });

  it('keeps the limit to the last day of February after a leap day', () => {
    const leapDay = { ...valid, date: '2028-02-29', startTime: '18:00' };

    expect(validateEventForm({ ...leapDay, repeatUntil: '2029-02-28' })).toBeNull();
    expect(validateEventForm({ ...leapDay, repeatUntil: '2029-03-01' })).toEqual({
      field: 'repeatUntil',
      code: 'RECURRENCE_TOO_LONG',
    });
  });

  it('checks the other fields first', () => {
    expect(validateEventForm({ ...weekly, readings: '' })).toEqual({ field: 'readings', code: 'READINGS_REQUIRED' });
  });

  it('adds the recurrence to the creation payload', () => {
    expect(toCreateInput(weekly).recurrence).toEqual({ until: '2030-07-01' });
  });

  it('adds no recurrence when the Word does not repeat', () => {
    expect(toCreateInput(valid)).not.toHaveProperty('recurrence');
  });

  it('never adds the recurrence to an update payload', () => {
    expect(toUpdateInput(weekly, 1)).not.toHaveProperty('recurrence');
  });
});

const selection: EventFormSelection = {
  type: 'WORD',
  title: 'Palabra',
  placeKind: 'NONE',
  roomId: 'room-1',
  venueId: 'venue-1',
  communityId: null,
  date: '2030-05-13',
  startTime: '18:00',
  endTime: '20:00',
  readings: 'Salmo 1',
  body: '',
  price: '',
  modality: 'ONE_DAY',
  participantIds: [],
  holderId: null,
  repeats: false,
  repeatUntil: '',
  editing: false,
};

describe('toEventFormValues', () => {
  it('uses the room and drops the venue for a Word whatever the place kind', () => {
    const values = toEventFormValues({ ...selection, placeKind: 'VENUE' });

    expect(values.roomId).toBe('room-1');
    expect(values.venueId).toBeNull();
  });

  it('uses the room for a one-day event with a room chosen', () => {
    const values = toEventFormValues({ ...selection, type: 'EUCHARIST', placeKind: 'ROOM' });

    expect(values.roomId).toBe('room-1');
    expect(values.venueId).toBeNull();
  });

  it('uses the venue for a one-day event with a venue chosen', () => {
    const values = toEventFormValues({ ...selection, type: 'CONVIVENCE', placeKind: 'VENUE' });

    expect(values.roomId).toBeNull();
    expect(values.venueId).toBe('venue-1');
  });

  it('uses only the venue for a weekend event', () => {
    const values = toEventFormValues({ ...selection, type: 'CONVIVENCE', modality: 'WEEKEND', placeKind: 'ROOM' });

    expect(values.roomId).toBeNull();
    expect(values.venueId).toBe('venue-1');
  });

  it('uses neither place when a one-day event has none chosen', () => {
    const values = toEventFormValues({ ...selection, type: 'EUCHARIST', placeKind: 'NONE' });

    expect(values.roomId).toBeNull();
    expect(values.venueId).toBeNull();
  });

  it('keeps the repeat date only for a repeating Word that is being created', () => {
    expect(toEventFormValues({ ...selection, repeats: true, repeatUntil: '2030-06-13' }).repeatUntil).toBe('2030-06-13');
    expect(toEventFormValues({ ...selection, repeats: false, repeatUntil: '2030-06-13' }).repeatUntil).toBeNull();
    expect(toEventFormValues({ ...selection, repeats: true, editing: true, repeatUntil: '2030-06-13' }).repeatUntil).toBeNull();
    expect(
      toEventFormValues({ ...selection, type: 'EUCHARIST', repeats: true, repeatUntil: '2030-06-13' }).repeatUntil,
    ).toBeNull();
  });
});

describe('isWeekendEvent', () => {
  it('is true for a Passage and a weekend Convivence only', () => {
    expect(isWeekendEvent('PASSAGE', 'ONE_DAY')).toBe(true);
    expect(isWeekendEvent('CONVIVENCE', 'WEEKEND')).toBe(true);
    expect(isWeekendEvent('CONVIVENCE', 'ONE_DAY')).toBe(false);
    expect(isWeekendEvent('WORD', 'WEEKEND')).toBe(false);
  });
});

describe('findEventFormProblem', () => {
  it('asks for a room when a one-day event chose a room and none is selected', () => {
    const problem = findEventFormProblem(
      { ...selection, type: 'EUCHARIST', title: 'Eucaristía', placeKind: 'ROOM', roomId: null, participantIds: ['c1'] },
      { mustChooseCommunity: false, lockedCommunityId: null },
    );

    expect(problem).toEqual({ field: 'room', code: 'ROOM_REQUIRED' });
  });

  it('asks for a venue when a one-day event chose a venue and none is selected', () => {
    const problem = findEventFormProblem(
      { ...selection, type: 'CONVIVENCE', title: 'Convivencia', placeKind: 'VENUE', venueId: null },
      { mustChooseCommunity: false, lockedCommunityId: null },
    );

    expect(problem).toEqual({ field: 'venue', code: 'PLACE_REQUIRED' });
  });

  it('asks for the community an administrator acts for when creating', () => {
    const problem = findEventFormProblem(selection, { mustChooseCommunity: true, lockedCommunityId: null });

    expect(problem).toEqual({ field: 'community', code: 'COMMUNITY_REQUIRED' });
  });

  it('requires the own community among the participants of a moderator Eucharist', () => {
    const problem = findEventFormProblem(
      {
        ...selection,
        type: 'EUCHARIST',
        title: 'Eucaristía',
        date: '2030-05-18',
        roomId: null,
        participantIds: ['c2'],
      },
      { mustChooseCommunity: false, lockedCommunityId: 'c1' },
    );

    expect(problem).toEqual({ field: 'participants', code: 'OWN_COMMUNITY_REQUIRED' });
  });

  it('accepts a complete selection', () => {
    expect(findEventFormProblem(selection, { mustChooseCommunity: false, lockedCommunityId: null })).toBeNull();
  });
});

describe('dayNotAllowedKey', () => {
  it('names the weekend rule for a weekend Convivence and the type otherwise', () => {
    expect(dayNotAllowedKey('CONVIVENCE', 'WEEKEND')).toBe('WEEKEND');
    expect(dayNotAllowedKey('CONVIVENCE', 'ONE_DAY')).toBe('CONVIVENCE');
    expect(dayNotAllowedKey('WORD', 'ONE_DAY')).toBe('WORD');
    expect(dayNotAllowedKey('EUCHARIST', 'ONE_DAY')).toBe('EUCHARIST');
    expect(dayNotAllowedKey('PASSAGE', 'ONE_DAY')).toBe('PASSAGE');
  });
});
