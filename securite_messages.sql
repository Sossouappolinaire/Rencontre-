-- Sessions : l'application envoie un jeton (en-tête x-session ou x-admin) à chaque requête
create table if not exists public.sessions (
  jeton_hash text primary key,
  membre_id uuid references public.membres(id) on delete cascade, -- vide = administrateur
  expire timestamptz not null default now() + interval '180 days'
);
alter table public.sessions enable row level security;
revoke all on public.sessions from anon, authenticated;

create or replace function public.nouveau_jeton(p_membre uuid) returns text
language plpgsql security definer set search_path = public, extensions as $$
declare j text := encode(gen_random_bytes(32), 'hex');
begin
  delete from sessions where expire < now();
  insert into sessions(jeton_hash, membre_id) values (encode(digest(j, 'sha256'), 'hex'), p_membre);
  return j;
end $$;
revoke execute on function public.nouveau_jeton(uuid) from public, anon, authenticated;

create or replace function public.ouvrir_session(p_email text, p_mdp text) returns json
language plpgsql security definer set search_path = public, extensions as $$
declare v uuid := connexion_mdp(p_email, p_mdp);
begin
  if v is null then return null; end if;
  return json_build_object('id', v, 'jeton', nouveau_jeton(v));
end $$;

create or replace function public.admin_ouvrir_session(p_identifiant text, p_mdp text) returns text
language plpgsql security definer set search_path = public, extensions as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return null; end if;
  return nouveau_jeton(null);
end $$;

create or replace function public.moi() returns uuid
language sql stable security definer set search_path = public, extensions as $$
  select s.membre_id from sessions s join membres m on m.id = s.membre_id and m.statut = 'actif'
  where s.jeton_hash = encode(digest(nullif(current_setting('request.headers', true), '')::json->>'x-session', 'sha256'), 'hex')
    and s.expire > now()
$$;

create or replace function public.est_admin() returns boolean
language sql stable security definer set search_path = public, extensions as $$
  select exists (select 1 from sessions s where s.membre_id is null and s.expire > now()
    and s.jeton_hash = encode(digest(nullif(current_setting('request.headers', true), '')::json->>'x-admin', 'sha256'), 'hex'))
$$;

-- Un nouveau mot de passe ferme les anciennes sessions
create or replace function public.fermer_sessions() returns trigger
language plpgsql security definer set search_path = public as $$
begin delete from sessions where membre_id = new.membre_id; return new; end $$;
revoke execute on function public.fermer_sessions() from public, anon, authenticated;
drop trigger if exists trg_fermer_sessions on public.membres_secret;
create trigger trg_fermer_sessions after update on public.membres_secret for each row execute function public.fermer_sessions();

-- Chacun ne donne que son propre accord
create or replace function public.controler_accord() returns trigger
language plpgsql set search_path = public as $$
begin
  if current_user = 'anon' and (
       (new.accord_a is distinct from old.accord_a and public.moi() is distinct from old.membre_a)
    or (new.accord_b is distinct from old.accord_b and public.moi() is distinct from old.membre_b)) then
    raise exception 'Action interdite.';
  end if;
  return new;
end $$;
drop trigger if exists trg_accord on public.conversations;
create trigger trg_accord before update on public.conversations for each row execute function public.controler_accord();

-- Numéros de téléphone interdits : 8 chiffres ou plus, même séparés par des espaces, points, tirets…
create or replace function public.interdire_numeros() returns trigger
language plpgsql set search_path = public as $$
begin
  if new.texte ~ '([0-9][^[:alnum:]/]{0,3}){7}[0-9]' then
    raise exception 'Les numéros de téléphone sont interdits dans les messages.';
  end if;
  return new;
end $$;
drop trigger if exists trg_numeros on public.messages;
create trigger trg_numeros before insert on public.messages for each row execute function public.interdire_numeros();

drop policy if exists c_lire on public.conversations;
drop policy if exists c_creer on public.conversations;
drop policy if exists c_maj on public.conversations;
create policy c_lire on public.conversations for select to anon
  using (public.est_admin() or public.moi() in (membre_a, membre_b));
create policy c_creer on public.conversations for insert to anon
  with check (public.moi() in (membre_a, membre_b)
    and (select count(*) from public.membres m where m.id in (membre_a, membre_b) and m.statut = 'actif') = 2);
create policy c_maj on public.conversations for update to anon
  using (statut = 'ouverte' and public.moi() in (membre_a, membre_b))
  with check (public.moi() in (membre_a, membre_b));

drop policy if exists msg_lire on public.messages;
drop policy if exists msg_envoyer on public.messages;
drop policy if exists msg_vider on public.messages;
create policy msg_lire on public.messages for select to anon using (public.est_admin() or exists (
  select 1 from public.conversations c where c.id = conversation_id and public.moi() in (c.membre_a, c.membre_b)));
create policy msg_envoyer on public.messages for insert to anon with check (expediteur = public.moi() and exists (
  select 1 from public.conversations c where c.id = conversation_id and c.statut = 'ouverte'
    and public.moi() in (c.membre_a, c.membre_b)));
create policy msg_vider on public.messages for update to anon
  using (expediteur <> public.moi() and exists (select 1 from public.conversations c
    where c.id = conversation_id and public.moi() in (c.membre_a, c.membre_b)))
  with check (photo_b64 is null);

grant select on public.messages to anon;
grant insert (conversation_id, expediteur, texte, a_photo, photo_b64) on public.messages to anon;
grant update (photo_b64) on public.messages to anon;
