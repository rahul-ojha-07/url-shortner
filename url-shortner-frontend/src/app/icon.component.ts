import { Component, Input } from '@angular/core';

const paths = {
  link: 'M10 13a4.6 4.6 0 0 0 7 .4l3-3a4.6 4.6 0 0 0-6.5-6.5l-1.7 1.7M14 11a4.6 4.6 0 0 0-7-.4l-3 3a4.6 4.6 0 0 0 6.5 6.5l1.7-1.7',
  chart: 'M4 20V12M10 20V4M16 20v-9M22 20V7',
  dashboard: 'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
  moon: 'M21 13A9 9 0 1 1 11 3a7 7 0 0 0 10 10Z',
  sun: 'M17 12a5 5 0 1 1-10 0 5 5 0 0 1 10 0M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1.5 1.5m11 11L19 19M5 19l1.5-1.5m11-11L19 5',
  paste: 'M9 5H6a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-3M9 3h6v4H9zM9 12h6M9 16h4',
  calendar: 'M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2ZM3 10h18M8 3v4m8-4v4M7 14h.2m4.8 0h.2m4.8 0h.2M7 17h.2m4.8 0h.2',
  arrow: 'M4 12h16m-7-7 7 7-7 7',
  qr: 'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h3v3h4m0-3v.1M14 18v3m4 0h3',
  tag: 'M3 4v8l9 9 9-9-9-9H4ZM8 8h.2',
  down: 'M6 9l6 6 6-6'
};

@Component({
  selector: 'app-icon',
  standalone: true,
  template: `<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor"
    stroke-width="1.9" stroke-linejoin="round" stroke-linecap="round">
    <path [attr.d]="icons[name]"/>
  </svg>`
})
export class IconComponent {
  @Input({ required: true }) name!: keyof typeof paths;
  readonly icons = paths;
}
