import { useCallback, useEffect, useRef, useState } from 'react';
import { randomGroupsApi } from '@/lib/api';
import { PENDING_STEP_CODES } from '@/lib/api/client';
import type { RandomGroup, RandomGroupsApi, RandomGroupsResult } from '@/lib/api/random-groups-api';

export type RandomGroupsStatus = 'idle' | 'loading' | 'ready' | 'empty' | 'deactivated' | 'forbidden' | 'error';

type State = { key: string; status: RandomGroupsStatus; groups: RandomGroup[] };

function idleFor(key: string): State {
  return { key, status: 'idle', groups: [] };
}

function statusOfFailure(failure: Extract<RandomGroupsResult, { ok: false }>): RandomGroupsStatus {
  if (failure.status === 401) {
    return 'idle';
  }
  if (failure.status === 403) {
    const pendingStep = PENDING_STEP_CODES.some((code) => code === failure.code);
    return pendingStep ? 'idle' : 'forbidden';
  }
  return failure.status === 409 && failure.code === 'COMMUNITY_DEACTIVATED' ? 'deactivated' : 'error';
}

function toState(key: string, result: RandomGroupsResult): State {
  if (!result.ok) {
    return { key, status: statusOfFailure(result), groups: [] };
  }
  const everyGroupEmpty = result.groups.every((group) => group.members.length === 0);
  return { key, status: everyGroupEmpty ? 'empty' : 'ready', groups: result.groups };
}

export function useRandomGroups(
  communityId: string | undefined,
  api: RandomGroupsApi = randomGroupsApi,
  enabled = true,
) {
  const key = communityId ?? '';
  const [state, setState] = useState<State>(idleFor(key));
  const sequence = useRef(0);
  const lastCount = useRef<number | null>(null);

  useEffect(
    () => () => {
      sequence.current += 1;
      lastCount.current = null;
      setState(idleFor(key));
    },
    [key, enabled],
  );

  const generate = useCallback(
    async (groupCount: number) => {
      const id = ++sequence.current;
      lastCount.current = groupCount;
      setState({ key, status: 'loading', groups: [] });
      let next: State = { key, status: 'error', groups: [] };
      try {
        next = toState(key, await api.draw(groupCount, communityId));
      } catch {
        next = { key, status: 'error', groups: [] };
      }
      if (id === sequence.current) {
        setState(next);
      }
    },
    [api, communityId, key],
  );

  const redraw = useCallback(async () => {
    if (lastCount.current !== null) {
      await generate(lastCount.current);
    }
  }, [generate]);

  const current = enabled && state.key === key ? state : idleFor(key);
  return { status: current.status, groups: current.groups, generate, redraw };
}
