-- MLT Exam: subject catalogue for admin-managed, subject-wise learning.
-- Run once in Supabase SQL Editor after migrations 001-006.

create table if not exists public.subjects (
    id uuid primary key default gen_random_uuid(),
    name text not null,
    description text not null default '',
    is_published boolean not null default true,
    created_by uuid not null default auth.uid() references auth.users(id),
    created_at timestamptz not null default now(),
    constraint subjects_name_not_blank check (length(trim(name)) > 0)
);

create unique index if not exists subjects_name_ci_unique
    on public.subjects (lower(name));

alter table public.subjects enable row level security;
revoke all on public.subjects from anon, authenticated;
grant select, insert, update, delete on public.subjects to authenticated;

drop policy if exists "Admins manage subjects" on public.subjects;
create policy "Admins manage subjects"
    on public.subjects for all to authenticated
    using ((select public.current_user_role()) = 'admin')
    with check ((select public.current_user_role()) = 'admin');

drop policy if exists "Students read published subjects" on public.subjects;
create policy "Students read published subjects"
    on public.subjects for select to authenticated
    using (is_published = true and (select public.current_user_role()) = 'student');
