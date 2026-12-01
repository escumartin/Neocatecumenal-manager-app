import { useCallback, useEffect, useRef, useState } from 'react';
import { randomGroupsApi } from '@/lib/api';
import type {
  DeleteUsedResult,
  ListUsedResult,
  RandomGroupsApi,
  UsedRandomGroups,
} from '@/lib/api/random-groups-api';

export type UsedDrawsStatus = 'idle' | 'loading' | 'ready' | 'empty' | 'error';

type State = { key: string; status: UsedDrawsStatus; draws: UsedRandomGroups[] };

type Api = Pick<RandomGroupsApi, 'listUsed' | 'deleteUsed'>;

const UNREACHABLE = { ok: false, status: 0 } as const;

function toState(key: string, result: ListUsedResult): State {
  if (!result.ok) {
    return { key, status: 'error', draws: [] };
  }
  return { key, status: result.draws.length === 0 ? 'empty' : 'ready', draws: result.draws };
}

export function useUsedDraws(communityId: string | undefined, api: Api = randomGroupsApi, enabled = true) {
  const key = communityId ?? '';
  const [state, setState] = useState<State | null>(null);
  const sequence = useRef(0);
  const current: State =
    state !== null && state.key === key ? state : { key, status: enabled ? 'loading' : 'idle', draws: [] };

  const fetchDraws = useCallback(async (): Promise<State> => {
    try {
      return toState(key, await api.listUsed(communityId));
    } catch {
      return toState(key, UNREACHABLE);
    }
  }, [api, communityId, key]);

  useEffect(() => {
    const id = ++sequence.current;
    if (!enabled) {
      return;
    }
    void fetchDraws().then((next) => {
      if (id === sequence.current) {
        setState(next);
      }
    });
  }, [enabled, fetchDraws]);

  const reload = useCallback(async () => {
    const id = ++sequence.current;
    setState({ key, status: 'loading', draws: [] });
    const next = await fetchDraws();
    if (id === sequence.current) {
      setState(next);
    }
  }, [fetchDraws, key]);

  const remove = useCallback(
    async (usedDrawId: string): Promise<DeleteUsedResult> => {
      let result: DeleteUsedResult = UNREACHABLE;
      try {
        result = await api.deleteUsed(usedDrawId);
      } catch {
        return UNREACHABLE;
      }
      if (result.ok) {
        const id = ++sequence.current;
        const next = await fetchDraws();
        if (id === sequence.current) {
          setState(next);
        }
      }
      return result;
    },
    [api, fetchDraws],
  );

  return { status: current.status, draws: current.draws, reload, remove };
}
