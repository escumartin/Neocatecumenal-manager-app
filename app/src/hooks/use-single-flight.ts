import { useCallback, useRef, useState } from 'react';

export function useSingleFlight() {
  const inFlight = useRef(false);
  const [pending, setPending] = useState(false);

  const run = useCallback(async <T>(task: () => Promise<T>): Promise<T | null> => {
    if (inFlight.current) {
      return null;
    }
    inFlight.current = true;
    setPending(true);
    try {
      return await task();
    } finally {
      inFlight.current = false;
      setPending(false);
    }
  }, []);

  return { pending, run };
}
