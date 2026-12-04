-- 워치노트 무브먼트·모델 통계 (Supabase, 2026-12-02 v2)
-- Supabase 대시보드 → SQL Editor → New query에 전체를 붙여 넣고 Run 한 번. 여러 번 실행해도 안전하다(처음이든 v1 위에 덮어쓰든).
-- 설계: 표(readings)는 앱이 직접 읽거나 쓸 수 없게 완전히 잠그고(RLS 켜고 권한 없음), 아래 함수로만 넣고 읽는다.
--       함수는 값 범위·횟수·글자를 검사하고, 통계는 서로 다른 폰 5대 미만이면 내주지 않는다.
-- 비교 그룹: 모델(model) → 무브먼트(movement) → 진동수(bphNNNNN). 모델은 앱 목록의 id이거나, 직접 입력한 이름에서 만든 'u-…' 키.

create table if not exists public.readings (
  id          bigint generated always as identity primary key,
  device      uuid        not null,                       -- 폰마다 앱이 만든 무작위 ID (계정·이름과 무관)
  movement    text        not null,                       -- 무브먼트 키(eta2824) 또는 진동수 그룹(bph28800)
  bph         int         not null,
  cls         text        not null check (cls in ('flat', 'vert')),   -- flat = 다이얼이 천장/바닥, vert = 세운 자세
  rate        real,
  amp         real,
  be          real,
  created_at  timestamptz not null default now()
);
alter table public.readings add column if not exists model text;     -- v2: 시계 모델 id (없을 수 있음)
create index if not exists readings_mov_idx on public.readings (movement, cls, created_at);
create index if not exists readings_dev_idx on public.readings (device, created_at);
create index if not exists readings_model_idx on public.readings (model, cls, created_at) where model is not null;

-- 직접 입력한 모델의 이름표. approved = true 가 되어야 통계 화면에 공개된다(내 카드에는 항상 내 입력이 보임).
create table if not exists public.model_labels (
  key         text primary key,                           -- 'u-hamiltonkhakipioneer'
  label       text        not null,                       -- 처음 들어온 철자
  approved    boolean     not null default false,
  created_at  timestamptz not null default now()
);

alter table public.readings     enable row level security;   -- 정책이 하나도 없으므로 아무도 직접 접근 못 함
alter table public.model_labels enable row level security;
revoke all on public.readings, public.model_labels from anon, authenticated;

-- 1) 측정값 하나 올리기 ------------------------------------------------------------
drop function if exists public.submit_reading(uuid, text, int, text, real, real, real);
create or replace function public.submit_reading(
  p_device uuid, p_movement text, p_bph int, p_cls text, p_rate real, p_amp real, p_be real,
  p_model text default null, p_label text default null
) returns boolean
language plpgsql security definer set search_path = public as $$
declare v_label text;
begin
  if p_device is null or p_movement !~ '^[a-z0-9]{2,24}$' then return false; end if;
  if p_bph not in (14400, 18000, 19800, 21600, 25200, 28800, 36000) then return false; end if;
  if p_cls not in ('flat', 'vert') then return false; end if;
  if p_amp is not null and (p_amp < 130 or p_amp > 370) then return false; end if;
  if p_be is not null and (p_be < 0 or p_be > 10) then return false; end if;
  if p_rate is not null and (p_rate < -300 or p_rate > 300) then return false; end if;
  if p_amp is null and p_be is null and p_rate is null then return false; end if;
  -- 모델: 목록 id(영소문자·숫자·하이픈) 또는 직접 입력 키 u-…(영소문자·숫자). 직접 입력은 이름표가 필요하다
  if p_model is not null then
    if p_model !~ '^([a-z0-9][a-z0-9-]{1,39}|u-[a-z0-9]{3,40})$' then return false; end if;
    if p_model like 'u-%' then
      v_label := btrim(regexp_replace(coalesce(p_label, ''), '\s+', ' ', 'g'));
      if char_length(v_label) < 2 or char_length(v_label) > 60 then return false; end if;
      if v_label ~ '[<>@\\/{}\[\]|;"]' or v_label ~* '(https?:|www\.|\.com|\.kr)' or v_label ~ '[0-9]{7,}' then return false; end if;
    end if;
  end if;
  -- 남용 방지: 기기당 하루 30건·전체 1,500건, 전체 하루 3만 건
  if (select count(*) from readings where device = p_device and created_at > now() - interval '1 day') >= 30 then return false; end if;
  if (select count(*) from readings where device = p_device) >= 1500 then return false; end if;
  if (select count(*) from readings where created_at > now() - interval '1 day') >= 30000 then return false; end if;
  if p_model like 'u-%' then
    insert into model_labels (key, label) values (p_model, v_label) on conflict (key) do nothing;
  end if;
  insert into readings (device, movement, bph, cls, rate, amp, be, model) values (p_device, p_movement, p_bph, p_cls, p_rate, p_amp, p_be, p_model);
  return true;
