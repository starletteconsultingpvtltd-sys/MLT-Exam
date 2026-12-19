-- Standardize question difficulty values for the live question bank.
-- Safe to run in Supabase SQL Editor after the existing question-bank migrations.

alter table public.questions
    drop constraint if exists questions_difficulty_check,
    drop constraint if exists questions_difficulty_check1;

update public.questions
set difficulty = case
    when lower(trim(coalesce(difficulty, ''))) in ('easy', 'beginner') then 'Easy'
    when lower(trim(coalesce(difficulty, ''))) in ('medium', 'moderate', 'normal', '') then 'Medium'
    when lower(trim(coalesce(difficulty, ''))) in ('hard', 'difficult', 'very hard', 'advanced clinical application') then 'Hard'
    when lower(trim(coalesce(difficulty, ''))) in ('advanced', 'expert') then 'Advanced'
    else 'Medium'
end;

alter table public.questions
    alter column difficulty set default 'Medium';

alter table public.questions
    add constraint questions_difficulty_check
    check (difficulty in ('Easy', 'Medium', 'Hard', 'Advanced'));
