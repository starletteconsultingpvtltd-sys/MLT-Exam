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
