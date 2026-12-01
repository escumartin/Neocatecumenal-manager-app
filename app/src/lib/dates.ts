function twoDigits(value: number): string {
  return String(value).padStart(2, '0');
}

export function localDateOf(instant: string): string {
  const date = new Date(instant);
  return `${twoDigits(date.getDate())}/${twoDigits(date.getMonth() + 1)}/${date.getFullYear()}`;
}

export function utcDateOf(instant: string): string {
  const date = new Date(instant);
  return `${twoDigits(date.getUTCDate())}/${twoDigits(date.getUTCMonth() + 1)}/${date.getUTCFullYear()}`;
}
