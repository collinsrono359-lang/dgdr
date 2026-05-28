-- ═══════════════════════════════════════════════════════════════════
-- ChatWorld Full Schema Migration
-- ═══════════════════════════════════════════════════════════════════

-- ── Extensions ──────────────────────────────────────────────────────
create extension if not exists "pgcrypto";
create extension if not exists "pg_trgm";

-- ── Users ────────────────────────────────────────────────────────────
create table if not exists users (
  uid                 text primary key,
  display_name        text not null default '',
  phone_number        text not null default '',
  email               text not null default '',
  photo_url           text not null default '',
  username            text not null default '',
  bio                 text not null default '',
  status              text not null default 'Available' check (length(status) <= 200),
  is_online           boolean not null default false,
  last_seen           bigint not null default 0,
  is_guest            boolean not null default false,
  is_verified_business boolean not null default false,
  fcm_token           text not null default '',
  blocked_uids        text[] not null default '{}',
  created_at          bigint not null default extract(epoch from now())::bigint * 1000,
  updated_at          bigint not null default extract(epoch from now())::bigint * 1000
);

create unique index if not exists idx_users_username on users(lower(username)) where username != '';
create unique index if not exists idx_users_phone on users(phone_number) where phone_number != '';
create index if not exists idx_users_is_online on users(is_online);
create index if not exists idx_users_display_name_trgm on users using gin(display_name gin_trgm_ops);

alter table users enable row level security;
drop policy if exists "Users can read anyone" on users;
drop policy if exists "Users can insert own" on users;
drop policy if exists "Users can update own" on users;
create policy "Users can read anyone" on users for select using (true);
create policy "Users can insert own" on users for insert with check (uid = auth.uid()::text);
create policy "Users can update own" on users for update using (uid = auth.uid()::text);

-- ── Conversations ────────────────────────────────────────────────────
create table if not exists conversations (
  id                        text primary key,
  participant_ids           text[] not null default '{}',
  last_message              text not null default '',
  last_message_time         bigint not null default 0,
  last_message_sender_id    text not null default '',
  last_message_type         text not null default 'TEXT',
  unread_count              integer not null default 0,
  is_group                  boolean not null default false,
  group_name                text not null default '' check (length(group_name) <= 100),
  group_photo_url           text not null default '',
  group_description         text not null default '' check (length(group_description) <= 500),
  group_banner_url          text not null default '',
  is_public_group           boolean not null default false,
  group_category            text not null default '',
  group_tags                text[] not null default '{}',
  group_invite_link         text not null default '',
  group_invite_link_expiry  bigint not null default 0,
  group_max_members         integer not null default 256,
  require_approval          boolean not null default false,
  is_invite_only            boolean not null default false,
  hide_member_list          boolean not null default false,
  searchable_group          boolean not null default true,
  anti_spam_enabled         boolean not null default true,
  admin_ids                 text[] not null default '{}',
  moderator_ids             text[] not null default '{}',
  owner_id                  text not null default '',
  is_pinned                 boolean not null default false,
  is_muted                  boolean not null default false,
  is_archived               boolean not null default false,
  typing_user_ids           text[] not null default '{}',
  pinned_message_id         text not null default '',
  pinned_message_content    text not null default '',
  created_at                bigint not null default extract(epoch from now())::bigint * 1000,
  updated_at                bigint not null default extract(epoch from now())::bigint * 1000
);

create index if not exists idx_conversations_participant_ids on conversations using gin(participant_ids);
create index if not exists idx_conversations_updated_at on conversations(updated_at desc);
create index if not exists idx_conversations_is_group on conversations(is_group);
create index if not exists idx_conversations_group_name_trgm on conversations using gin(group_name gin_trgm_ops)
  where is_group = true;

alter table conversations enable row level security;
drop policy if exists "Participants can read" on conversations;
drop policy if exists "Participants can insert" on conversations;
drop policy if exists "Participants can update" on conversations;
create policy "Participants can read" on conversations for select
  using (auth.uid()::text = any(participant_ids));
create policy "Participants can insert" on conversations for insert
  with check (auth.uid()::text = any(participant_ids));
create policy "Participants can update" on conversations for update
  using (auth.uid()::text = any(participant_ids));

