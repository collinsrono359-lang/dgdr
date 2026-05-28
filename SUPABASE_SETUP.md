# ChatWorld — Supabase Setup Guide

## 1. Create a Supabase Project
Go to https://supabase.com, create a new project, and note your:
- **Project URL** (e.g. `https://xxxx.supabase.co`)
- **Anon Key** (public key)
- **Service Role Key** (keep secret — used by edge functions only)

## 2. Configure local.properties
In your Android project root, add to `local.properties`:
```
SUPABASE_URL=https://xxxx.supabase.co
SUPABASE_ANON_KEY=eyJhbGci...
GOOGLE_WEB_CLIENT_ID=xxxx.apps.googleusercontent.com
```

## 3. Run the SQL Migration
In Supabase Dashboard → SQL Editor, paste and run:
```
supabase/migrations/001_initial_schema.sql
```
This creates all tables, RLS policies, triggers, and storage buckets.

## 4. Deploy Edge Functions
Install the Supabase CLI, then:
```bash
supabase link --project-ref <your-ref>

# Set secrets for edge functions
supabase secrets set FCM_SERVER_KEY=your-fcm-key

# Deploy all functions
supabase functions deploy send-notification
supabase functions deploy handle-invite
supabase functions deploy anti-spam
supabase functions deploy update-presence
```

## 5. Enable Realtime
In Supabase Dashboard → Database → Replication:
- Enable realtime for: `users`, `conversations`, `messages`, `group_members`,
  `group_join_requests`, `notifications`

## 6. Storage Buckets (auto-created by migration)
- `media` — chat media files (images, video, audio, PDF) — max 50MB
- `avatars` — user profile photos — max 5MB
- `group-photos` — group cover images — max 10MB

## 7. Firebase FCM (Push Notifications only)
1. Create a Firebase project
2. Add your Android app with package `com.chatworld.app`
3. Download `google-services.json` → put in `app/` folder
4. Copy the Server Key → use as `FCM_SERVER_KEY` in Supabase secrets

## 8. Google Sign-In
1. Enable Google provider in Supabase → Auth → Providers
2. Copy your Google Web Client ID to `local.properties`

## Key Features Implemented
- ✅ Real Supabase data (no mocks)
- ✅ RLS policies on all tables (SQL injection protection)
- ✅ Presence indicators (green dot + last seen)
- ✅ Chatbox send fix (Supabase, not Firebase Storage)
- ✅ Group roles (Owner, Admin, Moderator, Member)
- ✅ Group invite links with QR code
- ✅ Approval-based group joining
- ✅ Group privacy settings (public/private, invite-only, hidden members)
- ✅ Group categories and searchable groups
- ✅ Anti-spam rate limiting (DB + edge function)
- ✅ Edge functions: send-notification, handle-invite, anti-spam, update-presence
- ✅ Error defender (friendly errors, no crashes)
- ✅ Full SQL migration with all triggers and functions
