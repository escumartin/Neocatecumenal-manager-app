const { readFileSync } = jest.requireActual('fs');
const css: string = readFileSync('src/lib/theme/web-tabs.css', 'utf8');

function rule(selector: string): string {
  const start = css.indexOf(selector);
  expect(start).toBeGreaterThanOrEqual(0);
  return css.slice(start, css.indexOf('}', start));
}

describe('web tab bar styles', () => {
  it('uses only design tokens for colours', () => {
    expect(css).not.toMatch(/#[0-9A-Fa-f]{3,8}\b/);
    expect(css).toMatch(/var\(--foreground\)/);
    expect(css).toMatch(/var\(--primary\)/);
    expect(css).toMatch(/var\(--primary-foreground\)/);
  });

  it('keeps inactive labels at full strength on hover so contrast holds', () => {
    expect(css).toMatch(/--expo-router-tabs-text-hover-opacity:\s*1/);
  });

  it('flows above the screen content instead of floating over it', () => {
    const bar = rule('[role="tablist"]');

    expect(bar).toMatch(/position:\s*static/);
    expect(bar).toMatch(/transform:\s*none/);
  });

  it('centres a compact bar on wide screens without stretching the tabs', () => {
    const wide = css.slice(css.indexOf('@media (min-width: 768px)'));

    expect(wide).toMatch(/max-width:\s*640px/);
    expect(wide).toMatch(/margin:\s*8px auto/);
    expect(wide).toMatch(/flex:\s*0 0 auto/);
  });

  it('never shrinks a tab below its label so large text scrolls the bar instead of overlapping', () => {
    expect(rule('[role="tab"]')).toMatch(/flex:\s*1 0 auto/);
  });

  it('gives every tab a 48 px target and a readable label', () => {
    const tab = rule('[role="tab"]');

    expect(tab).toMatch(/min-height:\s*48px/);
    expect(tab).toMatch(/min-width:\s*48px/);
    expect(css).toMatch(/--expo-router-tabs-font-size:\s*16px/);
  });
});
