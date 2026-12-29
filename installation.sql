create extension if not exists pgcrypto with schema extensions;

create table public.membres (
  id uuid primary key default gen_random_uuid(),
  nom text not null, prenom text not null,
  pays text not null, pays_code text not null,
  email text not null, whatsapp text not null,
  sexe text not null check (sexe in ('homme','femme')),
  cherche text not null check (cherche in ('homme','femme')),
  photo_url text, mdp text,
  age int not null check (age between 18 and 99),
  taille_cm int, profession text, description text,
  statut text not null default 'demande_code' check (statut in ('demande_code','code_envoye','actif','refuse')),
  en_couple boolean not null default false,
  video_url text, video_ok boolean not null default false,
  vu_le timestamptz,
  cree_le timestamptz not null default now()
);
create unique index membres_email_uq on public.membres (lower(email));

create table public.membres_secret (
  membre_id uuid primary key references public.membres(id) on delete cascade deferrable initially deferred,
  mdp_hash text not null
);
create table public.membres_code (
  membre_id uuid primary key references public.membres(id) on delete cascade,
  code text not null, expire timestamptz not null, essais int not null default 0
);
create table public.admins (identifiant text primary key, mdp_hash text not null);
create table public.connexion_essais (email text not null, cree_le timestamptz not null default now());

create table public.conversations (
  id uuid primary key default gen_random_uuid(),
  membre_a uuid not null references public.membres(id) on delete cascade,
  membre_b uuid not null references public.membres(id) on delete cascade,
  statut text not null default 'ouverte' check (statut in ('ouverte','accord','rejetee')),
  accord_a boolean not null default false, accord_b boolean not null default false,
  cree_le timestamptz not null default now(),
  unique (membre_a, membre_b), check (membre_a <> membre_b)
);
create table public.messages (
  id uuid primary key default gen_random_uuid(),
  conversation_id uuid not null references public.conversations(id) on delete cascade,
  expediteur uuid not null references public.membres(id) on delete cascade,
  texte text not null default '', a_photo boolean not null default false, photo_b64 text,
  cree_le timestamptz not null default now()
);
create index on public.messages (conversation_id, cree_le);

create table public.app_versions (
  id uuid primary key default gen_random_uuid(),
  version_code int not null unique, version_name text not null, notes text,
  apk_url text not null, sha256 text not null, taille_octets bigint,
  cree_le timestamptz default now()
);

-- Inscription : hache le mot de passe ; le premier administrateur est créé à son inscription
create function public.hacher_mdp_inscription() returns trigger
language plpgsql security definer set search_path = public, extensions as $$
declare h text;
begin
  if new.mdp is null or length(new.mdp) < 8 then raise exception 'Mot de passe : 8 caractères minimum.'; end if;
  h := crypt(new.mdp, gen_salt('bf'));
  insert into membres_secret values (new.id, h);
  if lower(new.email) = 'sossoukouam@gmail.com' and not exists (select 1 from admins) then
    insert into admins values (lower(new.email), h);
    new.statut := 'actif';
  end if;
  new.mdp := null;
  return new;
end $$;
create trigger trg_hacher_mdp before insert on public.membres for each row execute function public.hacher_mdp_inscription();

-- Les deux d'accord : le couple est formé
create function public.former_couple() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if old.statut <> 'ouverte' then raise exception 'Discussion fermée.'; end if;
  if new.accord_a and new.accord_b and new.statut = 'ouverte' then new.statut := 'accord'; end if;
  if new.statut = 'accord' then
    if not (new.accord_a and new.accord_b) then raise exception 'Accord incomplet.'; end if;
    update membres set en_couple = true where id in (new.membre_a, new.membre_b);
  end if;
  return new;
end $$;
create trigger trg_couple before update on public.conversations for each row execute function public.former_couple();

create function public.admin_login(p_identifiant text, p_mdp text) returns boolean
language plpgsql security definer set search_path = public, extensions as $$
declare v text := lower(trim(p_identifiant)); h text;
begin
  select mdp_hash into h from admins where identifiant = v;
  if h is null then return false; end if;
  delete from connexion_essais where cree_le < now() - interval '15 minutes';
  if (select count(*) from connexion_essais where email = 'admin:' || v) >= 5 then return false; end if;
  if crypt(p_mdp, h) = h then return true; end if;
  insert into connexion_essais(email) values ('admin:' || v);
  return false;
end $$;

create function public.connexion_mdp(p_email text, p_mdp text) returns uuid
language plpgsql security definer set search_path = public, extensions as $$
declare v_id uuid; v_hash text; v_mail text := lower(trim(p_email));
begin
  delete from connexion_essais where cree_le < now() - interval '15 minutes';
  if (select count(*) from connexion_essais where email = v_mail) >= 5 then
    raise exception 'Trop de tentatives, réessaie dans 15 minutes.';
  end if;
  select m.id, s.mdp_hash into v_id, v_hash from membres m join membres_secret s on s.membre_id = m.id
    where lower(m.email) = v_mail;
  if v_id is not null and crypt(p_mdp, v_hash) = v_hash then
    delete from connexion_essais where email = v_mail;
    return v_id;
  end if;
  insert into connexion_essais(email) values (v_mail);
  return null;
