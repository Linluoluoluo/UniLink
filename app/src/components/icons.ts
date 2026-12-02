/**
 * 全站统一的线性图标（24×24、1.8 描边、圆角端点），由 RecruitmentIcon 渲染。
 * 不再用 emoji 或 ◇ ◷ ⌖ ↻ 这类字符当图标：它们随字体变化、风格不统一，也无法跟随主题色。
 */
export const icons = {
  place: '<path d="M19 10c0 5-7 10-7 10S5 15 5 10a7 7 0 0 1 14 0Z"/><circle cx="12" cy="10" r="2.3"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.5 2"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  down: '<path d="m6 9 6 6 6-6"/>',
  up: '<path d="m6 15 6-6 6 6"/>',
  next: '<path d="m9 6 6 6-6 6"/>',
  back: '<path d="m15 6-6 6 6 6"/>',
  arrow: '<path d="M5 12h14m-6-6 6 6-6 6"/>',
  check: '<path d="m5 12.5 4.5 4.5L19 7.5"/>',
  refresh: '<path d="M20 12a8 8 0 0 1-14.3 4.9M4 12a8 8 0 0 1 14.3-4.9M18.5 3v4.5H14M5.5 21v-4.5H10"/>',
  edit: '<path d="M4 20h4L19 9l-4-4L4 16v4Z"/><path d="m13.5 6.5 4 4"/>',
  tag: '<path d="M3.5 12.5V4h8.5l9 9-8.5 8.5-9-9Z"/><circle cx="8" cy="8.5" r="1.4"/>',
  send: '<path d="M20.5 3.5 10 14M20.5 3.5 14 20.5l-4-6.5-6.5-4 17-6.5Z"/>',
  leaf: '<path d="M5 19C5 10 10 5 20 4c-1 10-6 15-15 15Zm0 0 7.5-7.5"/>',
  sparkle: '<path d="M10 3c0 4-2.5 6.5-6.5 6.5C7.5 9.5 10 12 10 16c0-4 2.5-6.5 6.5-6.5C12.5 9.5 10 7 10 3ZM18 13v6m-3-3h6M18 3v4m-2-2h4"/>',
  filters: '<path d="M4 6h4m5 0h7M8 3v6M4 12h9m5 0h2m-7-3v6M4 18h2m5 0h9M6 15v6"/>',
  sport: '<path d="M2 12h4l3-7 4 14 3-7h6"/>',
  meal: '<path d="M4 3v5a3 3 0 0 0 6 0V3M7 3v18m12-18c-2.3 2-4 5.8-4 9h4m0-9v18"/>',
  study: '<path d="M12 6a7 7 0 0 0-5-2H3v14h4a7 7 0 0 1 5 2 7 7 0 0 1 5-2h4V4h-4a7 7 0 0 0-5 2Zm0 0v14"/>',
  travel: '<rect x="4" y="4" width="16" height="13" rx="3"/><path d="M4 11h16m-13 6v3m10-3v3m-9-6h.1m7.9 0h.1"/>',
  leisure: '<rect x="4" y="7" width="16" height="13" rx="2"/><path d="M4 11h16M5 7l4-4m2 4 4-4m2 4 3-3"/>',
  campus: '<path d="m3 9 9-5 9 5-9 5-9-5Zm4 3v5c3 2.5 7 2.5 10 0v-5m4-3v6"/>',
  people: '<circle cx="9" cy="7" r="3"/><path d="M3 20v-2a5 5 0 0 1 5-5h2a5 5 0 0 1 5 5v2m1-16a3 3 0 0 1 0 6m2 3a4 4 0 0 1 3 4v3"/>',
  team: '<rect x="3" y="12" width="7" height="7" rx="1"/><circle cx="17" cy="16" r="4"/><path d="m12 3 4 6H8l4-6Z"/>',
  calendar: '<rect x="3" y="5" width="18" height="15" rx="2"/><path d="M7 3v4m10-4v4M3 10h18M7 14h2m3 0h2m3 0h1"/>',
  chat: '<path d="M20 11a8 8 0 0 1-11.5 7.2L4 20l1.8-4.5A8 8 0 1 1 20 11Z"/>',
  profile: '<circle cx="12" cy="7" r="3.5"/><path d="M5 20v-2a5 5 0 0 1 5-5h4a5 5 0 0 1 5 5v2"/>',
  search: '<circle cx="10.5" cy="10.5" r="6"/><path d="m15 15 5 5"/>',
  news: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M7 8h10M7 12h10M7 16h6"/>',
  heart: '<path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10Z"/>',
  bookmark: '<path d="M6 3h12v18l-6-4-6 4V3Z"/>',
  map: '<path d="m3 6 6-3 6 3 6-3v15l-6 3-6-3-6 3V6Z"/><path d="M9 3v15m6-12v15"/>',
} as const

export type IconName = keyof typeof icons
