# Release verification checklist

The order-notification integration spans the Android app, Supabase, and the Cloudflare Worker.

- [x] Android FCM message service and native incoming-order screen are in the Android source.
- [x] Android registers FCM tokens for the authenticated Supabase account and refreshes rotated tokens.
- [x] Supabase validates notification ownership and retrieves active Android device tokens.
- [x] Supabase emits push events for seller calls, driver assignment calls, and delivery progress.
- [x] Cloudflare Worker source is versioned under `cloudflare/order-push/worker.js`.
- [x] Supabase SQL source is versioned under `supabase/migrations/`.
- [x] Worker health endpoint and no-device webhook path were checked through Supabase pg_net.
- [ ] Firebase service-account OAuth must pass before real FCM delivery can be considered verified.
- [ ] Install the built APK and verify real lock-screen/background delivery on seller, courier, and buyer devices.
