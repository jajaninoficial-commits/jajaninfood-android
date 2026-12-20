-- Production synchronization record for the JAJANINfood order push pipeline.
-- This migration uses existing order, fulfillment, assignment, token and notification tables.
-- It does not create, drop, or replace any business data tables.

drop function if exists public.get_order_push_tokens(uuid, uuid, text);

create or replace function public.get_order_push_tokens(
  p_user_id uuid, p_order_id uuid, p_secret text, p_notification_type text
)
returns jsonb language plpgsql security definer set search_path = ''
as $function$
declare v_secret text; v_tokens jsonb;
begin
  select decrypted_secret into v_secret from vault.decrypted_secrets
  where name='JAJANINFOOD_ORDER_PUSH_WEBHOOK_SECRET' limit 1;
  if v_secret is null or p_secret is distinct from v_secret then raise exception 'not authorized'; end if;
  if p_notification_type not in ('new_order_call','driver_assignment_call','order_update','delivery_update','driver_accepted') then
    raise exception 'invalid notification type';
  end if;
  if not exists(select 1 from public.user_notifications n where n.user_id=p_user_id and n.related_order_id=p_order_id and n.notification_type=p_notification_type) then
    raise exception 'notification not found';
  end if;
  select coalesce(jsonb_agg(t.token),'[]'::jsonb) into v_tokens
  from private.device_push_tokens t
  where t.owner_id=p_user_id and t.platform='android' and t.is_active=true;
  return v_tokens;
end;
$function$;

grant execute on function public.get_order_push_tokens(uuid,uuid,text,text) to anon, authenticated;

create or replace function private.dispatch_seller_order_push()
returns trigger language plpgsql security definer set search_path = ''
as $function$
declare v_secret text;
begin
  if new.notification_type not in ('new_order_call','driver_assignment_call','order_update','delivery_update','driver_accepted')
     or new.related_order_id is null then return new; end if;
  select decrypted_secret into v_secret from vault.decrypted_secrets
  where name='JAJANINFOOD_ORDER_PUSH_WEBHOOK_SECRET' limit 1;
  if v_secret is null or length(v_secret)<32 then
    raise warning 'JAJANINfood push skipped: webhook secret is not configured in Vault'; return new;
  end if;
  begin
    perform net.http_post(
      url := 'https://jajaninfood-order-push.jajaninfood.workers.dev/webhook',
      body := jsonb_build_object('user_id',new.user_id,'order_id',new.related_order_id,
        'title',new.title,'message',new.message,'notification_type',new.notification_type),
      params := '{}'::jsonb,
      headers := jsonb_build_object('content-type','application/json','x-order-push-secret',v_secret),
      timeout_milliseconds := 5000
    );
  exception when others then
    raise warning 'JAJANINfood push enqueue failed for notification %: %',new.id,SQLERRM;
  end;
  return new;
end;
$function$;

drop trigger if exists trg_dispatch_seller_order_push on public.user_notifications;
create trigger trg_dispatch_seller_order_push
after insert on public.user_notifications
for each row
when (new.notification_type in ('new_order_call','driver_assignment_call','order_update','delivery_update','driver_accepted'))
execute function private.dispatch_seller_order_push();

create or replace function private.push_driver_assignment_call()
returns trigger language plpgsql security definer set search_path = ''
as $function$
declare v_order public.orders%rowtype; v_title text; v_message text;
begin
  if new.status<>'assigned' or new.courier_id is null then return new; end if;
  if tg_op='UPDATE' and old.status is not distinct from new.status and old.courier_id is not distinct from new.courier_id then return new; end if;
  select * into v_order from public.orders where id=new.order_id;
  v_title:='Panggilan tugas pengantaran';
  v_message:='Ada tugas pengantaran pesanan '||coalesce(v_order.order_code,'JAJANINfood')||' yang menunggu respons Anda.';
  insert into public.user_notifications(user_id,notification_type,title,message,related_order_id)
  values(new.courier_id,'driver_assignment_call',v_title,v_message,new.order_id);
  if v_order.buyer_id is not null then
    insert into public.user_notifications(user_id,notification_type,title,message,related_order_id)
    values(v_order.buyer_id,'delivery_update','Driver ditugaskan',
      'Driver telah ditugaskan untuk mengambil dan mengantarkan pesanan Anda.',new.order_id);
  end if;
  return new;
end;
$function$;

