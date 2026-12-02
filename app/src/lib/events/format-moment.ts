import { eventsText } from '@/i18n/es/events';

type Moment = { date: string; endDate?: string; startTime?: string; endTime?: string };

export function formatMoment(event: Moment): string {
  if (event.endDate) {
    return eventsText.moment.fullDays(event.date, event.endDate);
  }
  if (event.startTime && event.endTime) {
    return eventsText.moment.singleDay(event.date, event.startTime, event.endTime);
  }
  return eventsText.moment.dayOnly(event.date);
}
