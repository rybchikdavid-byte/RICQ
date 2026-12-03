-- RICQ cloud schema for Supabase
-- Run this whole file in Supabase -> SQL Editor -> New query -> Run.
-- It creates the account system, chats, messages, RPC API and storage buckets.

create extension if not exists pgcrypto with schema extensions;
create extension if not exists citext with schema extensions;

-- ---------------------------------------------------------------------------
-- Tables
-- ---------------------------------------------------------------------------

create table if not exists public.ricq_accounts (
    id uuid primary key default gen_random_uuid(),
    uin bigint not null unique,
    nick citext not null unique,
    password_hash text not null,
    avatar_url text,
    bio text not null default '',
    last_seen timestamptz not null default now(),
    created_at timestamptz not null default now()
);

create table if not exists public.ricq_sessions (
    token uuid primary key default gen_random_uuid(),
    account_id uuid not null references public.ricq_accounts(id) on delete cascade,
    created_at timestamptz not null default now(),
    expires_at timestamptz not null default (now() + interval '365 days')
);

create table if not exists public.ricq_chats (
    id uuid primary key default gen_random_uuid(),
    kind text not null default 'direct',
    title text,
    created_at timestamptz not null default now()
);

create table if not exists public.ricq_members (
    chat_id uuid not null references public.ricq_chats(id) on delete cascade,
    account_id uuid not null references public.ricq_accounts(id) on delete cascade,
    joined_at timestamptz not null default now(),
    last_read_at timestamptz not null default now(),
    primary key (chat_id, account_id)
);

create table if not exists public.ricq_messages (
    id uuid primary key default gen_random_uuid(),
    chat_id uuid not null references public.ricq_chats(id) on delete cascade,
    sender_id uuid not null references public.ricq_accounts(id) on delete cascade,
    kind text not null default 'text',
    text text,
    media_url text,
    media_name text,
    media_mime text,
    media_duration integer,
    created_at timestamptz not null default now()
);

create index if not exists ricq_messages_chat_created_idx
    on public.ricq_messages (chat_id, created_at desc);

create index if not exists ricq_members_account_idx
    on public.ricq_members (account_id);

-- Nobody talks to the tables directly. Only the RPC functions below are used.
alter table public.ricq_accounts enable row level security;
alter table public.ricq_sessions enable row level security;
alter table public.ricq_chats enable row level security;
alter table public.ricq_members enable row level security;
alter table public.ricq_messages enable row level security;

revoke all on public.ricq_accounts from anon, authenticated;
revoke all on public.ricq_sessions from anon, authenticated;
revoke all on public.ricq_chats from anon, authenticated;
revoke all on public.ricq_members from anon, authenticated;
revoke all on public.ricq_messages from anon, authenticated;

-- ---------------------------------------------------------------------------
-- Helpers
-- ---------------------------------------------------------------------------

create or replace function public.ricq_account_json(a public.ricq_accounts)
returns jsonb
language sql
stable
as $$
    select jsonb_build_object(
        'id', a.id,
        'uin', a.uin,
        'nick', a.nick,
        'avatar_url', a.avatar_url,
        'bio', a.bio,
        'last_seen', a.last_seen
    );
$$;

create or replace function public.ricq_public_json(a public.ricq_accounts)
returns jsonb
language sql
stable
as $$
    select jsonb_build_object(
        'id', a.id,
        'uin', a.uin,
        'nick', a.nick,
        'avatar_url', a.avatar_url,
        'bio', a.bio,
        'last_seen', a.last_seen
    );
$$;

create or replace function public.ricq_auth(p_token uuid)
returns public.ricq_accounts
language sql
security definer
set search_path = public, extensions
as $$
    select a.*
    from public.ricq_accounts a
    join public.ricq_sessions s on s.account_id = a.id
    where s.token = p_token
      and s.expires_at > now();
$$;

-- ---------------------------------------------------------------------------
-- Registration / login
-- ---------------------------------------------------------------------------