-- ── Messages ─────────────────────────────────────────────────────────
create table if not exists messages (
  id                  text primary key,
  conversation_id     text not null references conversations(id) on delete cascade,
  sender_id           text not null,
  receiver_id         text not null default '',
  content             text not null default '' check (length(content) <= 4096),
  type                text not null default 'TEXT',
  status              text not null default 'QUEUED',
  channel             text not null default 'INTERNET',
  sim_slot            integer not null default 0,
  sim_carrier         text not null default '',
  timestamp           bigint not null default extract(epoch from now())::bigint * 1000,
  delivered_at        bigint not null default 0,
  read_at             bigint not null default 0,
  media_url           text not null default '',
  file_name           text not null default '',
  file_size           bigint not null default 0,
  duration            integer not null default 0,
  is_starred          boolean not null default false,
  is_deleted          boolean not null default false,
  is_forwarded        boolean not null default false,
  reply_to_id         text not null default '',
  reply_to_content    text not null default '',
  reply_to_sender_id  text not null default '',
  reactions           jsonb not null default '{}'
);

create index if not exists idx_messages_conversation_id on messages(conversation_id);
create index if not exists idx_messages_timestamp on messages(timestamp desc);
create index if not exists idx_messages_sender_id on messages(sender_id);
create index if not exists idx_messages_is_starred on messages(is_starred) where is_starred = true;

alter table messages enable row level security;
drop policy if exists "Participants can read messages" on messages;
drop policy if exists "Sender can insert messages" on messages;
drop policy if exists "Sender can update messages" on messages;
create policy "Participants can read messages" on messages for select
  using (
    exists (
      select 1 from conversations c
      where c.id = conversation_id
      and auth.uid()::text = any(c.participant_ids)
    )
  );
create policy "Sender can insert messages" on messages for insert
  with check (
    sender_id = auth.uid()::text
    and exists (
      select 1 from conversations c
      where c.id = conversation_id
      and auth.uid()::text = any(c.participant_ids)
    )
  );
create policy "Sender can update messages" on messages for update
  using (sender_id = auth.uid()::text);

-- ── Group Members ─────────────────────────────────────────────────────
create table if not exists group_members (
  id              text primary key default gen_random_uuid()::text,
  group_id        text not null references conversations(id) on delete cascade,
  user_id         text not null,
  role            text not null default 'member' check (role in ('owner','admin','moderator','member')),
  display_name    text not null default '',
  photo_url       text not null default '',
  joined_at       bigint not null default extract(epoch from now())::bigint * 1000,
  invited_by      text not null default '',
  is_muted        boolean not null default false,
  constraint uq_group_member unique(group_id, user_id)
);

create index if not exists idx_group_members_group_id on group_members(group_id);
create index if not exists idx_group_members_user_id on group_members(user_id);

alter table group_members enable row level security;
drop policy if exists "Group members can read members" on group_members;
drop policy if exists "Members can join" on group_members;
drop policy if exists "Members can update own record" on group_members;
create policy "Group members can read members" on group_members for select
  using (
    user_id = auth.uid()::text
    or exists (
      select 1 from group_members gm2
      where gm2.group_id = group_id and gm2.user_id = auth.uid()::text
    )
  );
create policy "Members can join" on group_members for insert
  with check (user_id = auth.uid()::text);
create policy "Members can update own record" on group_members for update
  using (user_id = auth.uid()::text);
create policy "Admins can manage members" on group_members for all
  using (
    exists (
      select 1 from group_members gm
      where gm.group_id = group_id
        and gm.user_id = auth.uid()::text
        and gm.role in ('owner','admin')
    )
  );

-- ── Group Invites ──────────────────────────────────────────────────────
create table if not exists group_invites (
  id            text primary key default gen_random_uuid()::text,
  group_id      text not null references conversations(id) on delete cascade,
  invite_code   text not null unique default encode(gen_random_bytes(8),'hex'),
  created_by    text not null,
  expires_at    bigint not null default 0,
  max_uses      integer not null default 0,
  use_count     integer not null default 0,
  is_active     boolean not null default true,
  created_at    bigint not null default extract(epoch from now())::bigint * 1000
);

create index if not exists idx_group_invites_group_id on group_invites(group_id);
create index if not exists idx_group_invites_code on group_invites(invite_code);

alter table group_invites enable row level security;
create policy "Anyone can read active invites" on group_invites for select using (is_active = true);
create policy "Group admins can manage invites" on group_invites for all
  using (
    exists (
      select 1 from group_members gm
      where gm.group_id = group_id
        and gm.user_id = auth.uid()::text
        and gm.role in ('owner','admin','moderator')
    )
  );

