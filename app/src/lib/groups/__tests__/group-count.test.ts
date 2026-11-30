import {
  decrementGroupCount,
  GROUP_COUNT_MAX,
  GROUP_COUNT_MIN,
  incrementGroupCount,
  INITIAL_GROUP_COUNT,
} from '../group-count';

describe('group count', () => {
  it('starts at the minimum of two groups', () => {
    expect(INITIAL_GROUP_COUNT).toBe(2);
    expect(GROUP_COUNT_MIN).toBe(2);
    expect(GROUP_COUNT_MAX).toBe(20);
  });

  it('adds and removes one group at a time', () => {
    expect(incrementGroupCount(2)).toBe(3);
    expect(decrementGroupCount(3)).toBe(2);
  });

  it('does not go below two groups', () => {
    expect(decrementGroupCount(2)).toBe(2);
  });

  it('does not go above twenty groups', () => {
    expect(incrementGroupCount(20)).toBe(20);
    expect(incrementGroupCount(19)).toBe(20);
  });
});
