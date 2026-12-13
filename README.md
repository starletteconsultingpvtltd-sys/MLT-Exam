# MLT Exam — Android foundation

Native Android starter for the MLT Exam project.

## Current phase
- Kotlin + Jetpack Compose app shell
- MLT Exam home dashboard and bottom navigation
- GitHub Actions workflow to build a debug APK with JDK 17
- No backend credentials or payment secrets are included

## Build
Run `gradle assembleDebug` with JDK 17 and Android SDK installed, or use the GitHub Actions workflow.

## Next phases
1. Supabase project configuration and database/RLS
2. Student email/password authentication
3. Secure Super Admin provisioning and admin console
4. Test series, question bank and exam engine
5. Results, analytics and payment gateway integration

Do not put Supabase service-role keys, payment secret keys, or webhook secrets in the Android app.
