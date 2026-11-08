import { Pipe, PipeTransform } from '@angular/core';

/** "Dr. Meera Iyer" → "MI"; skips words that don't start with a letter. */
@Pipe({ name: 'initials' })
export class InitialsPipe implements PipeTransform {
  transform(name: string | null | undefined): string {
    const words = (name ?? '').trim().split(/\s+/).filter((w) => /^[A-Za-z]/.test(w) && !/^(dr|mr|mrs|ms)\.?$/i.test(w));
    return words.slice(0, 2).map((w) => w[0].toUpperCase()).join('') || '?';
  }
}
