/* Instants from the API are UTC; the shop shows them in Turkish time (docs/api-conventions.md). */

const day = new Intl.DateTimeFormat('tr-TR', { dateStyle: 'long', timeZone: 'Europe/Istanbul' });

const dayAndTime = new Intl.DateTimeFormat('tr-TR', {
  dateStyle: 'long',
  timeStyle: 'short',
  timeZone: 'Europe/Istanbul',
});

/** `16 Aralık 2026`. Also takes a plain day such as `2026-12-16`. */
export const formatDate = (instant: string): string => day.format(new Date(instant));

const shortDay = new Intl.DateTimeFormat('tr-TR', {
  day: 'numeric',
  month: 'short',
  timeZone: 'Europe/Istanbul',
});

/** `16 Ara`, where the year goes without saying. */
export const formatShortDate = (instant: string): string => shortDay.format(new Date(instant));

/** The day and the time of day. */
export const formatDateTime = (instant: string): string => dayAndTime.format(new Date(instant));