create or replace function public.ricq_register(
    p_nick text,
    p_password text,
    p_avatar text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_nick text := btrim(coalesce(p_nick, ''));
    v_uin bigint;
    v_account public.ricq_accounts;
    v_token uuid;
begin
    if length(v_nick) < 2 or length(v_nick) > 24 then
        raise exception 'bad_nick';
    end if;
    if p_password is null or length(p_password) < 4 then
        raise exception 'bad_password';
    end if;
    if exists (select 1 from public.ricq_accounts where nick = v_nick) then
        raise exception 'nick_taken';
    end if;

    loop
        v_uin := floor(random() * 900000000 + 100000000)::bigint;
        exit when not exists (select 1 from public.ricq_accounts where uin = v_uin);
    end loop;

    insert into public.ricq_accounts (uin, nick, password_hash, avatar_url)
    values (v_uin, v_nick, crypt(p_password, gen_salt('bf', 10)), p_avatar)
    returning * into v_account;

    insert into public.ricq_sessions (account_id)
    values (v_account.id)
    returning token into v_token;

    return jsonb_build_object(
        'token', v_token,
        'account', public.ricq_account_json(v_account)
    );
exception
    when unique_violation then
        raise exception 'nick_taken';
end;
$$;

create or replace function public.ricq_login(
    p_nick text,
    p_password text
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_account public.ricq_accounts;
    v_token uuid;
begin
    select * into v_account
    from public.ricq_accounts
    where nick = btrim(coalesce(p_nick, ''));

    if v_account.id is null
       or v_account.password_hash <> crypt(coalesce(p_password, ''), v_account.password_hash) then
        raise exception 'bad_login';
    end if;

    update public.ricq_accounts
    set last_seen = now()
    where id = v_account.id;

    insert into public.ricq_sessions (account_id)
    values (v_account.id)
    returning token into v_token;

    return jsonb_build_object(
        'token', v_token,
        'account', public.ricq_account_json(v_account)
    );
end;
$$;

create or replace function public.ricq_logout(p_token uuid)
returns void
language sql
security definer
set search_path = public, extensions
as $$
    delete from public.ricq_sessions where token = p_token;
$$;

create or replace function public.ricq_me(p_token uuid)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_me public.ricq_accounts;
begin
    v_me := public.ricq_auth(p_token);
    if v_me.id is null then
        raise exception 'auth_failed';
    end if;
    return public.ricq_account_json(v_me);
end;
$$;

create or replace function public.ricq_update_profile(
    p_token uuid,
    p_nick text default null,
    p_avatar text default null,
    p_bio text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_me public.ricq_accounts;
    v_nick text;
begin
    v_me := public.ricq_auth(p_token);
    if v_me.id is null then
        raise exception 'auth_failed';
    end if;

    if p_nick is not null and btrim(p_nick) <> '' then
        v_nick := btrim(p_nick);
        if length(v_nick) < 2 or length(v_nick) > 24 then
            raise exception 'bad_nick';
        end if;
        update public.ricq_accounts set nick = v_nick where id = v_me.id;
    end if;

    if p_avatar is not null then
        update public.ricq_accounts set avatar_url = p_avatar where id = v_me.id;
    end if;

    if p_bio is not null then
        update public.ricq_accounts set bio = left(p_bio, 140) where id = v_me.id;
    end if;

    select * into v_me from public.ricq_accounts where id = v_me.id;
    return jsonb_build_object('account', public.ricq_account_json(v_me));
exception
    when unique_violation then
        raise exception 'nick_taken';
end;
$$;

-- ---------------------------------------------------------------------------
-- People and chats
-- ---------------------------------------------------------------------------

create or replace function public.ricq_search(
    p_token uuid,
    p_query text
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_me public.ricq_accounts;
    v_query text := btrim(coalesce(p_query, ''));
    v_result jsonb;
begin
    v_me := public.ricq_auth(p_token);
    if v_me.id is null then
        raise exception 'auth_failed';
    end if;

    if v_query = '' then
        return '[]'::jsonb;
    end if;

    select coalesce(jsonb_agg(public.ricq_public_json(t)), '[]'::jsonb)
    into v_result
    from (
        select *
        from public.ricq_accounts
        where id <> v_me.id
          and (uin::text = v_query or nick ilike '%' || v_query || '%')
        order by (uin::text = v_query) desc, nick asc
        limit 30
    ) t;

    return v_result;
end;
$$;

create or replace function public.ricq_open_direct(
    p_token uuid,
    p_peer_uin bigint
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_me public.ricq_accounts;
    v_peer public.ricq_accounts;
    v_chat public.ricq_chats;
begin
    v_me := public.ricq_auth(p_token);
    if v_me.id is null then
        raise exception 'auth_failed';
    end if;

    select * into v_peer from public.ricq_accounts where uin = p_peer_uin;
    if v_peer.id is null then
        raise exception 'user_not_found';
    end if;
    if v_peer.id = v_me.id then
        raise exception 'self_chat';
    end if;

    select c.* into v_chat
    from public.ricq_chats c
    join public.ricq_members m1 on m1.chat_id = c.id and m1.account_id = v_me.id
    join public.ricq_members m2 on m2.chat_id = c.id and m2.account_id = v_peer.id
    where c.kind = 'direct'
      and (select count(*) from public.ricq_members m where m.chat_id = c.id) = 2
    limit 1;

    if v_chat.id is null then
        insert into public.ricq_chats (kind) values ('direct')
        returning * into v_chat;

        insert into public.ricq_members (chat_id, account_id)
        values (v_chat.id, v_me.id), (v_chat.id, v_peer.id);
    end if;

    return jsonb_build_object(
        'chat_id', v_chat.id,
        'peer', public.ricq_public_json(v_peer)
    );
end;
$$;

create or replace function public.ricq_chats(p_token uuid)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_me public.ricq_accounts;
    v_result jsonb;
begin
    v_me := public.ricq_auth(p_token);
    if v_me.id is null then
        raise exception 'auth_failed';
    end if;

    select coalesce(jsonb_agg(jsonb_build_object(
        'id', c.id,
        'kind', c.kind,
        'title', c.title,
        'peer', case when peer.id is null then null else public.ricq_public_json(peer) end,
        'last_text', lm.text,
        'last_kind', lm.kind,
        'last_at', lm.created_at,
        'unread', coalesce(u.cnt, 0)
    ) order by coalesce(lm.created_at, c.created_at) desc), '[]'::jsonb)
    into v_result
    from public.ricq_chats c
    join public.ricq_members me on me.chat_id = c.id and me.account_id = v_me.id
    left join lateral (
        select a.*
        from public.ricq_members m
        join public.ricq_accounts a on a.id = m.account_id
        where m.chat_id = c.id and m.account_id <> v_me.id
        limit 1
    ) peer on true
    left join lateral (
        select m.*
        from public.ricq_messages m
        where m.chat_id = c.id
        order by m.created_at desc
        limit 1
    ) lm on true
    left join lateral (
        select count(*)::int as cnt
        from public.ricq_messages m
        where m.chat_id = c.id
          and m.sender_id <> v_me.id
          and m.created_at > me.last_read_at
    ) u on true;

    return v_result;
end;
$$;

-- ---------------------------------------------------------------------------
-- Messages
-- ---------------------------------------------------------------------------

create or replace function public.ricq_messages(
    p_token uuid,
    p_chat_id uuid,
    p_before timestamptz default null,
    p_limit integer default 60
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_me public.ricq_accounts;
    v_result jsonb;
begin
    v_me := public.ricq_auth(p_token);
    if v_me.id is null then
        raise exception 'auth_failed';
    end if;

    if not exists (
        select 1 from public.ricq_members
        where chat_id = p_chat_id and account_id = v_me.id
    ) then
        raise exception 'no_access';
    end if;

    select coalesce(jsonb_agg(jsonb_build_object(
        'id', m.id,
        'chat_id', m.chat_id,
        'sender_id', m.sender_id,
        'kind', m.kind,
        'text', m.text,
        'media_url', m.media_url,
        'media_name', m.media_name,
        'media_mime', m.media_mime,
        'media_duration', m.media_duration,
        'created_at', m.created_at,
        'sender_nick', a.nick,
        'sender_avatar', a.avatar_url,
        'mine', m.sender_id = v_me.id
    ) order by m.created_at), '[]'::jsonb)
    into v_result
    from (
        select *
        from public.ricq_messages
        where chat_id = p_chat_id
          and (p_before is null or created_at < p_before)
        order by created_at desc
        limit greatest(1, least(coalesce(p_limit, 60), 100))
    ) m
    join public.ricq_accounts a on a.id = m.sender_id;

    return v_result;
end;
$$;

create or replace function public.ricq_send(
    p_token uuid,
    p_chat_id uuid,
    p_kind text,
    p_text text default null,
    p_media_url text default null,
    p_media_name text default null,
    p_media_mime text default null,
    p_media_duration integer default null
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_me public.ricq_accounts;
    v_msg public.ricq_messages;
    v_kind text := coalesce(p_kind, 'text');
begin
    v_me := public.ricq_auth(p_token);
    if v_me.id is null then
        raise exception 'auth_failed';
    end if;

    if not exists (
        select 1 from public.ricq_members
        where chat_id = p_chat_id and account_id = v_me.id
    ) then
        raise exception 'no_access';
    end if;

    if v_kind not in ('text', 'image', 'video', 'audio', 'file') then
        raise exception 'bad_kind';
    end if;
    if v_kind = 'text' and (p_text is null or btrim(p_text) = '') then
        raise exception 'empty_message';
    end if;
    if v_kind <> 'text' and (p_media_url is null or p_media_url = '') then
        raise exception 'empty_media';
    end if;

    insert into public.ricq_messages (
        chat_id, sender_id, kind, text, media_url, media_name, media_mime, media_duration
    ) values (
        p_chat_id, v_me.id, v_kind,
        nullif(btrim(coalesce(p_text, '')), ''),
        p_media_url, p_media_name, p_media_mime, p_media_duration
    )
    returning * into v_msg;

    update public.ricq_members
    set last_read_at = now()
    where chat_id = p_chat_id and account_id = v_me.id;

    return jsonb_build_object(
        'id', v_msg.id,
        'chat_id', v_msg.chat_id,
        'sender_id', v_msg.sender_id,
        'kind', v_msg.kind,
        'text', v_msg.text,
        'media_url', v_msg.media_url,
        'media_name', v_msg.media_name,
        'media_mime', v_msg.media_mime,
        'media_duration', v_msg.media_duration,
        'created_at', v_msg.created_at,
        'sender_nick', v_me.nick,
        'sender_avatar', v_me.avatar_url,
        'mine', true
    );
end;
$$;

create or replace function public.ricq_read(p_token uuid, p_chat_id uuid)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_me public.ricq_accounts;
begin
    v_me := public.ricq_auth(p_token);
    if v_me.id is null then
        raise exception 'auth_failed';
    end if;

    update public.ricq_members
    set last_read_at = now()
    where chat_id = p_chat_id and account_id = v_me.id;
end;
$$;

-- ---------------------------------------------------------------------------
-- Storage buckets for avatars and chat media
-- ---------------------------------------------------------------------------

insert into storage.buckets (id, name, public, file_size_limit)
values ('avatars', 'avatars', true, 5242880)
on conflict (id) do update set public = true;

insert into storage.buckets (id, name, public, file_size_limit)
values ('ricq-media', 'ricq-media', true, 52428800)
on conflict (id) do update set public = true;

drop policy if exists "ricq_public_read" on storage.objects;
create policy "ricq_public_read" on storage.objects
    for select using (bucket_id in ('avatars', 'ricq-media'));

drop policy if exists "ricq_public_upload" on storage.objects;
create policy "ricq_public_upload" on storage.objects
    for insert with check (bucket_id in ('avatars', 'ricq-media'));

drop policy if exists "ricq_public_update" on storage.objects;
create policy "ricq_public_update" on storage.objects
    for update using (bucket_id in ('avatars', 'ricq-media'));

-- ---------------------------------------------------------------------------
-- Permissions for the app (anon key)
-- ---------------------------------------------------------------------------

grant usage on schema public to anon;

grant execute on function public.ricq_register(text, text, text) to anon;
grant execute on function public.ricq_login(text, text) to anon;
grant execute on function public.ricq_logout(uuid) to anon;
grant execute on function public.ricq_me(uuid) to anon;
grant execute on function public.ricq_update_profile(uuid, text, text, text) to anon;
grant execute on function public.ricq_search(uuid, text) to anon;
grant execute on function public.ricq_open_direct(uuid, bigint) to anon;
grant execute on function public.ricq_chats(uuid) to anon;
grant execute on function public.ricq_messages(uuid, uuid, timestamptz, integer) to anon;
grant execute on function public.ricq_send(uuid, uuid, text, text, text, text, text, integer) to anon;
grant execute on function public.ricq_read(uuid, uuid) to anon;

-- Done.
