-- MLT Exam: server-authoritative mock exam timer and restart-safe attempt timestamp.
-- Run this migration once in Supabase Dashboard > SQL Editor.

create or replace function public.start_mock_exam(p_exam_id uuid)
returns jsonb
language plpgsql
security definer
set search_path=public
as $$
declare
  v_attempt uuid;
  v_started_at timestamptz;
  v_exam public.exams%rowtype;
  v_questions jsonb;
begin
  if auth.uid() is null or public.current_user_role()<>'student' then
    raise exception 'Student access required';
  end if;

  select * into v_exam
  from public.exams
  where id=p_exam_id and is_published;

  if not found then
    raise exception 'Exam not available';
  end if;

  insert into public.exam_attempts(exam_id,student_id)
  values(p_exam_id,auth.uid())
  returning id,started_at into v_attempt,v_started_at;

  select coalesce(
    jsonb_agg(
      jsonb_build_object(
        'id',q.id,
        'subject',q.subject,
        'topic',q.topic,
        'question_text',q.question_text,
        'options',q.options
      ) order by eq.position
    ),
    '[]'::jsonb
  )
  into v_questions
  from public.exam_questions eq
  join public.questions q on q.id=eq.question_id
  where eq.exam_id=p_exam_id;

  return jsonb_build_object(
    'attempt_id',v_attempt,
    'title',v_exam.title,
    'duration_minutes',v_exam.duration_minutes,
    'marks_per_question',v_exam.marks_per_question,
    'negative_marks',v_exam.negative_marks,
    'started_at_epoch',extract(epoch from v_started_at)::bigint,
    'questions',v_questions
  );
end;
$$;

revoke all on function public.start_mock_exam(uuid) from public;
grant execute on function public.start_mock_exam(uuid) to authenticated;
