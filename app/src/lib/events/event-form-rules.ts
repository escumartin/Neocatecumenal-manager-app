import type { CreateEventInput, EventType, UpdateEventInput } from '@/lib/api/events-api';
import { firstInvalidSlotField, isDate } from '@/lib/bookings/validation';
import { parsePrice } from '@/lib/events/price';

export const EVENT_FORM_TYPES: EventType[] = ['WORD', 'EUCHARIST', 'CONVIVENCE', 'PASSAGE'];

export type EventModality = 'ONE_DAY' | 'WEEKEND';

export type EventFormField =
  | 'title'
  | 'modality'
  | 'participants'
  | 'holder'
  | 'room'
  | 'venue'
  | 'date'
  | 'startTime'
  | 'endTime'
  | 'readings'
  | 'body'
  | 'price';
export type EventFormProblemField = EventFormField | 'community' | 'repeatUntil';

export type EventFormValues = {
  type: EventType;
  title: string;
  roomId: string | null;
  venueId: string | null;
  communityId: string | null;
  date: string;
  startTime: string;
  endTime: string;
  readings: string;
  body: string;
  price: string;
  modality: EventModality;
  participantIds: string[];
  holderId: string | null;
  repeatUntil: string | null;
};

export type EventFormProblem = { field: EventFormProblemField; code: string };

export type EventFormOptions = { mustChooseCommunity?: boolean; ownCommunityId?: string };

export type EventPlaceKind = 'NONE' | 'ROOM' | 'VENUE';

export type EventFormSelection = Omit<EventFormValues, 'repeatUntil'> & {
  placeKind: EventPlaceKind;
  repeats: boolean;
  repeatUntil: string;
  editing: boolean;
};

export type EventFormContext = { mustChooseCommunity: boolean; lockedCommunityId: string | null };

const READINGS_MAX_LENGTH = 1000;
const BODY_MAX_LENGTH = 2000;
const WORD_TITLES = ['palabra', 'penitencial'];
const WORD_WEEKDAYS = [1, 2, 3, 4, 5];
const SATURDAY = 6;
const FRIDAY = 5;
const PASSAGE_WEEKDAYS = [FRIDAY, SATURDAY];
const SUNDAY = 0;

const FIELDS: Record<EventType, EventFormField[]> = {
  WORD: ['title', 'room', 'date', 'startTime', 'endTime', 'readings'],
  EUCHARIST: ['title', 'participants', 'holder', 'room', 'venue', 'date', 'startTime', 'endTime'],
  CONVIVENCE: ['title', 'modality', 'room', 'venue', 'date', 'startTime', 'endTime', 'body', 'price'],
  PASSAGE: ['title', 'venue', 'date'],
};

const WEEKEND_CONVIVENCE_FIELDS: EventFormField[] = ['title', 'modality', 'venue', 'date', 'body', 'price'];

export function isWeekendEvent(type: EventType, modality: EventModality): boolean {
  return type === 'PASSAGE' || (type === 'CONVIVENCE' && modality === 'WEEKEND');
}

export function dayNotAllowedKey(type: EventType, modality: EventModality): EventType | 'WEEKEND' {
  return type === 'CONVIVENCE' && modality === 'WEEKEND' ? 'WEEKEND' : type;
}

export function toEventFormValues(selection: EventFormSelection): EventFormValues {
  const { placeKind, repeats, repeatUntil, editing, ...values } = selection;
  const weekend = isWeekendEvent(values.type, values.modality);
  const usesRoom = values.type === 'WORD' || (placeKind === 'ROOM' && !weekend);
  const usesVenue = weekend || (values.type !== 'WORD' && placeKind === 'VENUE');
  return {
    ...values,
    roomId: usesRoom ? values.roomId : null,
    venueId: usesVenue ? values.venueId : null,
    repeatUntil: values.type === 'WORD' && repeats && !editing ? repeatUntil : null,
  };
}

