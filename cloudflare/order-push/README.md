# Order push Worker

This is the source currently deployed as `jajaninfood-order-push`.

## Routes

- `GET /health` — reports whether required bindings are present; never returns secret values.
- `GET /health/fcm` — validates Firebase service-account OAuth. Requires the `x-order-push-secret` header.
- `POST /webhook` — accepts a Supabase notification event, checks the webhook secret, asks the existing Supabase RPC for authorized Android tokens, and sends data-only FCM messages.

## Required Worker bindings

Configure these in Cloudflare Worker settings. Never commit their values:

- `ORDER_WEBHOOK_SECRET` (secret; must match the Supabase Vault secret `JAJANINFOOD_ORDER_PUSH_WEBHOOK_SECRET`)
- `FIREBASE_PROJECT_ID` (plain text; `jajaninfood-ad11c`)
- `FIREBASE_CLIENT_EMAIL` (secret)
- `FIREBASE_PRIVATE_KEY` (secret; service-account private key in PEM/PKCS8 format, or service-account JSON containing `private_key`)
- `SUPABASE_URL` (plain text)
- `SUPABASE_ANON_KEY` (publishable/anon API key; used only as the `apikey` header)

## Notification types

- `new_order_call`
- `driver_assignment_call`
- `order_update`
- `delivery_update`
- `driver_accepted`

Call notifications use high-priority FCM delivery; order progress messages use normal priority. Android decides how to display these through its notification channels and native order-call screen.

Do not send test webhooks to a real registered token unless a test call to that device is intended.
