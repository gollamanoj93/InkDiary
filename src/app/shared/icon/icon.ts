import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

/** Line icons drawn on a 24×24 grid, one or more path strings each. */
const ICONS = {
  plus: ['M12 5v14M5 12h14'],
  chevronLeft: ['M15 18l-6-6 6-6'],
  chevronRight: ['M9 18l6-6-6-6'],
  bell: ['M6 8a6 6 0 1 1 12 0c0 7 3 8 3 8H3s3-1 3-8', 'M10.3 21a1.9 1.9 0 0 0 3.4 0'],
  calendarClock: [
    'M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z',
    'M16 3v4M8 3v4M3 10h18',
    'M12 14v2.5l1.5 1',
  ],
  user: ['M8 8a4 4 0 1 0 8 0a4 4 0 1 0-8 0', 'M4 21c0-4 4-6 8-6s8 2 8 6'],
  userPlus: ['M6 8a4 4 0 1 0 8 0a4 4 0 1 0-8 0', 'M2 21c0-4 4-6 8-6 1.5 0 3 .3 4.3.9', 'M19 14v6M16 17h6'],
  x: ['M18 6L6 18M6 6l12 12'],
  trash: ['M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3'],
  pin: ['M12 17v5M9 3h6l-1 6 3 3v2H7v-2l3-3z'],
  menu: ['M4 6h16M4 12h16M4 18h16'],
  book: ['M4 4h11a3 3 0 0 1 3 3v13H7a3 3 0 0 1-3-3z', 'M4 17a3 3 0 0 1 3-3h11'],
  edit: ['M4 20h4L19 9l-4-4L4 16z'],
  scan: ['M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3', 'M4 12h16'],
  file: ['M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8z', 'M14 3v5h5'],
  share: ['M12 3v12', 'M8 7l4-4 4 4', 'M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-7'],
  download: ['M12 4v11', 'M7 10l5 5 5-5', 'M5 20h14'],
  camera: ['M4 8a2 2 0 0 1 2-2h2l2-2h4l2 2h2a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z', 'M9 13a3 3 0 1 0 6 0a3 3 0 1 0-6 0'],
  upload: ['M12 20V9', 'M7 14l5-5 5 5', 'M5 4h14'],
  rotateLeft: ['M3 4v5h5', 'M3.5 13a8.5 8.5 0 1 0 2.5-6.5L3 9'],
  rotateRight: ['M21 4v5h-5', 'M20.5 13a8.5 8.5 0 1 1-2.5-6.5L21 9'],
  link: ['M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1', 'M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1'],
  copy: ['M9 9h10v12H9z', 'M5 15V3h10'],
  check: ['M5 12l5 5 9-10'],
} satisfies Record<string, string[]>;

export type IconName = keyof typeof ICONS;

@Component({
  selector: 'app-icon',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg viewBox="0 0 24 24" aria-hidden="true">
      @for (d of paths(); track $index) {
        <path [attr.d]="d" />
      }
    </svg>
  `,
  styles: `
    :host { display: inline-flex; flex: none; }
    svg {
      width: var(--icon-size, 16px);
      height: var(--icon-size, 16px);
      fill: none;
      stroke: currentColor;
      stroke-width: 1.8;
      stroke-linecap: round;
      stroke-linejoin: round;
    }
  `,
})
export class Icon {
  readonly name = input.required<IconName>();
  protected readonly paths = computed(() => ICONS[this.name()]);
}
