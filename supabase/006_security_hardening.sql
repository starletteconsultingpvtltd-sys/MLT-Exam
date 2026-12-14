-- MLT Exam security hardening: hide answer keys from student REST queries,
-- grade practice answers through a protected RPC, and enforce mock-test deadlines.
-- Run once in Supabase Dashboard > SQL Editor after migrations 001-005.

-- Students can read published question content, but never the answer key.
revoke select on public.questions from authenticated;
grant select (
  id, subject, topic, question_text, options, explanation,
  difficulty, is_published, created_by, created_at, updated_at
) on public.questions to authenticated;

-- Practice grading happens on the server; the answer key is never returned by
-- the question-list endpoint.
create or replace function public.check_practice_answer(
  p_question_id uuid,
  p_selected_option integer
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_correct integer;
  v_explanation text;
begin
  if auth.uid() is null or public.current_user_role() <> 'student' then
    raise exception 'Student access required';
  end if;

  if p_selected_option is null or p_selected_option not between 0 and 3 then
    raise exception 'Select a valid answer';
  end if;

  select q.correct_option, q.explanation
    into v_correct, v_explanation
  from public.questions q
  where q.id = p_question_id and q.is_published = true;

  if not found then
    raise exception 'Question not available';
  end if;

  return jsonb_build_object(
    'is_correct', p_selected_option = v_correct,
    'correct_option', v_correct,
    'explanation', coalesce(v_explanation, '')
  );
end;
$$;

revoke all on function public.check_practice_answer(uuid, integer) from public, anon;
grant execute on function public.check_practice_answer(uuid, integer) to authenticated;

-- Replace submission with strict server-side deadline enforcement.
-- Late submissions are finalized as expired with zero marks; late client answers
-- are not accepted. Only answers belonging to this exam are saved and graded.
create or replace function public.submit_mock_exam(
  p_attempt_id uuid,
  p_answers jsonb
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_exam_id uuid;
  v_started_at timestamptz;
  v_duration integer;
  v_marks numeric;
  v_negative numeric;
  v_correct integer := 0;
  v_wrong integer := 0;
  v_score numeric := 0;
  v_total integer := 0;
begin
  if auth.uid() is null or public.current_user_role() <> 'student' then
    raise exception 'Student access required';
  end if;

  select a.exam_id, a.started_at, e.duration_minutes,
         e.marks_per_question, e.negative_marks
    into v_exam_id, v_started_at, v_duration, v_marks, v_negative
  from public.exam_attempts a
  join public.exams e on e.id = a.exam_id
  where a.id = p_attempt_id
    and a.student_id = auth.uid()
    and a.status = 'in_progress'
  for update of a;

  if not found then
    raise exception 'Attempt not found or already submitted';
  end if;

  select count(*) into v_total
  from public.exam_questions eq
  where eq.exam_id = v_exam_id;

  if clock_timestamp() > v_started_at + make_interval(mins => v_duration) then
    update public.exam_attempts
       set submitted_at = v_started_at + make_interval(mins => v_duration),
           status = 'submitted',
           score = 0,
           correct_count = 0,
           wrong_count = 0
     where id = p_attempt_id;

    return jsonb_build_object(
      'score', 0, 'correct', 0, 'wrong', 0,
      'total', v_total, 'expired', true
    );
  end if;

  if p_answers is not null and jsonb_typeof(p_answers) <> 'array' then
    raise exception 'Invalid answer payload';
  end if;

  insert into public.exam_attempt_answers(attempt_id, question_id, selected_option)
  select p_attempt_id, eq.question_id, (x->>'selected_option')::integer
  from jsonb_array_elements(coalesce(p_answers, '[]'::jsonb)) x
  join public.exam_questions eq
    on eq.exam_id = v_exam_id
   and eq.question_id::text = x->>'question_id'
  where x->>'question_id' ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
    and x->>'selected_option' ~ '^[0-3]$'
  on conflict (attempt_id, question_id)
  do update set selected_option = excluded.selected_option;

  select
    count(*) filter (where aa.selected_option = q.correct_option),
    count(*) filter (
      where aa.selected_option is not null
        and aa.selected_option <> q.correct_option
    )
  into v_correct, v_wrong
  from public.exam_questions eq
  join public.questions q on q.id = eq.question_id
  left join public.exam_attempt_answers aa
    on aa.question_id = q.id and aa.attempt_id = p_attempt_id
  where eq.exam_id = v_exam_id;

  v_score := greatest(0, (v_correct * v_marks) - (v_wrong * v_negative));

  update public.exam_attempts
     set submitted_at = clock_timestamp(),
         status = 'submitted',
         score = v_score,
         correct_count = v_correct,
         wrong_count = v_wrong
   where id = p_attempt_id;

  return jsonb_build_object(
    'score', v_score, 'correct', v_correct,
    'wrong', v_wrong, 'total', v_total, 'expired', false
  );
end;
$$;

revoke all on function public.submit_mock_exam(uuid, jsonb) from public, anon;
grant execute on function public.submit_mock_exam(uuid, jsonb) to authenticated;