export function findEventFormProblem(
  selection: EventFormSelection,
  { mustChooseCommunity, lockedCommunityId }: EventFormContext,
): EventFormProblem | null {
  const { type, placeKind, roomId, venueId, modality } = selection;
  const oneDayEvent = type !== 'WORD' && !isWeekendEvent(type, modality);
  if (oneDayEvent && placeKind === 'ROOM' && roomId === null) {
    return { field: 'room', code: 'ROOM_REQUIRED' };
  }
  if (oneDayEvent && placeKind === 'VENUE' && venueId === null) {
    return { field: 'venue', code: 'PLACE_REQUIRED' };
  }
  return validateEventForm(toEventFormValues(selection), {
    mustChooseCommunity,
    ...(lockedCommunityId !== null && type === 'EUCHARIST' ? { ownCommunityId: lockedCommunityId } : {}),
  });
}

export function fieldsFor(type: EventType, modality: EventModality = 'ONE_DAY'): EventFormField[] {
  return type === 'CONVIVENCE' && modality === 'WEEKEND' ? WEEKEND_CONVIVENCE_FIELDS : FIELDS[type];
}

function weekdayOf(date: string): number {
  const [year, month, day] = date.split('-').map(Number);
  return new Date(Date.UTC(year, month - 1, day)).getUTCDay();
}

function addDays(date: string, days: number): string {
  const [year, month, day] = date.split('-').map(Number);
  return new Date(Date.UTC(year, month - 1, day + days)).toISOString().slice(0, 10);
}

function followingSunday(date: string): string {
  return addDays(date, (7 - weekdayOf(date)) % 7 || 7);
}

function isWeekend(values: EventFormValues): boolean {
  return isWeekendEvent(values.type, values.modality);
}

function placeProblem(values: EventFormValues): EventFormProblem | null {
  if (values.type === 'WORD' && values.roomId === null) {
    return { field: 'room', code: 'ROOM_REQUIRED' };
  }
  if (isWeekend(values) && values.venueId === null) {
    return { field: 'venue', code: 'PLACE_REQUIRED' };
  }
  return null;
}

function dayProblem(values: EventFormValues): EventFormProblem | null {
  const weekday = weekdayOf(values.date.trim());
  const allowed =
    values.type === 'WORD'
      ? WORD_WEEKDAYS.includes(weekday)
      : values.type === 'EUCHARIST'
        ? weekday === SATURDAY
        : values.type === 'PASSAGE'
          ? PASSAGE_WEEKDAYS.includes(weekday)
          : weekday === (isWeekend(values) ? SATURDAY : SUNDAY);
  return allowed ? null : { field: 'date', code: 'DAY_NOT_ALLOWED' };
}

function participantsProblem(values: EventFormValues, options: EventFormOptions): EventFormProblem | null {
  if (values.participantIds.length === 0) {
    return { field: 'participants', code: 'PARTICIPANTS_REQUIRED' };
  }
  if (options.ownCommunityId && !values.participantIds.includes(options.ownCommunityId)) {
    return { field: 'participants', code: 'OWN_COMMUNITY_REQUIRED' };
  }
  if (values.holderId !== null && !values.participantIds.includes(values.holderId)) {
    return { field: 'holder', code: 'HOLDER_NOT_PARTICIPANT' };
  }
  return null;
}

function contentProblem(values: EventFormValues, options: EventFormOptions): EventFormProblem | null {
  switch (values.type) {
    case 'WORD': {
      const readings = values.readings.trim();
      if (readings.length === 0) {
        return { field: 'readings', code: 'READINGS_REQUIRED' };
      }
      return readings.length > READINGS_MAX_LENGTH ? { field: 'readings', code: 'READINGS_TOO_LONG' } : null;
    }
    case 'EUCHARIST':
      return participantsProblem(values, options);
    case 'CONVIVENCE': {
      const body = values.body.trim();
      if (body.length === 0) {
        return { field: 'body', code: 'BODY_REQUIRED' };
      }
      if (body.length > BODY_MAX_LENGTH) {
        return { field: 'body', code: 'BODY_TOO_LONG' };
      }
      if (values.price.trim().length === 0) {
        return { field: 'price', code: 'PRICE_REQUIRED' };
      }
      return parsePrice(values.price) === null ? { field: 'price', code: 'PRICE_INVALID' } : null;
    }
    default:
      return null;
  }
}