end $$;

-- 2) 비교 그룹 하나에서 내 위치 (모델·무브먼트·진동수 공통) ---------------------------------
-- 기기마다 최근 180일 중앙값을 하나씩 만들어 비교한다(한 사람이 많이 올려도 한 표).
-- better_*: 내가 다른 기기 중 몇 %보다 좋은가(진폭은 높을수록, 비트 에러는 낮을수록, 오차 흩어짐은 작을수록)
create or replace function public._group_rank(p_col text, p_key text, p_cls text, p_device uuid)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare v jsonb;
begin
  if p_col not in ('movement', 'model') then raise exception 'bad column'; end if;
  execute format($q$
    with d as (
      select device,
             percentile_cont(0.5) within group (order by amp)  as amp,
             percentile_cont(0.5) within group (order by be)   as be,
             case when count(rate) >= 3 then stddev_samp(rate) end as spread
      from readings
      where %I = $1 and cls = $2 and created_at > now() - interval '180 days'
      group by device),
    me as (select * from d where device = $3),
    o as (select * from d where device <> $3)
    select jsonb_build_object(
        'n', (select count(*) from d), 'ready', (select count(*) from d) >= 5,
        'amp_p25', (select percentile_cont(0.25) within group (order by amp) from d), 'amp_p50', (select percentile_cont(0.5) within group (order by amp) from d), 'amp_p75', (select percentile_cont(0.75) within group (order by amp) from d),
        'be_p25',  (select percentile_cont(0.25) within group (order by be) from d),  'be_p50',  (select percentile_cont(0.5) within group (order by be) from d),  'be_p75',  (select percentile_cont(0.75) within group (order by be) from d),
        'my_amp', (select amp from me), 'my_be', (select be from me), 'my_spread', (select spread from me),
        'better_amp',    (select round(100.0 * count(*) filter (where o.amp < me.amp)       / nullif(count(o.amp), 0))    from o, me),
        'better_be',     (select round(100.0 * count(*) filter (where o.be > me.be)         / nullif(count(o.be), 0))     from o, me),
        'better_spread', (select round(100.0 * count(*) filter (where o.spread > me.spread) / nullif(count(o.spread), 0)) from o, me))
  $q$, p_col) into v using p_key, p_cls, p_device;
  -- 기기 5대 미만이면 인원수만 알려 준다 (적은 표본에서 개인을 유추하지 못하게)
  -- 5대 미만이면 평균·분위수는 주지 않고, 호출한 기기 자신의 값과 순서(better_*)만 준다 (다른 사람 값은 나가지 않음)
  if (v->>'n')::int < 5 then return jsonb_build_object('n', (v->>'n')::int, 'ready', false, 'my_amp', v->'my_amp', 'my_be', v->'my_be', 'my_spread', v->'my_spread', 'better_amp', v->'better_amp', 'better_be', v->'better_be', 'better_spread', v->'better_spread'); end if;
  return v;
end $$;

create or replace function public.movement_rank(p_movement text, p_cls text, p_device uuid)
returns jsonb language sql stable security definer set search_path = public as $$
  select public._group_rank('movement', p_movement, p_cls, p_device);
$$;
create or replace function public.model_rank(p_model text, p_cls text, p_device uuid)
returns jsonb language sql stable security definer set search_path = public as $$
  select public._group_rank('model', p_model, p_cls, p_device);
$$;

