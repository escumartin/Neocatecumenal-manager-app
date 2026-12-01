import { useCallback, useEffect, useRef, useState } from 'react';
import { randomGroupsApi } from '@/lib/api';
import { PENDING_STEP_CODES } from '@/lib/api/client';
import type { RandomGroup, RandomGroupsApi, RandomGroupsResult } from '@/lib/api/random-groups-api';

export type RandomGroupsStatus = 'idle' | 'loading' | 'ready' | 'empty' | 'deactivated' | 'forbidden' | 'error';

type State = {
  key: string;
  status: RandomGroupsStatus;
  groups: RandomGroup[];
  unevenSizes: boolean;
  drawToken?: string;
};

type Request = { groupCount: number; keepCouplesTogether: boolean };

function idleFor(key: string): State {
  return { key, status: 'idle', groups: [], unevenSizes: false };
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
    return { key, status: statusOfFailure(result), groups: [], unevenSizes: false };
  }
  const everyGroupEmpty = result.groups.every((group) => group.members.length === 0);
  return {
    key,
    status: everyGroupEmpty ? 'empty' : 'ready',
    groups: result.groups,
    unevenSizes: result.unevenSizes === true,
    ...(result.drawToken && !everyGroupEmpty ? { drawToken: result.drawToken } : {}),
  };
}

export function useRandomGroups(
  communityId: string | undefined,
  api: RandomGroupsApi = randomGroupsApi,
  enabled = true,
) {
  const key = communityId ?? '';
  const [state, setState] = useState<State>(idleFor(key));
  const sequence = useRef(0);
  const lastRequest = useRef<Request | null>(null);

  useEffect(
    () => () => {
      sequence.current += 1;
      lastRequest.current = null;
      setState(idleFor(key));
    },
    [key, enabled],
  );

  const generate = useCallback(
    async (groupCount: number, keepCouplesTogether = true) => {
      const id = ++sequence.current;
      lastRequest.current = { groupCount, keepCouplesTogether };
      setState({ key, status: 'loading', groups: [], unevenSizes: false });
      let next: State = { key, status: 'error', groups: [], unevenSizes: false };
      try {
        next = toState(key, await api.draw(groupCount, communityId, keepCouplesTogether));
      } catch {
        next = { key, status: 'error', groups: [], unevenSizes: false };
      }
      if (id === sequence.current) {
        setState(next);
      }
    },
    [api, communityId, key],
  );

  const redraw = useCallback(async () => {
    if (lastRequest.current !== null) {
      await generate(lastRequest.current.groupCount, lastRequest.current.keepCouplesTogether);
    }
  }, [generate]);

  const current = enabled && state.key === key ? state : idleFor(key);
  return {
    status: current.status,
    groups: current.groups,
    unevenSizes: current.unevenSizes,
    drawToken: current.drawToken,
    generate,
    redraw,
  };
}