function repetitionProblem(values: EventFormValues): EventFormProblem | null {
  if (values.type !== 'WORD' || values.repeatUntil === null) {
    return null;
  }
  const until = values.repeatUntil.trim();
  const date = values.date.trim();
  if (!isDate(until)) {
    return { field: 'repeatUntil', code: 'RECURRENCE_UNTIL_REQUIRED' };
  }
  if (until < date) {
    return { field: 'repeatUntil', code: 'RECURRENCE_UNTIL_BEFORE_DATE' };
  }
  return until > oneYearAfter(date) ? { field: 'repeatUntil', code: 'RECURRENCE_TOO_LONG' } : null;
}

function oneYearAfter(date: string): string {
  const [year, month, day] = date.split('-').map(Number);
  const sameDay = new Date(Date.UTC(year + 1, month - 1, day));
  const lastDay = new Date(Date.UTC(year + 1, month, 0));
  return (sameDay.getUTCMonth() === month - 1 ? sameDay : lastDay).toISOString().slice(0, 10);
}

export function validateEventForm(values: EventFormValues, options: EventFormOptions = {}): EventFormProblem | null {
  const title = values.title.trim();
  if (title.length === 0) {
    return { field: 'title', code: 'TITLE_REQUIRED' };
  }
  if (values.type === 'WORD' && !WORD_TITLES.includes(title.toLowerCase())) {
    return { field: 'title', code: 'TITLE_NOT_ALLOWED' };
  }
  const place = placeProblem(values);
  if (place !== null) {
    return place;
  }
  if (options.mustChooseCommunity && values.communityId === null) {
    return { field: 'community', code: 'COMMUNITY_REQUIRED' };
  }
  const slotField = isWeekend(values)
    ? isDate(values.date)
      ? null
      : 'date'
    : firstInvalidSlotField(values);
  if (slotField !== null) {
    return { field: slotField, code: 'INVALID_FORMAT' };
  }
  return dayProblem(values) ?? contentProblem(values, options) ?? repetitionProblem(values);
}

function placeFields(values: EventFormValues): { roomId?: string; venueId?: string } {
  if (values.venueId !== null && values.type !== 'WORD') {
    return { venueId: values.venueId };
  }
  return values.roomId !== null ? { roomId: values.roomId } : {};
}

function scheduleFields(values: EventFormValues): { date: string; endDate?: string; startTime?: string; endTime?: string } {
  const date = values.date.trim();
  return isWeekend(values)
    ? { date, endDate: values.type === 'PASSAGE' ? followingSunday(date) : addDays(date, 1) }
    : { date, startTime: values.startTime.trim(), endTime: values.endTime.trim() };
}

function contentFields(values: EventFormValues): {
  readings?: string;
  body?: string;
  price?: string;
  participantCommunityIds?: string[];
} {
  switch (values.type) {
    case 'WORD':
      return { readings: values.readings.trim() };
    case 'CONVIVENCE':
      return { body: values.body.trim(), price: parsePrice(values.price) ?? values.price.trim() };
    case 'EUCHARIST':
      return { participantCommunityIds: values.participantIds };
    default:
      return {};
  }
}

export function toCreateInput(values: EventFormValues): CreateEventInput {
  const hasPlace = values.roomId !== null || values.venueId !== null;
  return {
    type: values.type,
    title: values.title.trim(),
    ...placeFields(values),
    ...scheduleFields(values),
    ...contentFields(values),
    ...(values.type === 'EUCHARIST' && hasPlace && values.holderId ? { bookingCommunityId: values.holderId } : {}),
    ...(values.communityId ? { communityId: values.communityId } : {}),
    ...(values.type === 'WORD' && values.repeatUntil !== null ? { recurrence: { until: values.repeatUntil.trim() } } : {}),
  };
}

export function toUpdateInput(values: EventFormValues, version: number): UpdateEventInput {
  return {
    version,
    title: values.title.trim(),
    ...placeFields(values),
    ...scheduleFields(values),
    ...contentFields(values),
  };
}