-- 3) 통계 화면 (기기 5대 이상인 그룹만) ------------------------------------------------
-- kind = 'movement' | 'model'. 직접 입력 모델(u-…)은 승인된 것만, label 은 그때만 채워진다.
drop function if exists public.movement_board();
create or replace function public.movement_board()
returns table (kind text, grp text, label text, cls text, n bigint, amp_p25 double precision, amp_p50 double precision, amp_p75 double precision, be_p50 double precision, rate_p50 double precision)
language sql stable security definer set search_path = public as $$
  with src as (
    select 'movement'::text as kind, movement as grp, cls, device, amp, be, rate, created_at from readings
    union all
    select 'model', model, cls, device, amp, be, rate, created_at from readings where model is not null),
  d as (
    select kind, grp, cls, device,
           percentile_cont(0.5) within group (order by amp)  as amp,
           percentile_cont(0.5) within group (order by be)   as be,
           percentile_cont(0.5) within group (order by rate) as rate
    from src where created_at > now() - interval '180 days'
    group by kind, grp, cls, device)
  select d.kind, d.grp, l.label, d.cls, count(*),
         percentile_cont(0.25) within group (order by d.amp), percentile_cont(0.5) within group (order by d.amp), percentile_cont(0.75) within group (order by d.amp),
         percentile_cont(0.5) within group (order by d.be), percentile_cont(0.5) within group (order by d.rate)
  from d left join model_labels l on l.key = d.grp
  where d.kind = 'movement' or d.grp not like 'u-%' or l.approved
  group by d.kind, d.grp, l.label, d.cls having count(*) >= 5
  order by count(*) desc, d.grp;
$$;

-- 4) 내가 올린 값 모두 지우기 (공유를 끌 때) ------------------------------------------
create or replace function public.forget_device(p_device uuid) returns integer
language plpgsql security definer set search_path = public as $$
declare c int;
begin delete from readings where device = p_device; get diagnostics c = row_count; return c; end $$;

-- 5) 오래된 값 정리 (1년 지난 값, 쓰이지 않는 이름표) — 필요할 때 SQL Editor에서 직접: select public.purge_old();
create or replace function public.purge_old() returns integer
language plpgsql security definer set search_path = public as $$
declare c int;
begin
  delete from readings where created_at < now() - interval '365 days'; get diagnostics c = row_count;
  delete from model_labels l where not l.approved and not exists (select 1 from readings r where r.model = l.key);
  return c;
end $$;

-- 6) 운영자용: 직접 입력 모델 후보 (앱에서는 볼 수 없다. SQL Editor에서 실행)
--    select * from public.custom_candidates;                                  -- 많이 입력된 순
--    update public.model_labels set approved = true where key = 'u-…';         -- 통계 화면에 공개
--    update public.model_labels set label = '바른 이름' where key = 'u-…';     -- 이름 고치기
--    delete from public.model_labels where key = 'u-…';                        -- 거부(이름표만 지움)
create or replace view public.custom_candidates with (security_invoker = true) as
  select m.key, m.label, m.approved, count(distinct r.device) as devices, count(*) as readings, max(r.created_at) as last_at
  from model_labels m left join readings r on r.model = m.key
  group by m.key, m.label, m.approved
  order by devices desc, readings desc;
revoke all on public.custom_candidates from anon, authenticated;

-- 앱(anon 키)은 아래 함수만 호출할 수 있다
revoke all on function public.submit_reading(uuid, text, int, text, real, real, real, text, text) from public;
revoke all on function public._group_rank(text, text, text, uuid) from public, anon, authenticated;   -- Supabase grants anon directly by default
revoke all on function public.movement_rank(text, text, uuid) from public;
revoke all on function public.model_rank(text, text, uuid) from public;
revoke all on function public.movement_board() from public;
revoke all on function public.forget_device(uuid) from public;
revoke all on function public.purge_old() from public, anon, authenticated;
grant execute on function public.submit_reading(uuid, text, int, text, real, real, real, text, text) to anon, authenticated;
grant execute on function public.movement_rank(text, text, uuid) to anon, authenticated;
grant execute on function public.model_rank(text, text, uuid) to anon, authenticated;
grant execute on function public.movement_board() to anon, authenticated;
grant execute on function public.forget_device(uuid) to anon, authenticated;
