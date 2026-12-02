-- 워치노트 무브먼트 통계 (Supabase, 2026-12-02)
-- Supabase 대시보드 → SQL Editor → New query에 전체를 붙여 넣고 Run 한 번.
-- 설계: 표(readings)는 앱이 직접 읽거나 쓸 수 없게 완전히 잠그고(RLS 켜고 권한 없음),
--       아래 함수 5개로만 넣고 읽는다. 함수는 값 범위·횟수를 검사하고, 통계는 기기 5대 미만이면 내주지 않는다.

create table if not exists public.readings (
  id          bigint generated always as identity primary key,
  device      uuid        not null,                       -- 폰마다 앱이 만든 무작위 ID (계정·이름과 무관)
  movement    text        not null,                       -- 무브먼트 키 예: eta2824, mt54
  bph         int         not null,
  cls         text        not null check (cls in ('flat', 'vert')),   -- flat = 다이얼이 천장/바닥, vert = 세운 자세
  rate        real,
  amp         real,
  be          real,
  created_at  timestamptz not null default now()
);
create index if not exists readings_mov_idx on public.readings (movement, cls, created_at);
create index if not exists readings_dev_idx on public.readings (device, created_at);

alter table public.readings enable row level security;     -- 정책이 하나도 없으므로 아무도 직접 접근 못 함
revoke all on public.readings from anon, authenticated;

-- 1) 측정값 하나 올리기 ------------------------------------------------------------
create or replace function public.submit_reading(
  p_device uuid, p_movement text, p_bph int, p_cls text, p_rate real, p_amp real, p_be real
) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  if p_device is null or p_movement !~ '^[a-z0-9]{2,24}$' then return false; end if;
  if p_bph not in (14400, 18000, 19800, 21600, 25200, 28800, 36000) then return false; end if;
  if p_cls not in ('flat', 'vert') then return false; end if;
  if p_amp is not null and (p_amp < 130 or p_amp > 370) then return false; end if;
  if p_be is not null and (p_be < 0 or p_be > 10) then return false; end if;
  if p_rate is not null and (p_rate < -300 or p_rate > 300) then return false; end if;
  if p_amp is null and p_be is null and p_rate is null then return false; end if;
  -- 남용 방지: 기기당 하루 30건·전체 1,500건, 전체 하루 3만 건
  if (select count(*) from readings where device = p_device and created_at > now() - interval '1 day') >= 30 then return false; end if;
  if (select count(*) from readings where device = p_device) >= 1500 then return false; end if;
  if (select count(*) from readings where created_at > now() - interval '1 day') >= 30000 then return false; end if;
  insert into readings (device, movement, bph, cls, rate, amp, be) values (p_device, p_movement, p_bph, p_cls, p_rate, p_amp, p_be);
  return true;
end $$;

-- 2) 내 시계가 같은 무브먼트에서 어느 정도인가 ---------------------------------------
-- 기기마다 최근 180일 중앙값을 하나씩 만들어 비교한다(한 사람이 많이 올려도 한 표).
-- better_*: 내가 다른 기기 중 몇 %보다 좋은가(진폭은 높을수록, 비트 에러는 낮을수록, 오차 흩어짐은 작을수록)
create or replace function public.movement_rank(p_movement text, p_cls text, p_device uuid)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare v jsonb;
begin
  with d as (
    select device,
           percentile_cont(0.5) within group (order by amp)  as amp,
           percentile_cont(0.5) within group (order by be)   as be,
           case when count(rate) >= 3 then stddev_samp(rate) end as spread
    from readings
    where movement = p_movement and cls = p_cls and created_at > now() - interval '180 days'
    group by device),
  me as (select * from d where device = p_device),
  o as (select * from d where device <> p_device)
  select jsonb_build_object(
      'n', (select count(*) from d), 'ready', (select count(*) from d) >= 5,
      'amp_p25', (select percentile_cont(0.25) within group (order by amp) from d), 'amp_p50', (select percentile_cont(0.5) within group (order by amp) from d), 'amp_p75', (select percentile_cont(0.75) within group (order by amp) from d),
      'be_p25',  (select percentile_cont(0.25) within group (order by be) from d),  'be_p50',  (select percentile_cont(0.5) within group (order by be) from d),  'be_p75',  (select percentile_cont(0.75) within group (order by be) from d),
      'my_amp', (select amp from me), 'my_be', (select be from me), 'my_spread', (select spread from me),
      'better_amp',    (select round(100.0 * count(*) filter (where o.amp < me.amp)       / nullif(count(o.amp), 0))    from o, me),
      'better_be',     (select round(100.0 * count(*) filter (where o.be > me.be)         / nullif(count(o.be), 0))     from o, me),
      'better_spread', (select round(100.0 * count(*) filter (where o.spread > me.spread) / nullif(count(o.spread), 0)) from o, me)
    ) into v;
  -- 기기 5대 미만이면 인원수만 알려 준다 (적은 표본에서 개인을 유추하지 못하게)
  if (v->>'n')::int < 5 then return jsonb_build_object('n', (v->>'n')::int, 'ready', false); end if;
  return v;
end $$;

-- 3) 무브먼트별 통계 화면 (기기 5대 이상인 것만) ---------------------------------------
create or replace function public.movement_board()
returns table (movement text, cls text, n bigint, amp_p25 double precision, amp_p50 double precision, amp_p75 double precision, be_p50 double precision, rate_p50 double precision)
language sql stable security definer set search_path = public as $$
  with d as (
    select movement, cls, device,
           percentile_cont(0.5) within group (order by amp)  as amp,
           percentile_cont(0.5) within group (order by be)   as be,
           percentile_cont(0.5) within group (order by rate) as rate
    from readings where created_at > now() - interval '180 days'
    group by movement, cls, device)
  select movement, cls, count(*),
         percentile_cont(0.25) within group (order by amp), percentile_cont(0.5) within group (order by amp), percentile_cont(0.75) within group (order by amp),
         percentile_cont(0.5) within group (order by be), percentile_cont(0.5) within group (order by rate)
  from d group by movement, cls having count(*) >= 5
  order by count(*) desc, movement;
$$;

-- 4) 내가 올린 값 모두 지우기 (공유를 끌 때) ------------------------------------------
create or replace function public.forget_device(p_device uuid) returns integer
language plpgsql security definer set search_path = public as $$
declare c int;
begin delete from readings where device = p_device; get diagnostics c = row_count; return c; end $$;

-- 5) 오래된 값 정리 (1년 지난 값) — 필요할 때 SQL Editor에서 직접 실행: select public.purge_old();
create or replace function public.purge_old() returns integer
language plpgsql security definer set search_path = public as $$
declare c int;
begin delete from readings where created_at < now() - interval '365 days'; get diagnostics c = row_count; return c; end $$;
revoke all on function public.purge_old() from public, anon, authenticated;

-- 앱(anon 키)은 아래 네 함수만 호출할 수 있다
revoke all on function public.submit_reading(uuid, text, int, text, real, real, real) from public;
revoke all on function public.movement_rank(text, text, uuid) from public;
revoke all on function public.movement_board() from public;
revoke all on function public.forget_device(uuid) from public;
grant execute on function public.submit_reading(uuid, text, int, text, real, real, real) to anon, authenticated;
grant execute on function public.movement_rank(text, text, uuid) to anon, authenticated;
grant execute on function public.movement_board() to anon, authenticated;
grant execute on function public.forget_device(uuid) to anon, authenticated;
