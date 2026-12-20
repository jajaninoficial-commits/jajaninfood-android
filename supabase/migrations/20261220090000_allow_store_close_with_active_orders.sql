-- Allow a merchant to close the storefront even while existing orders are active.
-- Existing orders and fulfillment records remain unchanged and manageable.
create or replace function public.seller_set_store_open(p_store_id uuid, p_is_open boolean)
returns boolean
language plpgsql
security definer
set search_path to ''
as $function$
declare
  v_store public.seller_stores%rowtype;
begin
  if auth.uid() is null then
    raise exception 'Login mitra diperlukan.' using errcode='28000';
  end if;

  select * into v_store
  from public.seller_stores
  where id = p_store_id
    and owner_id = auth.uid()
    and verification_status = 'approved'
    and is_active = true
  for update;

  if not found then
    raise exception 'Toko tidak ditemukan, belum disetujui, atau tidak aktif.' using errcode='42501';
  end if;

  -- Closing only blocks new checkouts. It does not cancel or alter active orders.
  update public.seller_stores
  set is_open = p_is_open
  where id = p_store_id and owner_id = auth.uid();

  return p_is_open;
end;
$function$;
