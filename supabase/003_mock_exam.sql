-- MLT Exam: secure mock test foundation
create table if not exists public.exams (
 id uuid primary key default gen_random_uuid(),
 title text not null,
 subject text not null default 'All Subjects',
 duration_minutes integer not null check(duration_minutes between 1 and 300),
 marks_per_question numeric(6,2) not null default 1,
 negative_marks numeric(6,2) not null default 0,
 is_published boolean not null default false,
 created_by uuid not null default auth.uid() references auth.users(id),
 created_at timestamptz not null default now()
);
create table if not exists public.exam_questions (
 exam_id uuid not null references public.exams(id) on delete cascade,
 question_id uuid not null references public.questions(id) on delete restrict,
 position integer not null,
 primary key(exam_id, question_id),
 unique(exam_id, position)
);
create table if not exists public.exam_attempts (
 id uuid primary key default gen_random_uuid(),
 exam_id uuid not null references public.exams(id),
 student_id uuid not null default auth.uid() references auth.users(id),
 started_at timestamptz not null default now(),
 submitted_at timestamptz,
 score numeric(10,2),
 correct_count integer,
 wrong_count integer,
 status text not null default 'in_progress' check(status in ('in_progress','submitted')),
 unique(exam_id, student_id, started_at)
);
create table if not exists public.exam_attempt_answers (
 attempt_id uuid not null references public.exam_attempts(id) on delete cascade,
 question_id uuid not null references public.questions(id),
 selected_option integer check(selected_option between 0 and 3),
 primary key(attempt_id, question_id)
);
alter table public.exams enable row level security;
alter table public.exam_questions enable row level security;
alter table public.exam_attempts enable row level security;
alter table public.exam_attempt_answers enable row level security;
revoke all on public.exams, public.exam_questions, public.exam_attempts, public.exam_attempt_answers from anon, authenticated;
grant select,insert,update,delete on public.exams, public.exam_questions to authenticated;
grant select on public.exam_attempts to authenticated;
grant select,insert,update on public.exam_attempt_answers to authenticated;
drop policy if exists "Admin manages exams" on public.exams;
create policy "Admin manages exams" on public.exams for all to authenticated using((select public.current_user_role())='admin') with check((select public.current_user_role())='admin');
drop policy if exists "Students read published exams" on public.exams;
create policy "Students read published exams" on public.exams for select to authenticated using(is_published and (select public.current_user_role())='student');
drop policy if exists "Admin manages exam questions" on public.exam_questions;
create policy "Admin manages exam questions" on public.exam_questions for all to authenticated using((select public.current_user_role())='admin') with check((select public.current_user_role())='admin');
drop policy if exists "Students read published exam question links" on public.exam_questions;
create policy "Students read published exam question links" on public.exam_questions for select to authenticated using(exists(select 1 from public.exams e where e.id=exam_id and e.is_published) and (select public.current_user_role())='student');
drop policy if exists "Students read own attempts" on public.exam_attempts;
create policy "Students read own attempts" on public.exam_attempts for select to authenticated using(student_id=auth.uid() and (select public.current_user_role())='student');
drop policy if exists "Students manage own answers" on public.exam_attempt_answers;
create policy "Students manage own answers" on public.exam_attempt_answers for all to authenticated using(exists(select 1 from public.exam_attempts a where a.id=attempt_id and a.student_id=auth.uid() and a.status='in_progress')) with check(exists(select 1 from public.exam_attempts a where a.id=attempt_id and a.student_id=auth.uid() and a.status='in_progress'));
create or replace function public.start_mock_exam(p_exam_id uuid)
returns jsonb language plpgsql security definer set search_path=public as $$
declare v_attempt uuid; v_exam exams%rowtype; v_questions jsonb;
begin
 if auth.uid() is null or public.current_user_role()<>'student' then raise exception 'Student access required'; end if;
 select * into v_exam from exams where id=p_exam_id and is_published;
 if not found then raise exception 'Exam not available'; end if;
 insert into exam_attempts(exam_id,student_id) values(p_exam_id,auth.uid()) returning id into v_attempt;
 select coalesce(jsonb_agg(jsonb_build_object('id',q.id,'subject',q.subject,'topic',q.topic,'question_text',q.question_text,'options',q.options) order by eq.position),'[]'::jsonb)
 into v_questions from exam_questions eq join questions q on q.id=eq.question_id where eq.exam_id=p_exam_id;
 return jsonb_build_object('attempt_id',v_attempt,'title',v_exam.title,'duration_minutes',v_exam.duration_minutes,'marks_per_question',v_exam.marks_per_question,'negative_marks',v_exam.negative_marks,'questions',v_questions);
end $$;
create or replace function public.submit_mock_exam(p_attempt_id uuid,p_answers jsonb)
returns jsonb language plpgsql security definer set search_path=public as $$
declare v_exam_id uuid; v_marks numeric; v_negative numeric; v_correct int; v_wrong int; v_score numeric;
begin
 select a.exam_id,e.marks_per_question,e.negative_marks into v_exam_id,v_marks,v_negative
 from exam_attempts a join exams e on e.id=a.exam_id
 where a.id=p_attempt_id and a.student_id=auth.uid() and a.status='in_progress' and auth.uid() is not null;
 if not found then raise exception 'Attempt not found or already submitted'; end if;
 insert into exam_attempt_answers(attempt_id,question_id,selected_option)
 select p_attempt_id,(x->>'question_id')::uuid,(x->>'selected_option')::int from jsonb_array_elements(p_answers) x
 on conflict(attempt_id,question_id) do update set selected_option=excluded.selected_option;
 select count(*) filter(where aa.selected_option=q.correct_option),
        count(*) filter(where aa.selected_option is not null and aa.selected_option<>q.correct_option)
 into v_correct,v_wrong
 from exam_questions eq join questions q on q.id=eq.question_id
 left join exam_attempt_answers aa on aa.question_id=q.id and aa.attempt_id=p_attempt_id
 where eq.exam_id=v_exam_id;
 v_score=greatest(0,(v_correct*v_marks)-(v_wrong*v_negative));
 update exam_attempts set submitted_at=now(),status='submitted',score=v_score,correct_count=v_correct,wrong_count=v_wrong where id=p_attempt_id;
 return jsonb_build_object('score',v_score,'correct',v_correct,'wrong',v_wrong,'total',(select count(*) from exam_questions where exam_id=v_exam_id));
end $$;
revoke all on function public.start_mock_exam(uuid) from public;
revoke all on function public.submit_mock_exam(uuid,jsonb) from public;
grant execute on function public.start_mock_exam(uuid) to authenticated;
grant execute on function public.submit_mock_exam(uuid,jsonb) to authenticated;
