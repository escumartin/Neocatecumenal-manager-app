const PRICE_PATTERN = /^\d{1,5}([.,]\d{1,2})?$/;

export function parsePrice(input: string): string | null {
  const text = input.trim();
  if (!PRICE_PATTERN.test(text)) {
    return null;
  }
  const [whole, decimals = ''] = text.replace(',', '.').split('.');
  return `${whole}.${decimals.padEnd(2, '0')}`;
}
