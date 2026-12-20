# JAJANINfood order notification flow

- Seller calls use `new_order_call`.
- Driver assignment calls use `driver_assignment_call`.
- Buyer and merchant progress updates use `order_update`, `delivery_update`, and `driver_accepted`.
- Android registers the authenticated device FCM token through the existing Supabase Edge Function.
- FCM token refreshes are registered again using the stored authenticated Supabase session.
- Existing checkout, GPS, order tracking, and delivery assignment tables remain the source of truth.