-- ── Group Join Requests ────────────────────────────────────────────────
create table if not exists group_join_requests (
  id          text primary key default gen_random_uuid()::text,
  group_id    text not null references conversations(id) on delete cascade,
  user_id     text not null,
  message     text not null default '',
  status      text not null default 'pending' check (status in ('pending','approved','rejected')),
  reviewed_by text not null default '',
  created_at  bigint not null default extract(epoch from now())::bigint * 1000,
  reviewed_at bigint not null default 0,
  constraint uq_join_request unique(group_id, user_id)
);

create index if not exists idx_join_requests_group_id on group_join_requests(group_id);
create index if not exists idx_join_requests_user_id on group_join_requests(user_id);

alter table group_join_requests enable row level security;
create policy "Users can see own requests" on group_join_requests for select
  using (user_id = auth.uid()::text);
create policy "Group admins can see all requests" on group_join_requests for select
  using (
    exists (
      select 1 from group_members gm
      where gm.group_id = group_id
        and gm.user_id = auth.uid()::text
        and gm.role in ('owner','admin','moderator')
    )
  );
create policy "Users can create requests" on group_join_requests for insert
  with check (user_id = auth.uid()::text);
create policy "Admins can update requests" on group_join_requests for update
  using (
    exists (
      select 1 from group_members gm
      where gm.group_id = group_id
        and gm.user_id = auth.uid()::text
        and gm.role in ('owner','admin')
    )
  );

-- ── Call Logs ─────────────────────────────────────────────────────────
create table if not exists call_logs (
  id                  text primary key,
  caller_id           text not null,
  callee_id           text not null,
  conversation_id     text not null default '',
  type                text not null default 'VOICE' check (type in ('VOICE','VIDEO')),
  direction           text not null default 'OUTGOING' check (direction in ('OUTGOING','INCOMING','MISSED')),
  status              text not null default 'COMPLETED',
  duration_seconds    bigint not null default 0,
  started_at          bigint not null default 0,
  ended_at            bigint not null default 0,
  created_at          bigint not null default extract(epoch from now())::bigint * 1000
);

create index if not exists idx_call_logs_caller on call_logs(caller_id);
create index if not exists idx_call_logs_callee on call_logs(callee_id);

alter table call_logs enable row level security;
create policy "Users can read own call logs" on call_logs for select
  using (caller_id = auth.uid()::text or callee_id = auth.uid()::text);
create policy "Users can insert call logs" on call_logs for insert
  with check (caller_id = auth.uid()::text);

-- ── Notifications ─────────────────────────────────────────────────────
create table if not exists notifications (
  id              text primary key default gen_random_uuid()::text,
  user_id         text not null,
  title           text not null default '',
  body            text not null default '',
  type            text not null default 'MESSAGE',
  data            jsonb not null default '{}',
  is_read         boolean not null default false,
  created_at      bigint not null default extract(epoch from now())::bigint * 1000
);

create index if not exists idx_notifications_user_id on notifications(user_id);
create index if not exists idx_notifications_is_read on notifications(is_read) where is_read = false;

alter table notifications enable row level security;
create policy "Users can read own notifications" on notifications for select
  using (user_id = auth.uid()::text);
create policy "Service can insert notifications" on notifications for insert
  with check (true);
create policy "Users can update own notifications" on notifications for update
  using (user_id = auth.uid()::text);

-- ── User Blocks ───────────────────────────────────────────────────────
create table if not exists user_blocks (
  blocker_id  text not null,
  blocked_id  text not null,
  created_at  bigint not null default extract(epoch from now())::bigint * 1000,
  primary key(blocker_id, blocked_id)
);

alter table user_blocks enable row level security;
create policy "Users can manage own blocks" on user_blocks for all
  using (blocker_id = auth.uid()::text);

-- ── Spam Reports ──────────────────────────────────────────────────────
create table if not exists spam_reports (
  id            text primary key default gen_random_uuid()::text,
  reporter_id   text not null,
  reported_id   text not null,
  reason        text not null default '',
  message_id    text not null default '',
  created_at    bigint not null default extract(epoch from now())::bigint * 1000
);

alter table spam_reports enable row level security;
create policy "Users can create spam reports" on spam_reports for insert
  with check (reporter_id = auth.uid()::text);
create policy "Users can read own reports" on spam_reports for select
  using (reporter_id = auth.uid()::text);

