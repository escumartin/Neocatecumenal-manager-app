import { act, renderHook } from '@testing-library/react-native';
import { useSingleFlight } from '@/hooks/use-single-flight';

describe('useSingleFlight', () => {
  it('runs the task and returns its value', async () => {
    const { result } = await renderHook(() => useSingleFlight());

    let outcome;
    await act(async () => {
      outcome = await result.current.run(async () => 'done');
    });

    expect(outcome).toBe('done');
    expect(result.current.pending).toBe(false);
  });

  it('ignores a second run while the first is in flight', async () => {
    let finish: (value: string) => void = () => undefined;
    const task = jest.fn().mockReturnValue(new Promise<string>((resolve) => (finish = resolve)));
    const { result } = await renderHook(() => useSingleFlight());

    let first: Promise<unknown> = Promise.resolve();
    let second: unknown;
    await act(async () => {
      first = result.current.run(task);
      second = await result.current.run(task);
    });
    expect(result.current.pending).toBe(true);

    await act(async () => {
      finish('done');
      await first;
    });

    expect(task).toHaveBeenCalledTimes(1);
    expect(second).toBeNull();
    expect(result.current.pending).toBe(false);
  });

  it('accepts a new run once the previous one failed', async () => {
    const { result } = await renderHook(() => useSingleFlight());

    await act(async () => {
      await expect(result.current.run(() => Promise.reject(new Error('network down')))).rejects.toThrow('network down');
    });

    let outcome;
    await act(async () => {
      outcome = await result.current.run(async () => 'again');
    });
    expect(outcome).toBe('again');
    expect(result.current.pending).toBe(false);
  });
});
