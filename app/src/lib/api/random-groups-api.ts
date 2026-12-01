import type { components } from '@/api/schema';
import type { ApiClient } from './client';

export type RandomGroup = components['schemas']['RandomGroup'];
export type RandomGroupMember = components['schemas']['RandomGroupMember'];
export type UsedRandomGroups = components['schemas']['UsedRandomGroups'];
export type MemberUsedRandomGroups = components['schemas']['MemberUsedRandomGroups'];
export type FieldError = components['schemas']['ValidationProblem']['errors'][number];

export type RandomGroupsFailure = { ok: false; status: number; code?: string; fieldErrors?: FieldError[] };

export type RandomGroupsResult =
  | { ok: true; groups: RandomGroup[]; unevenSizes: boolean; drawToken?: string }
  | RandomGroupsFailure;

export type MarkUsedResult = { ok: true } | RandomGroupsFailure;

export type ListUsedResult = { ok: true; draws: UsedRandomGroups[] } | RandomGroupsFailure;

export type DeleteUsedResult = { ok: true } | RandomGroupsFailure;

export type MemberUsedResult = { ok: true; draws: MemberUsedRandomGroups[] } | RandomGroupsFailure;

export type RandomGroupsApi = {
  draw: (groupCount: number, communityId?: string, keepCouplesTogether?: boolean) => Promise<RandomGroupsResult>;
  markUsed: (drawToken: string) => Promise<MarkUsedResult>;
  listUsed: (communityId?: string) => Promise<ListUsedResult>;
  deleteUsed: (usedDrawId: string) => Promise<DeleteUsedResult>;
  exportMemberUsed: (memberId: string) => Promise<MemberUsedResult>;
};

function failure(error: unknown, response: Response): RandomGroupsFailure {
  const problem = error as { code?: string; errors?: FieldError[] } | undefined;
  return {
    ok: false,
    status: response.status,
    ...(problem?.code ? { code: problem.code } : {}),
    ...(problem?.errors ? { fieldErrors: problem.errors } : {}),
  };
}

export function createRandomGroupsApi(client: ApiClient): RandomGroupsApi {
  return {
    async draw(groupCount, communityId, keepCouplesTogether = true) {
      const { data, error, response } = await client.POST('/api/random-groups', {
        body: { groupCount, keepCouplesTogether, ...(communityId ? { communityId } : {}) },
      });
      return data
        ? {
            ok: true,
            groups: data.groups,
            unevenSizes: data.unevenSizes === true,
            ...(data.drawToken ? { drawToken: data.drawToken } : {}),
          }
        : failure(error, response);
    },
    async markUsed(drawToken) {
      const { error, response } = await client.POST('/api/random-groups/used', { body: { drawToken } });
      return response.ok ? { ok: true } : failure(error, response);
    },
    async listUsed(communityId) {
      const { data, error, response } = await client.GET('/api/random-groups/used', {
        params: { query: communityId ? { communityId } : {} },
      });
      return data ? { ok: true, draws: data } : failure(error, response);
    },
    async deleteUsed(usedDrawId) {
      const { error, response } = await client.DELETE('/api/random-groups/used/{usedDrawId}', {
        params: { path: { usedDrawId } },
      });
      return response.ok ? { ok: true } : failure(error, response);
    },
    async exportMemberUsed(memberId) {
      const { data, error, response } = await client.GET('/api/members/{memberId}/used-random-groups', {
        params: { path: { memberId } },
      });
      return data ? { ok: true, draws: data } : failure(error, response);
    },
  };
}
