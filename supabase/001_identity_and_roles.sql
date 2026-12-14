-- MLT Exam: secure identity and role foundation
-- Run this entire file once in Supabase Dashboard > SQL Editor.

create schema if not exists private;

create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    full_name text not null default '',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table if not exists private.user_roles (
    user_id uuid primary key references auth.users(id) on delete cascade,
    role text not null default 'student' check (role in ('student', 'admin')),
    created_at timestamptz not null default now()
);

alter table public.profiles enable row level security;
alter table private.user_roles enable row level security;

create or replace function private.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    insert into public.profiles (id, full_name)
    values (new.id, coalesce(new.raw_user_meta_data ->> 'full_name', ''))
    on conflict (id) do nothing;

    insert into private.user_roles (user_id, role)
    values (new.id, 'student')
    on conflict (user_id) do nothing;

    return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
    after insert on auth.users
    for each row execute procedure private.handle_new_user();

drop policy if exists "Read own profile" on public.profiles;
create policy "Read own profile"
    on public.profiles for select to authenticated
    using ((select auth.uid()) = id);

drop policy if exists "Update own profile name" on public.profiles;
create policy "Update own profile name"
    on public.profiles for update to authenticated
    using ((select auth.uid()) = id)
    with check ((select auth.uid()) = id);

revoke all on public.profiles from anon, authenticated;
grant select on public.profiles to authenticated;
grant update (full_name) on public.profiles to authenticated;

revoke all on schema private from public, anon, authenticated;
revoke all on private.user_roles from public, anon, authenticated;

create or replace function public.current_user_role()
returns text
language sql
stable
security definer
set search_path = ''
as $$
    select role from private.user_roles
    where user_id = (select auth.uid())
    limit 1;
$$;

revoke all on function public.current_user_role() from public, anon;
grant execute on function public.current_user_role() to authenticated;

-- After the intended admin signs up, promote only that trusted email in SQL Editor:
-- update private.user_roles set role = 'admin'
-- where user_id = (select id from auth.users where email = 'YOUR_ADMIN_EMAIL');

-- Verify from SQL Editor:
-- select u.email, r.role from auth.users u
-- join private.user_roles r on r.user_id = u.id;
