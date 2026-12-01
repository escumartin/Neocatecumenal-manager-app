alter table community_member
  add column spouse_id uuid
    constraint fk_community_member_spouse references community_member (id) on delete set null
    constraint uk_community_member_spouse unique,
  add constraint ck_community_member_spouse_not_self check (spouse_id <> id);