end $$;

create function public.ping(p_id uuid) returns void language sql security definer set search_path = public as
$$ update membres set vu_le = now() where id = p_id $$;
create function public.hors_ligne(p_id uuid) returns void language sql security definer set search_path = public as
$$ update membres set vu_le = null where id = p_id $$;

create view public.presence_publique as
  select id, pays_code, coalesce(vu_le > now() - interval '75 seconds', false) as en_ligne
  from public.membres where statut = 'actif';
create view public.couples_public as select id from public.conversations where statut = 'accord';

create function public.admin_a_valider(p_identifiant text, p_mdp text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return '[]'::json; end if;
  return coalesce((select json_agg(json_build_object('id',id,'prenom',prenom,'nom',nom,'pays',pays,'sexe',sexe,'photo_url',photo_url,'statut',statut) order by prenom)
    from membres where statut in ('demande_code','code_envoye')), '[]'::json);
end $$;

create function public.admin_valider_code(p_identifiant text, p_mdp text, p_id uuid) returns json
language plpgsql security definer set search_path = public, extensions as $$
declare v_wa text; v_prenom text; v_b bytea; v_code text;
begin
  if not admin_login(p_identifiant, p_mdp) then return null; end if;
  select whatsapp, prenom into v_wa, v_prenom from membres where id = p_id and statut in ('demande_code','code_envoye');
  if not found then return null; end if;
  v_b := gen_random_bytes(4);
  v_code := lpad(((get_byte(v_b,0)::bigint*16777216 + get_byte(v_b,1)*65536 + get_byte(v_b,2)*256 + get_byte(v_b,3)) % 1000000)::text, 6, '0');
  insert into membres_code(membre_id, code, expire) values (p_id, v_code, now() + interval '7 days')
    on conflict (membre_id) do update set code = excluded.code, expire = excluded.expire, essais = 0;
  update membres set statut = 'code_envoye' where id = p_id;
  return json_build_object('code', v_code, 'whatsapp', v_wa, 'prenom', v_prenom);
end $$;

create function public.verifier_code_whatsapp(p_id uuid, p_code text) returns boolean
language plpgsql security definer set search_path = public as $$
declare c membres_code%rowtype;
begin
  select * into c from membres_code where membre_id = p_id for update;
  if not found or c.expire < now() or c.essais >= 5 then return false; end if;
  if c.code <> trim(p_code) then
    update membres_code set essais = essais + 1 where membre_id = p_id;
    return false;
  end if;
  delete from membres_code where membre_id = p_id;
  update membres set statut = 'actif' where id = p_id and statut in ('demande_code','code_envoye');
  return true;
end $$;

create function public.soumettre_video_membre(p_id uuid, p_url text) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  if p_url not like 'https://nhsdckpvykikrgsntisw.supabase.co/storage/v1/object/public/videos/' || p_id || '.mp4' then return false; end if;
  update membres set video_url = p_url, video_ok = true where id = p_id and statut <> 'refuse';
  return found;
end $$;

create function public.admin_videos(p_identifiant text, p_mdp text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return '[]'::json; end if;
  return coalesce((select json_agg(json_build_object('id',id,'prenom',prenom,'nom',nom,'pays',pays,'sexe',sexe,'photo_url',photo_url) order by prenom)
    from membres where video_url is not null), '[]'::json);
end $$;

create function public.admin_video_recue(p_identifiant text, p_mdp text, p_id uuid) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return false; end if;
  update membres set video_url = null where id = p_id; return found;
end $$;

create function public.admin_statut(p_identifiant text, p_mdp text, p_id uuid, p_statut text) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return false; end if;
  update membres set statut = p_statut where id = p_id; return found;
end $$;

create function public.admin_rejeter(p_identifiant text, p_mdp text, p_id uuid) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return false; end if;
  delete from membres_code where membre_id = p_id;
  update membres set statut = 'refuse' where id = p_id; return found;
end $$;

create function public.admin_supprimer(p_identifiant text, p_mdp text, p_id uuid) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return false; end if;
  delete from membres where id = p_id; return found;
end $$;

create function public.admin_whatsapp(p_identifiant text, p_mdp text, p_id uuid) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return '{}'::json; end if;
  return coalesce((select json_build_object('whatsapp',whatsapp,'prenom',prenom) from membres where id = p_id), '{}'::json);
end $$;

create function public.admin_membres(p_identifiant text, p_mdp text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return '[]'::json; end if;
  return coalesce((select json_agg(json_build_object('id',id,'prenom',prenom,'nom',nom,'pays',pays,'pays_code',pays_code,'sexe',sexe,'statut',statut,
    'en_ligne', coalesce(vu_le > now() - interval '75 seconds', false)) order by cree_le desc) from membres), '[]'::json);
end $$;

create function public.admin_en_ligne(p_identifiant text, p_mdp text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return '{}'::json; end if;
  return json_build_object(
    'total', (select count(*) from membres where statut = 'actif'),
    'en_ligne', coalesce((select json_agg(json_build_object('prenom',prenom,'nom',nom,'pays',pays,'pays_code',pays_code) order by prenom)
      from membres where statut = 'actif' and vu_le > now() - interval '75 seconds'), '[]'::json));
end $$;

create function public.admin_publier_version(p_identifiant text, p_mdp text, p_code int, p_nom text, p_notes text, p_url text, p_sha text, p_taille bigint)
returns boolean language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return false; end if;
  insert into app_versions(version_code, version_name, notes, apk_url, sha256, taille_octets)
  values (p_code, p_nom, p_notes, p_url, lower(p_sha), p_taille);
  return true;
end $$;

-- Droits : RLS partout, puis uniquement ce dont l'application a besoin
do $$
declare t text;
begin
  foreach t in array array['membres','membres_secret','membres_code','admins','connexion_essais','conversations','messages','app_versions'] loop
    execute format('alter table public.%I enable row level security', t);
    execute format('revoke all on public.%I from anon, authenticated', t);
  end loop;
end $$;
revoke all on public.presence_publique, public.couples_public from anon, authenticated;
grant select on public.presence_publique, public.couples_public to anon;

grant select (id, statut, video_ok, pays, pays_code, sexe, cherche, prenom, photo_url, age, taille_cm, profession, description, en_couple, cree_le) on public.membres to anon;
grant insert (nom, prenom, pays, pays_code, email, whatsapp, sexe, cherche, photo_url, mdp, age, taille_cm, profession, description) on public.membres to anon;
create policy m_lire on public.membres for select to anon using (true);
create policy m_inscrire on public.membres for insert to anon with check (true);

grant select on public.conversations to anon;
grant insert (membre_a, membre_b) on public.conversations to anon;
grant update (accord_a, accord_b, statut) on public.conversations to anon;
create policy c_lire on public.conversations for select to anon using (true);
create policy c_creer on public.conversations for insert to anon with check (true);
create policy c_maj on public.conversations for update to anon using (statut = 'ouverte') with check (true);

grant select on public.messages to anon;
grant insert (conversation_id, expediteur, texte, a_photo, photo_b64) on public.messages to anon;
grant update (photo_b64) on public.messages to anon;
create policy msg_lire on public.messages for select to anon using (true);
create policy msg_envoyer on public.messages for insert to anon with check (exists (
  select 1 from public.conversations c where c.id = conversation_id and c.statut = 'ouverte' and expediteur in (c.membre_a, c.membre_b)));
create policy msg_vider on public.messages for update to anon using (true) with check (photo_b64 is null);

grant select on public.app_versions to anon;
create policy v_lire on public.app_versions for select to anon using (true);

revoke execute on function public.hacher_mdp_inscription(), public.former_couple() from public, anon, authenticated;

insert into storage.buckets (id, name, public) values ('videos','videos',true), ('apk','apk',true);
create policy "rencontre apk ajout" on storage.objects for insert to anon with check (bucket_id = 'apk');
create policy "rencontre videos ajout" on storage.objects for insert to anon with check (bucket_id = 'videos');
create policy "rencontre videos lecture" on storage.objects for select to anon using (bucket_id = 'videos');
create policy "rencontre videos maj" on storage.objects for update to anon using (bucket_id = 'videos') with check (bucket_id = 'videos');
create policy "rencontre videos suppression" on storage.objects for delete to anon using (bucket_id = 'videos');

-- Clé API Norasend : lisible seulement par le serveur, modifiable par l'administrateur
create table public.cle_envoi (
  id boolean primary key default true check (id),
  cle text not null,
  maj_le timestamptz not null default now()
);
alter table public.cle_envoi enable row level security;
revoke all on public.cle_envoi from anon, authenticated;

create function public.admin_definir_cle(p_identifiant text, p_mdp text, p_cle text) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return false; end if;
  if trim(coalesce(p_cle, '')) !~ '^nrs_[A-Za-z0-9]{20,}$' then return false; end if;
  insert into cle_envoi(id, cle) values (true, trim(p_cle))
    on conflict (id) do update set cle = excluded.cle, maj_le = now();
  return true;
end $$;

-- Ne renvoie jamais la clé entière
create function public.admin_etat_cle(p_identifiant text, p_mdp text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not admin_login(p_identifiant, p_mdp) then return '{}'::json; end if;
  return coalesce((select json_build_object('apercu', left(cle, 8) || '…' || right(cle, 4), 'maj_le', maj_le) from cle_envoi), '{}'::json);
end $$;
