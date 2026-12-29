create table if not exists public.mdp_codes (
  email text primary key, code text not null, expire timestamptz not null,
  essais int not null default 0, envoye_le timestamptz not null default now()
);
alter table public.mdp_codes enable row level security;
revoke all on public.mdp_codes from anon, authenticated;
grant all on public.mdp_codes to service_role;

create or replace function public.creer_code_mdp(p_email text) returns text
language plpgsql security definer set search_path = public, extensions as $$
declare v_mail text := lower(trim(p_email)); v_code text;
begin
  if not exists (select 1 from membres where lower(email) = v_mail) then return null; end if;
  if exists (select 1 from mdp_codes where email = v_mail and envoye_le > now() - interval '30 seconds') then return null; end if;
  v_code := lpad(((('x' || encode(gen_random_bytes(4), 'hex'))::bit(32)::bigint) % 1000000)::text, 6, '0');
  insert into mdp_codes(email, code, expire) values (v_mail, v_code, now() + interval '15 minutes')
    on conflict (email) do update set code = excluded.code, expire = excluded.expire, essais = 0, envoye_le = now();
  return v_code;
end $$;
revoke execute on function public.creer_code_mdp(text) from public, anon, authenticated;
grant execute on function public.creer_code_mdp(text) to service_role;

create or replace function public.reinitialiser_mdp(p_email text, p_code text, p_mdp text) returns boolean
language plpgsql security definer set search_path = public, extensions as $$
declare v_mail text := lower(trim(p_email)); c mdp_codes%rowtype;
begin
  if length(p_mdp) < 8 then return false; end if;
  select * into c from mdp_codes where email = v_mail for update;
  if not found or c.expire < now() or c.essais >= 5 then return false; end if;
  if c.code <> trim(p_code) then
    update mdp_codes set essais = essais + 1 where email = v_mail;
    return false;
  end if;
  update membres_secret set mdp_hash = crypt(p_mdp, gen_salt('bf'))
    where membre_id = (select id from membres where lower(email) = v_mail);
  delete from mdp_codes where email = v_mail;
  delete from connexion_essais where email = v_mail;
  return true;
end $$;
grant execute on function public.reinitialiser_mdp(text, text, text) to anon;
