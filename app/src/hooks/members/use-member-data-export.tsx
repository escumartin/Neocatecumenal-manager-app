import { useCallback, useEffect, useState } from 'react';
import { membersApi, randomGroupsApi } from '@/lib/api';
import type { MemberManagementApi } from '@/lib/api/members-api';
import type { RandomGroupsApi } from '@/lib/api/random-groups-api';
import type { MemberDataCopy } from '@/lib/members/data-export-text';

export type MemberDataExportStatus = 'loading' | 'ready' | 'error';

type State = { status: MemberDataExportStatus; data: MemberDataCopy | null };

const FAILED: State = { status: 'error', data: null };

async function load(
  memberId: string,
  api: Pick<MemberManagementApi, 'exportData'>,
  groupsApi: Pick<RandomGroupsApi, 'exportMemberUsed'>,
): Promise<State> {
  const [data, draws] = await Promise.all([api.exportData(memberId), groupsApi.exportMemberUsed(memberId)]);
  return data.ok && draws.ok ? { status: 'ready', data: { ...data.data, usedDraws: draws.draws } } : FAILED;
}

export function useMemberDataExport(
  memberId: string,
  api: Pick<MemberManagementApi, 'exportData'> = membersApi,
  groupsApi: Pick<RandomGroupsApi, 'exportMemberUsed'> = randomGroupsApi,
) {
  const [state, setState] = useState<State>({ status: 'loading', data: null });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let active = true;
    load(memberId, api, groupsApi)
      .catch(() => FAILED)
      .then((next) => {
        if (active) {
          setState(next);
        }
      });
    return () => {
      active = false;
    };
  }, [api, groupsApi, memberId, attempt]);

  const reload = useCallback(() => {
    setState({ status: 'loading', data: null });
    setAttempt((current) => current + 1);
  }, []);

  return { status: state.status, data: state.data, reload };
}
