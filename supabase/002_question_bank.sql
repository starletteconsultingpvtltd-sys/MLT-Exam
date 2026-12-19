-- MLT Exam question bank
-- Run once in Supabase Dashboard > SQL Editor after 001_identity_and_roles.sql.

create table if not exists public.questions (
    id uuid primary key default gen_random_uuid(),
    subject text not null,
    topic text not null default '',
    question_text text not null,
    options jsonb not null,
    correct_option integer not null check (correct_option between 0 and 3),
    explanation text not null default '',
    difficulty text not null default 'Medium'
        check (difficulty in ('Easy', 'Medium', 'Hard', 'Advanced')),
    is_published boolean not null default false,
    created_by uuid not null default auth.uid() references auth.users(id),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint question_options_four check (
        jsonb_typeof(options) = 'array' and jsonb_array_length(options) = 4
    )
);

alter table public.questions enable row level security;

revoke all on public.questions from anon, authenticated;
grant select, insert, update, delete on public.questions to authenticated;

drop policy if exists "Admins manage questions" on public.questions;
create policy "Admins manage questions"
    on public.questions for all to authenticated
    using ((select public.current_user_role()) = 'admin')
    with check ((select public.current_user_role()) = 'admin');

drop policy if exists "Students read published questions" on public.questions;
create policy "Students read published questions"
    on public.questions for select to authenticated
    using (
        is_published = true
        and (select public.current_user_role()) = 'student'
    );

create index if not exists questions_subject_topic_idx
    on public.questions (subject, topic);
create index if not exists questions_published_idx
    on public.questions (is_published, created_at desc);
