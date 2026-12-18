const DAY = /^[1-9]\d{3}-\d{2}-\d{2}$/;

/** A whole day such as `2026-12-18`. A year that is still being typed (`0202`) is none. */
export const isDay = (value: string): boolean =>
  DAY.test(value) && !Number.isNaN(Date.parse(value));

/** The day in an address; '' if there is none. */
export const readDay = (value: string | null): string => (value && isDay(value) ? value : '');
