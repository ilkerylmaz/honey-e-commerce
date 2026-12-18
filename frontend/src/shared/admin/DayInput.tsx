import { useState } from 'react';
import type { FieldControlProps } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { isDay } from './day-param';

type DayInputProps = FieldControlProps & {
  value: string;
  min?: string;
  max?: string;
  onDay: (day: string) => void;
};

/** Reports whole days only: while a year is typed, the browser already offers dates like 0202. */
export function DayInput({ value, min, max, onDay, ...control }: DayInputProps) {
  const [draft, setDraft] = useState(value);
  const [shown, setShown] = useState(value);
  // The filter changed elsewhere, such as by "back" or "clear".
  if (shown !== value) {
    setShown(value);
    setDraft(value);
  }

  return (
    <Input
      {...control}
      type="date"
      value={draft}
      min={min || undefined}
      max={max || undefined}
      onChange={(event) => {
        const day = event.target.value;
        setDraft(day);
        if (day !== value && (day === '' || isDay(day))) {
          onDay(day);
        }
      }}
    />
  );
}
