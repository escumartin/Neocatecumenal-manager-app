import { useCallback, useEffect, useRef, useState } from 'react';
import { randomGroupsApi } from '@/lib/api';
import type { RandomGroupsApi } from '@/lib/api/random-groups-api';

export type MarkDrawUsedStatus = 'idle' | 'marking' | 'marked' | 'expired' | 'error';

type State = { token: string | undefined; status: MarkDrawUsedStatus };

export function useMarkDrawUsed(drawToken: string | undefined, api: Pick<RandomGroupsApi, 'markUsed'> = randomGroupsApi) {
  const [state, setState] = useState<State>({ token: drawToken, status: 'idle' });
  const current = useRef<string | undefined>(drawToken);
  useEffect(() => {
    current.current = drawToken;
  }, [drawToken]);
  const status: MarkDrawUsedStatus = state.token === drawToken ? state.status : 'idle';

  const mark = useCallback(async () => {
    if (drawToken === undefined || status === 'marking' || status === 'marked') {
      return;
    }
    setState({ token: drawToken, status: 'marking' });
    let next: MarkDrawUsedStatus = 'error';
    try {
      const result = await api.markUsed(drawToken);
      if (result.ok) {
        next = 'marked';
      } else if (result.status === 409 && result.code === 'DRAW_EXPIRED') {
        next = 'expired';
      }
    } catch {
      next = 'error';
    }
    if (current.current === drawToken) {
      setState({ token: drawToken, status: next });
    }
  }, [api, drawToken, status]);

  return { status, mark };
}
