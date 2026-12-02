export function formatPrice(euros: string): string {
  const [whole, decimals = ''] = euros.split('.');
  return `${whole},${decimals.padEnd(2, '0')} €`;
}
