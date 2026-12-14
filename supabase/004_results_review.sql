-- MLT Exam: result analytics and secure answer review
-- Run once in Supabase Dashboard > SQL Editor after 003_mock_exam.sql.

create or replace function public.review_mock_attempt(p_attempt_id uuid)
returns jsonb
language plpgsql
security definer
set search_path=public
as $$
declare v_attempt public.exam_attempts%rowtype; v_result jsonb;
begin
 select * into v_attempt from public.exam_attempts where id=p_attempt_id;
 if not found or v_attempt.status<>'submitted' then
   raise exception 'Submitted attempt not found';
 end if;
 if auth.uid() is null then raise exception 'Authentication required'; end if;
 if v_attempt.student_id<>auth.uid() and public.current_user_role()<>'admin' then
   raise exception 'Not allowed to review this attempt';
 end if;
 select jsonb_build_object(
   'attempt_id',v_attempt.id,
   'score',v_attempt.score,
   'correct_count',v_attempt.correct_count,
   'wrong_count',v_attempt.wrong_count,
   'questions',coalesce(jsonb_agg(jsonb_build_object(
      'id',q.id,
      'question_text',q.question_text,
      'options',q.options,
      'selected_option',aa.selected_option,
      'correct_option',q.correct_option,
      'explanation',q.explanation
   ) order by eq.position),'[]'::jsonb)
 ) into v_result
 from public.exam_questions eq
 join public.questions q on q.id=eq.question_id
 left join public.exam_attempt_answers aa on aa.attempt_id=v_attempt.id and aa.question_id=q.id
 where eq.exam_id=v_attempt.exam_id;
 return v_result;
end;
$$;

create or replace function public.admin_mock_results()
returns jsonb
language plpgsql
security definer
set search_path=public
as $$
declare v_result jsonb;
begin
 if auth.uid() is null or public.current_user_role()<>'admin' then
   raise exception 'Admin access required';
 end if;
 select coalesce(jsonb_agg(jsonb_build_object(
   'attempt_id',a.id,
   'student_email',u.email,
   'exam_title',e.title,
   'subject',e.subject,
   'score',a.score,
   'correct_count',a.correct_count,
   'wrong_count',a.wrong_count,
   'status',a.status,
   'submitted_at',a.submitted_at
 ) order by a.started_at desc),'[]'::jsonb)
 into v_result
 from public.exam_attempts a
 join public.exams e on e.id=a.exam_id
 join auth.users u on u.id=a.student_id;
 return v_result;
end;
$$;

revoke all on function public.review_mock_attempt(uuid) from public;
revoke all on function public.admin_mock_results() from public;
grant execute on function public.review_mock_attempt(uuid) to authenticated;
grant execute on function public.admin_mock_results() to authenticated;