create or replace function private.notify_assignment_participants()
returns trigger language plpgsql security definer set search_path = ''
as $function$
declare v_order public.orders%rowtype; v_title text; v_message text; v_type text;
begin
  if tg_op='INSERT' then return new; end if;
  if new.accepted_at is distinct from old.accepted_at and new.accepted_at is not null then
    v_type:='driver_accepted'; v_title:='Driver menerima tugas';
    v_message:='Driver telah menerima tugas pengantaran pesanan.';
  elsif new.status is distinct from old.status then
    v_type:='delivery_update'; v_title:='Pembaruan pengantaran';
    v_message:=case new.status
      when 'picked_up' then 'Pesanan sudah diambil oleh driver.'
      when 'on_delivery' then 'Driver sedang menuju lokasi tujuan.'
      when 'delivered' then 'Pesanan sudah sampai. Pengantaran selesai; konfirmasi pembayaran COD diproses admin bila berlaku.'
      when 'cancelled' then 'Tugas pengantaran dibatalkan atau ditolak dan perlu penugasan berikutnya.'
      else 'Status pengantaran diperbarui.' end;
  else return new; end if;
  select * into v_order from public.orders where id=new.order_id;
  if v_order.buyer_id is not null then
    insert into public.user_notifications(user_id,notification_type,title,message,related_order_id)
    values(v_order.buyer_id,v_type,v_title,v_message,new.order_id);
  end if;
  insert into public.user_notifications(user_id,notification_type,title,message,related_order_id)
  select distinct ss.owner_id,v_type,v_title,v_message,new.order_id
  from public.order_items oi join public.seller_stores ss on ss.id=oi.store_id
  where oi.order_id=new.order_id;
  if v_type='driver_accepted' or new.status in ('delivered','cancelled') then
    insert into public.user_notifications(user_id,notification_type,title,message,related_order_id)
    select ur.user_id,v_type,v_title,v_message,new.order_id from public.user_roles ur where ur.role='admin';
  end if;
  return new;
end;
$function$;

create or replace function private.dispatch_order_to_online_courier(p_order_id uuid)
returns uuid language plpgsql security definer set search_path = ''
as $function$
declare
  v_order public.orders%rowtype; v_admin_id uuid; v_courier_id uuid; v_assignment_id uuid;
  v_existing_status text; v_pickup_lat numeric; v_pickup_lon numeric;
begin
  select * into v_order from public.orders where id=p_order_id for update;
  if not found
     or not ((v_order.payment_method='COD' and v_order.payment_status='cod_due') or v_order.payment_status='paid')
     or v_order.status not in ('confirmed','preparing') then return null; end if;
  if not exists(select 1 from private.order_store_fulfillments f where f.order_id=p_order_id)
     or exists(select 1 from private.order_store_fulfillments f where f.order_id=p_order_id and f.status not in ('accepted','preparing','ready')) then return null; end if;
  select avg(s.latitude),avg(s.longitude) into v_pickup_lat,v_pickup_lon
  from private.order_store_fulfillments f join public.seller_stores s on s.id=f.store_id
  where f.order_id=p_order_id and s.latitude is not null and s.longitude is not null;
  select da.status into v_existing_status from public.delivery_assignments da where da.order_id=p_order_id for update;
  if found and v_existing_status<>'cancelled' then return null; end if;
  select ur.user_id into v_admin_id from public.user_roles ur where ur.role='admin' order by ur.assigned_at limit 1;
  if v_admin_id is null then return null; end if;
  select av.user_id into v_courier_id
  from public.driver_availability av
  join public.user_roles rr on rr.user_id=av.user_id and rr.role='courier'
  join public.courier_locations cl on cl.courier_id=av.user_id
  where av.is_online is true and cl.latitude between -90 and 90 and cl.longitude between -180 and 180
    and not exists(select 1 from public.delivery_assignments x where x.courier_id=av.user_id and x.status in ('assigned','picked_up','on_delivery'))
    and not exists(select 1 from private.driver_assignment_attempts x where x.order_id=p_order_id and x.courier_id=av.user_id)
  order by case when v_pickup_lat is not null and v_pickup_lon is not null then
    6371*2*asin(sqrt(power(sin(radians((cl.latitude-v_pickup_lat)/2)),2)+cos(radians(v_pickup_lat))*cos(radians(cl.latitude))*power(sin(radians((cl.longitude-v_pickup_lon)/2)),2)))
    else 0 end,cl.updated_at desc,av.updated_at desc,av.user_id
  limit 1 for update of av skip locked;
  if v_courier_id is null then
    if not exists(select 1 from public.user_notifications n where n.user_id=v_admin_id and n.related_order_id=p_order_id and n.notification_type='driver_dispatch_waiting' and n.is_read=false) then
      insert into public.user_notifications(user_id,notification_type,title,message,related_order_id)
      values(v_admin_id,'driver_dispatch_waiting','Menunggu driver online',
        'Semua toko sudah menerima pesanan, tetapi belum ada driver online dengan lokasi yang tersedia. Penugasan menunggu driver tersedia.',p_order_id);
    end if;
    return null;
  end if;
  if v_existing_status='cancelled' then
    update public.delivery_assignments set courier_id=v_courier_id,assigned_by=v_admin_id,status='assigned',
      assigned_at=now(),accepted_at=null,picked_up_at=null,delivered_at=null,courier_note=null,updated_at=now()
    where order_id=p_order_id returning id into v_assignment_id;
  else
    insert into public.delivery_assignments(order_id,courier_id,assigned_by,status)
    values(p_order_id,v_courier_id,v_admin_id,'assigned') on conflict(order_id) do nothing returning id into v_assignment_id;
  end if;
  if v_assignment_id is null then return null; end if;
  insert into private.driver_assignment_attempts(order_id,courier_id,assignment_id,status)
  values(p_order_id,v_courier_id,v_assignment_id,'offered')
  on conflict(order_id,courier_id) do update set assignment_id=excluded.assignment_id,status='offered',updated_at=now();
  -- The assignment trigger creates one driver call and one buyer tracking notification.
  return v_assignment_id;
