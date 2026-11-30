export const GROUP_COUNT_MIN = 2;
export const GROUP_COUNT_MAX = 20;
export const INITIAL_GROUP_COUNT = GROUP_COUNT_MIN;

export function incrementGroupCount(count: number): number {
  return Math.min(count + 1, GROUP_COUNT_MAX);
}

export function decrementGroupCount(count: number): number {
  return Math.max(count - 1, GROUP_COUNT_MIN);
}
