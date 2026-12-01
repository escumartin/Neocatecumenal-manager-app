import { useCallback } from 'react';
import { membersApi } from '@/lib/api';
import type { MemberManagementApi } from '@/lib/api/members-api';

export function useMarriage(
  memberId: string,
  api: Pick<MemberManagementApi, 'registerMarriage' | 'dissolveMarriage'> = membersApi,
) {
  const registerMarriage = useCallback((spouseId: string) => api.registerMarriage(memberId, spouseId), [api, memberId]);
  const dissolveMarriage = useCallback(() => api.dissolveMarriage(memberId), [api, memberId]);
  return { registerMarriage, dissolveMarriage };
}
