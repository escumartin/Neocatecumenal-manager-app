import type { components } from '@/api/schema';
import type { ApiClient } from './client';

export type RandomGroup = components['schemas']['RandomGroup'];
export type RandomGroupMember = components['schemas']['RandomGroupMember'];
export type FieldError = components['schemas']['ValidationProblem']['errors'][number];

export type RandomGroupsFailure = { ok: false; status: number; code?: string; fieldErrors?: FieldError[] };

export type RandomGroupsResult = { ok: true; groups: RandomGroup[] } | RandomGroupsFailure;

export type RandomGroupsApi = {
  draw: (groupCount: number, communityId?: string) => Promise<RandomGroupsResult>;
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
    async draw(groupCount, communityId) {
      const { data, error, response } = await client.POST('/api/random-groups', {
        body: { groupCount, ...(communityId ? { communityId } : {}) },
      });
      return data ? { ok: true, groups: data.groups } : failure(error, response);
    },
  };
}
