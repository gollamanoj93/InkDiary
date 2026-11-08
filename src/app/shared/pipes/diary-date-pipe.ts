import { Pipe, PipeTransform } from '@angular/core';
import { DateKey, DateStyle, formatKey, isDateKey } from '../../core/date-utils';

/** Formats a YYYY-MM-DD diary key, e.g. `{{ key | diaryDate: 'long' }}` → "26 October 2026". */
@Pipe({ name: 'diaryDate' })
export class DiaryDatePipe implements PipeTransform {
  transform(value: DateKey | null | undefined, style: DateStyle = 'short'): string {
    return isDateKey(value) ? formatKey(value, style) : '';
  }
}
