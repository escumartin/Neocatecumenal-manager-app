type WebNavigator = { share?: unknown };

export function isShareAvailable(
  os: string,
  webNavigator: WebNavigator | undefined = typeof navigator === 'undefined' ? undefined : navigator,
): boolean {
  return os !== 'web' || typeof webNavigator?.share === 'function';
}