end;
$function$;

create or replace function public.admin_assign_courier(p_order_id uuid,p_courier_id uuid)
returns uuid language plpgsql security definer set search_path = ''
as $function$
declare v_id uuid; v_existing_status text; v_is_online boolean;
begin
  if auth.uid() is null or not private.is_admin() then raise exception 'Hanya admin yang dapat menugaskan kurir' using errcode='42501'; end if;
  if not exists(select 1 from public.user_roles where user_id=p_courier_id and role='courier') then raise exception 'Akun belum memiliki peran kurir'; end if;
  select av.is_online into v_is_online from public.driver_availability av where av.user_id=p_courier_id for update;
  if not found or v_is_online is not true then raise exception 'Driver sedang OFFLINE. Pilih driver yang berstatus ONLINE.'; end if;
  if not exists(select 1 from public.orders where id=p_order_id and status in ('confirmed','preparing')) then raise exception 'Pesanan belum dapat ditugaskan ke kurir'; end if;
  select status into v_existing_status from public.delivery_assignments where order_id=p_order_id for update;
  if found then
    if v_existing_status<>'cancelled' then raise exception 'Pesanan sudah memiliki tugas driver aktif atau selesai.'; end if;
    update public.delivery_assignments set courier_id=p_courier_id,assigned_by=auth.uid(),status='assigned',
      assigned_at=now(),accepted_at=null,picked_up_at=null,delivered_at=null,courier_note=null,updated_at=now()
    where order_id=p_order_id returning id into v_id;
  else
    insert into public.delivery_assignments(order_id,courier_id,assigned_by) values(p_order_id,p_courier_id,auth.uid()) returning id into v_id;
  end if;
  -- Assignment trigger creates the driver's call and buyer's tracking notification.
  return v_id;
end;
$function$;

create or replace function public.courier_accept_assignment(p_assignment_id uuid)
returns void language plpgsql security definer set search_path = ''
as $function$
declare v_uid uuid:=auth.uid(); v_is_online boolean; v_order_id uuid; v_status text; v_accepted_at timestamptz;
begin
  if v_uid is null or not exists(select 1 from public.user_roles where user_id=v_uid and role='courier') then
    raise exception 'Akun driver tidak valid.' using errcode='42501';
  end if;
  select da.is_online into v_is_online from public.driver_availability da where da.user_id=v_uid for update;
  if not found or v_is_online is not true then raise exception 'Aktifkan status ONLINE sebelum menerima tugas.'; end if;
  select da.order_id,da.status,da.accepted_at into v_order_id,v_status,v_accepted_at
  from public.delivery_assignments da where da.id=p_assignment_id and da.courier_id=v_uid for update;
  if not found or v_status<>'assigned' then raise exception 'Tugas tidak ditemukan atau sudah tidak tersedia.'; end if;
  if v_accepted_at is null then
    update public.delivery_assignments set accepted_at=now(),updated_at=now()
    where id=p_assignment_id and courier_id=v_uid and status='assigned' and accepted_at is null;
    if not found then raise exception 'Tugas berubah saat diterima. Muat ulang daftar tugas.'; end if;
  end if;
  update private.driver_assignment_attempts set status='accepted',updated_at=now()
  where order_id=v_order_id and courier_id=v_uid;
  update public.user_notifications set is_read=true
  where user_id=v_uid and related_order_id=v_order_id and notification_type in ('order_update','driver_assignment_call');
end;
$function$;

drop trigger if exists trg_push_driver_assignment_call on public.delivery_assignments;
create trigger trg_push_driver_assignment_call
after insert or update of status on public.delivery_assignments
for each row when (new.status='assigned')
execute function private.push_driver_assignment_call();

drop trigger if exists trg_notify_assignment_participants on public.delivery_assignments;
create trigger trg_notify_assignment_participants
after update of status,accepted_at on public.delivery_assignments
for each row execute function private.notify_assignment_participants();