-- ── Realtime ──────────────────────────────────────────────────────────
do $$
begin
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime' and tablename = 'users'
  ) then
    alter publication supabase_realtime add table users;
  end if;
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime' and tablename = 'conversations'
  ) then
    alter publication supabase_realtime add table conversations;
  end if;
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime' and tablename = 'messages'
  ) then
    alter publication supabase_realtime add table messages;
  end if;
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime' and tablename = 'group_members'
  ) then
    alter publication supabase_realtime add table group_members;
  end if;
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime' and tablename = 'group_join_requests'
  ) then
    alter publication supabase_realtime add table group_join_requests;
  end if;
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime' and tablename = 'notifications'
  ) then
    alter publication supabase_realtime add table notifications;
  end if;
end $$;

-- ── Storage Buckets ───────────────────────────────────────────────────
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('media', 'media', true, 52428800, array['image/jpeg','image/png','image/gif','image/webp','video/mp4','audio/mpeg','audio/aac','audio/ogg','application/pdf','application/octet-stream'])
on conflict(id) do update set public=true;

insert into storage.buckets (id, name, public, file_size_limit)
values ('avatars', 'avatars', true, 5242880)
on conflict(id) do nothing;

insert into storage.buckets (id, name, public, file_size_limit)
values ('group-photos', 'group-photos', true, 10485760)
on conflict(id) do nothing;

drop policy if exists "Anyone can read media" on storage.objects;
drop policy if exists "Authenticated users can upload media" on storage.objects;
drop policy if exists "Users manage own avatars" on storage.objects;
drop policy if exists "Users manage group photos" on storage.objects;

create policy "Anyone can read media" on storage.objects
  for select using (bucket_id in ('media','avatars','group-photos'));

create policy "Authenticated users can upload media" on storage.objects
  for insert with check (
    bucket_id = 'media'
    and auth.role() = 'authenticated'
    and (storage.foldername(name))[1] is not null
  );

create policy "Users manage own avatars" on storage.objects
  for all using (
    bucket_id = 'avatars'
    and auth.uid()::text = (storage.foldername(name))[1]
  );

create policy "Users manage group photos" on storage.objects
  for all using (
    bucket_id = 'group-photos'
    and auth.role() = 'authenticated'
  );

-- ── Helper Functions ──────────────────────────────────────────────────

-- Generate a secure invite code
create or replace function generate_invite_code()
returns text language plpgsql security definer as $$
begin
  return encode(gen_random_bytes(12), 'base64');
end;
$$;

-- Get or create a 1-1 conversation
create or replace function get_or_create_conversation(uid1 text, uid2 text)
returns text language plpgsql security definer as $$
declare
  conv_id text;
  sorted_uid1 text;
  sorted_uid2 text;
begin
  -- Sanitize input
  if uid1 !~ '^[a-zA-Z0-9_\-\.]+$' or uid2 !~ '^[a-zA-Z0-9_\-\.]+$' then
    raise exception 'Invalid user ID format';
  end if;

  if uid1 < uid2 then
    sorted_uid1 := uid1; sorted_uid2 := uid2;
  else
    sorted_uid1 := uid2; sorted_uid2 := uid1;
  end if;
  conv_id := sorted_uid1 || '_' || sorted_uid2;

  insert into conversations(id, participant_ids, updated_at)
  values(conv_id, array[uid1, uid2], extract(epoch from now())::bigint * 1000)
  on conflict(id) do nothing;

  return conv_id;
end;
$$;

-- Anti-spam: check if user is sending too many messages
create or replace function check_spam_rate(p_user_id text, p_conv_id text)
returns boolean language plpgsql security definer as $$
declare
  msg_count integer;
begin
  select count(*) into msg_count
  from messages
  where sender_id = p_user_id
    and conversation_id = p_conv_id
    and timestamp > (extract(epoch from now())::bigint * 1000) - 60000; -- last 60 seconds
  return msg_count < 30; -- max 30 messages per minute
end;
$$;

-- Update group member count trigger
create or replace function update_conversation_member_count()
returns trigger language plpgsql security definer as $$
begin
  -- no-op for now; member count derived from participant_ids
  return new;
end;
$$;

-- Validate message before insert
create or replace function validate_message()
returns trigger language plpgsql as $$
begin
  -- Strip potential XSS from content
  new.content := regexp_replace(new.content, '<[^>]+>', '', 'g');
  -- Ensure sender is authenticated user
  if new.sender_id != auth.uid()::text then
    raise exception 'sender_id must match authenticated user';
  end if;
  return new;
end;
$$;

drop trigger if exists trg_validate_message on messages;
create trigger trg_validate_message
  before insert on messages
  for each row execute function validate_message();

