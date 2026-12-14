# Supabase setup for MLT Exam

## GitHub Actions secrets
The Android workflow reads these repository Actions secrets:
- `SUPABASE_URL`: the MLT-Exam Supabase project URL.
- `SUPABASE_PUBLISHABLE_KEY`: the project's publishable key.

They are exposed as `BuildConfig.SUPABASE_URL` and
`BuildConfig.SUPABASE_PUBLISHABLE_KEY`. A publishable key is intended for
client apps. Never put a Supabase secret key or service_role key in the APK.

## Initialize the database
Run `supabase/001_identity_and_roles.sql` once in Supabase Dashboard > SQL Editor.
Every new account receives the student role. Role records are not writable by app users.

## First administrator
1. Create the intended admin account through Supabase Auth once signup is available.
2. In SQL Editor, uncomment and run the promotion UPDATE in the migration, replacing
   `YOUR_ADMIN_EMAIL` with the trusted account email.
3. Never promote based on client-provided signup metadata.

This change establishes secure role storage and build-time configuration. Signup/login
screens and the exam catalogue are the next app-development phase.


## Question bank
After the identity migration has been applied, run `supabase/002_question_bank.sql`
in Supabase Dashboard > SQL Editor. This creates the question bank and row-level
security policies. Only accounts whose database role is `admin` can create or
manage questions. Students can read only published questions.

The Admin Dashboard's Question Bank tile opens the question-entry screen. Add a
subject, question, four options, select the correct option, and optionally add
an explanation. Questions are saved as drafts by default; enable "Publish for
students" to make them available to student accounts.

If you have not promoted an administrator yet, create the intended account first,
then run this in SQL Editor, replacing the email:
```sql
update private.user_roles
set role = 'admin'
where user_id = (
  select id from auth.users where email = 'YOUR_ADMIN_EMAIL'
);
```
