-- MLT Exam database foundation (review and apply in Supabase SQL Editor).
-- This schema intentionally does not create a public admin signup path.
create extension if not exists pgcrypto;

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  full_name text,
  created_at timestamptz not null default now()
);

create table if not exists public.exam_categories (
  id uuid primary key default gen_random_uuid(),
  title text not null,
  description text,
  is_published boolean not null default false,
  created_at timestamptz not null default now()
);

create table if not exists public.test_series (
  id uuid primary key default gen_random_uuid(),
  category_id uuid references public.exam_categories(id) on delete set null,
  title text not null,
  description text,
  is_paid boolean not null default false,
  price_paise integer not null default 0 check (price_paise >= 0),
  validity_days integer check (validity_days is null or validity_days > 0),
  is_published boolean not null default false,
  created_at timestamptz not null default now()
);

create table if not exists public.sections (
  id uuid primary key default gen_random_uuid(),
  series_id uuid not null references public.test_series(id) on delete cascade,
  title text not null,
  sort_order integer not null default 0
);

create table if not exists public.tests (
  id uuid primary key default gen_random_uuid(),
  section_id uuid not null references public.sections(id) on delete cascade,
  title text not null,
  duration_minutes integer not null default 30 check (duration_minutes > 0),
  marks_per_question numeric(6,2) not null default 1,
  negative_marks numeric(6,2) not null default 0,
  is_published boolean not null default false,
  created_at timestamptz not null default now()
);

create table if not exists public.questions (
  id uuid primary key default gen_random_uuid(),
  category_id uuid references public.exam_categories(id) on delete set null,
  subject text,
  topic text,
  difficulty text not null default 'Medium' check (difficulty in ('Easy','Medium','Hard','Advanced')),
  language text not null default 'en',
  question_text text not null,
  option_a text not null,
  option_b text not null,
  option_c text not null,
  option_d text not null,
  correct_option char(1) not null check (correct_option in ('A','B','C','D')),
  explanation text,
  created_at timestamptz not null default now()
);

create table if not exists public.test_questions (
  test_id uuid not null references public.tests(id) on delete cascade,
  question_id uuid not null references public.questions(id) on delete cascade,
  sort_order integer not null default 0,
  primary key (test_id, question_id)
);

create table if not exists public.exam_attempts (
  id uuid primary key default gen_random_uuid(),
  test_id uuid not null references public.tests(id),
  student_id uuid not null references auth.users(id),
  started_at timestamptz not null default now(),
  submitted_at timestamptz,
  status text not null default 'in_progress' check (status in ('in_progress','submitted','expired')),
  obtained_marks numeric(8,2),
  total_marks numeric(8,2)
);

create table if not exists public.attempt_answers (
  attempt_id uuid not null references public.exam_attempts(id) on delete cascade,
  question_id uuid not null references public.questions(id),
  selected_option char(1) check (selected_option in ('A','B','C','D')),
  marked_for_review boolean not null default false,
  primary key (attempt_id, question_id)
);

create table if not exists public.orders (
  id uuid primary key default gen_random_uuid(),
  student_id uuid not null references auth.users(id),
  series_id uuid not null references public.test_series(id),
  amount_paise integer not null check (amount_paise > 0),
  currency text not null default 'INR',
  status text not null default 'created' check (status in ('created','pending','paid','failed','refunded')),
  provider_order_id text unique,
  created_at timestamptz not null default now()
);

create table if not exists public.payments (
  id uuid primary key default gen_random_uuid(),
  order_id uuid not null references public.orders(id),
  provider_payment_id text unique,
  amount_paise integer not null,
  status text not null check (status in ('pending','captured','failed','refunded')),
  verified_at timestamptz,
  created_at timestamptz not null default now()
);

create table if not exists public.student_entitlements (
  id uuid primary key default gen_random_uuid(),
  student_id uuid not null references auth.users(id),
  series_id uuid not null references public.test_series(id),
  order_id uuid references public.orders(id),
  starts_at timestamptz not null default now(),
  expires_at timestamptz,
  unique(student_id, series_id, order_id)
);

-- Enable RLS now; detailed role-aware policies and secure grading/payment
-- functions are added in the backend integration phase before live use.
alter table public.profiles enable row level security;
alter table public.exam_categories enable row level security;
alter table public.test_series enable row level security;
alter table public.sections enable row level security;
alter table public.tests enable row level security;
alter table public.questions enable row level security;
alter table public.test_questions enable row level security;
alter table public.exam_attempts enable row level security;
alter table public.attempt_answers enable row level security;
alter table public.orders enable row level security;
alter table public.payments enable row level security;
alter table public.student_entitlements enable row level security;

-- Important: RLS is enabled but policies are intentionally not opened here.
-- Add policies/functions in the next phase. Do not expose answer keys to students.
