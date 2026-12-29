-- Modération et aide : ce que le tableau de bord décide agit vraiment, et la personne l'apprend.
--   1. les signalements du fil (publications, commentaires) arrivent avec les autres ;
--   2. « masquer » masque, lever la sanction réaffiche ; la personne est prévenue, comme pour une réponse du support ;
--   3. les limites et l'interrupteur des photos sont appliqués par la base ;
--   4. le bandeau d'annonce a un identifiant (l'app retient qu'il a été fermé) ;
--   5. une réaction prévient l'auteur du message, réglable ;
--   6. les messages gardés se révisent, comme les mots ;
--   7. salons et Ziko Plus lisibles par l'équipe ;
--   8. sondes : celles qu'on sait mesurer, mesurées toutes les cinq minutes.
-- Peut être rejouée sans rien dupliquer.

---------------------------------------------------------------------------
-- 1. Signalements du fil
---------------------------------------------------------------------------
alter table public.reports add column if not exists post_id uuid references public.posts (id) on delete set null;
alter table public.reports add column if not exists comment_id uuid references public.post_comments (id) on delete set null;
-- Reste vrai quand la publication a été effacée depuis : l'équipe sait d'où venait le signalement.
alter table public.reports add column if not exists place text not null default 'person';
alter table public.reports drop constraint if exists reports_place_check;
alter table public.reports add constraint reports_place_check check (place in ('person', 'post', 'comment'));
alter table public.reports drop constraint if exists reports_reason_check;
alter table public.reports add constraint reports_reason_check check (reason in
    ('spam', 'inappropriate', 'harassment', 'fake', 'minor', 'other', 'mockery', 'hateful', 'sexual', 'scam'));
create unique index if not exists reports_post_once_idx on public.reports (post_id, reporter_id) where post_id is not null;
create unique index if not exists reports_comment_once_idx
    on public.reports (comment_id, reporter_id) where comment_id is not null;

-- Le texte est copié : il reste lisible par l'équipe si l'auteur efface sa publication.
create or replace function public.reported_post_snapshot(p_post uuid)
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_array(jsonb_strip_nulls(jsonb_build_object(
        'author', coalesce(a.first_name, 'compte supprimé'), 'at', p.created_at, 'text', coalesce(p.body, ''),
        'kind', p.kind, 'media_path', p.media_path, 'reported', true)))
    from public.posts p left join public.profiles a on a.id = p.author_id where p.id = p_post;
$$;
-- Un commentaire se lit avec la publication qu'il commente.
create or replace function public.reported_comment_snapshot(p_comment uuid)
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_array(
        jsonb_strip_nulls(jsonb_build_object(
            'author', coalesce(pa.first_name, 'compte supprimé'), 'at', p.created_at, 'text', coalesce(p.body, ''),
            'kind', p.kind, 'reported', false)),
        jsonb_build_object(
            'author', coalesce(ca.first_name, 'compte supprimé'), 'at', c.created_at, 'text', c.body, 'reported', true))
    from public.post_comments c
    join public.posts p on p.id = c.post_id
    left join public.profiles pa on pa.id = p.author_id
    left join public.profiles ca on ca.id = c.author_id
    where c.id = p_comment;
$$;

create or replace function public.forward_post_report()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    insert into public.reports (reporter_id, reported_id, place, post_id, reason, details, shared_messages, created_at)
    select new.reporter_id, p.author_id, 'post', p.id, new.reason, new.details,
           public.reported_post_snapshot(p.id), new.created_at
    from public.posts p where p.id = new.post_id and p.author_id <> new.reporter_id
    on conflict do nothing;
    return new;
end;
$$;
drop trigger if exists post_reports_forward on public.post_reports;
create trigger post_reports_forward after insert on public.post_reports
    for each row execute function public.forward_post_report();

create or replace function public.forward_comment_report()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    insert into public.reports (reporter_id, reported_id, place, comment_id, reason, details, shared_messages, created_at)
    select new.reporter_id, c.author_id, 'comment', c.id, new.reason, new.details,
           public.reported_comment_snapshot(c.id), new.created_at
    from public.post_comments c where c.id = new.comment_id and c.author_id <> new.reporter_id
    on conflict do nothing;
    return new;
end;
$$;
drop trigger if exists post_comment_reports_forward on public.post_comment_reports;
create trigger post_comment_reports_forward after insert on public.post_comment_reports
    for each row execute function public.forward_comment_report();

-- La décision prise sur le signalement vaut pour sa ligne d'origine.
create or replace function public.sync_post_report_status()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    update public.post_reports r set status = new.status
     where r.post_id = new.post_id and r.reporter_id = new.reporter_id and r.status <> new.status;
    return new;
end;
$$;
drop trigger if exists reports_sync_post on public.reports;
create trigger reports_sync_post after update of status on public.reports
    for each row when (new.post_id is not null) execute function public.sync_post_report_status();

-- Ceux que personne n'a vus jusqu'ici.
insert into public.reports (reporter_id, reported_id, place, post_id, reason, details, shared_messages, status, created_at)
select r.reporter_id, p.author_id, 'post', p.id, r.reason, r.details, public.reported_post_snapshot(p.id), r.status, r.created_at
from public.post_reports r join public.posts p on p.id = r.post_id where p.author_id <> r.reporter_id
on conflict do nothing;
insert into public.reports (reporter_id, reported_id, place, comment_id, reason, details, shared_messages, created_at)
select r.reporter_id, c.author_id, 'comment', c.id, r.reason, r.details, public.reported_comment_snapshot(c.id), r.created_at
from public.post_comment_reports r join public.post_comments c on c.id = r.comment_id where c.author_id <> r.reporter_id
on conflict do nothing;

-- Un message supprimé juste avant le signalement laisse sa trace : « supprimé par son auteur » (sans le texte,
-- que delete_message a effacé). Le texte d'avant une modification suit déjà.
create or replace function public.snapshot_reported_messages()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    if new.conversation_id is not null then
        new.shared_messages := coalesce((
            select jsonb_agg(jsonb_strip_nulls(jsonb_build_object(
                       'author', coalesce(p.first_name, 'compte supprimé'),
                       'at', m.created_at,
                       'text', coalesce(m.body, ''),
                       'deleted', case when m.deleted_at is not null then true end,
                       'before_edit', (select jsonb_agg(e.body order by e.replaced_at)
                                       from public.message_edits e where e.message_id = m.id),
                       'reported', coalesce(m.sender_id = new.reported_id, false))) order by m.created_at)
            from (select * from public.messages x
                  where x.conversation_id = new.conversation_id and (x.body is not null or x.deleted_at is not null)
                  order by x.created_at desc limit 8) m
            left join public.profiles p on p.id = m.sender_id), '[]');
    end if;
    return new;
end;
$$;

drop function if exists public.admin_reports();
create function public.admin_reports()
returns table (
    id uuid, reported_id uuid, person text, reporter text, reason text, place text, count int, risk int,
    created_at timestamptz, status text, details text, messages jsonb, history text, appeal boolean,
    can_hide boolean, hidden boolean)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select r.id, r.reported_id, coalesce(p.first_name, 'compte supprimé'), coalesce(rp.first_name, 'compte supprimé'),
           r.reason,
           case when r.place = 'post' then 'Publication' when r.place = 'comment' then 'Commentaire'
                when r.conversation_id is null then 'Profil' else 'Chat' end,
           (select count(*) from public.reports x where x.reported_id = r.reported_id and x.status = r.status)::int,
           public.risk_score(r.reported_id), r.created_at, r.status, r.details, r.shared_messages,
           (select count(*) from public.reports x where x.reported_id = r.reported_id)::text || ' signalement(s) au total, '
             || (select count(*) from public.sanctions s where s.user_id = r.reported_id)::text || ' sanction(s)',
           exists (select 1 from public.support_tickets t join public.sanctions s on s.id = t.sanction_id
                   where s.report_id = r.id and t.kind = 'appeal' and t.status = 'open'),
           r.post_id is not null or r.comment_id is not null,
           coalesce(po.hidden, co.hidden, false)
    from public.reports r
    left join public.profiles p on p.id = r.reported_id
    left join public.profiles rp on rp.id = r.reporter_id
    left join public.posts po on po.id = r.post_id
    left join public.post_comments co on co.id = r.comment_id
    where r.status = 'open' or r.created_at > now() - interval '30 days'
    order by r.created_at;
end;
$$;

---------------------------------------------------------------------------
-- 2. Des sanctions qui agissent, et que la personne apprend
---------------------------------------------------------------------------
create or replace function public.admin_sanction(
    p_user uuid, p_kind text, p_reason text, p_explanation text default '', p_days int default null, p_report uuid default null)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    s uuid;
    name text;
    tz text;
    until timestamptz;
    actor text;
    rep public.reports;
begin
    perform public.admin_require(case when p_kind = 'ban' then 'admin' else 'moderator' end::public.admin_role);
    if p_kind not in ('warning', 'hide', 'suspension', 'ban', 'limit') then raise exception 'invalid sanction'; end if;
    select p.first_name, p.time_zone into name, tz from public.profiles p where p.id = p_user;
    if name is null then raise exception 'unknown member'; end if;
    if exists (select 1 from public.admin_members m where m.user_id = p_user) then
        raise exception 'cannot sanction a team member';
    end if;
    if p_report is not null then
        select * into rep from public.reports r where r.id = p_report and r.reported_id = p_user;
        if rep.id is null then raise exception 'unknown report'; end if;
    end if;
    -- Seul un contenu du fil se masque ; dans une discussion ou sur un profil, il n'y a rien à masquer.
    if p_kind = 'hide' and rep.post_id is null and rep.comment_id is null then
        raise exception 'nothing to hide';
    end if;
    select m.display_name into actor from public.admin_members m where m.user_id = auth.uid();
    until := case when p_kind = 'suspension' then now() + make_interval(days => coalesce(p_days, 7)) end;

    insert into public.sanctions (user_id, kind, reason, explanation, report_id, decided_by, decided_by_name, ends_at)
    values (p_user, p_kind, coalesce(p_reason, ''), coalesce(p_explanation, ''), p_report, auth.uid(), actor, until)
    returning id into s;

    if p_kind = 'suspension' then
        update auth.users set banned_until = until where id = p_user;
    elsif p_kind = 'ban' then
        update auth.users set banned_until = now() + interval '100 years' where id = p_user;
        insert into public.banned_email_hashes (hash, sanction_id)
        select public.email_hash(u.email), s from auth.users u where u.id = p_user and u.email is not null
        on conflict (hash) do nothing;
    elsif p_kind = 'hide' then
        update public.posts set hidden = true where id = rep.post_id;
        update public.post_comments set hidden = true where id = rep.comment_id;
    end if;

    if p_report is not null then
        -- « limit » n'est pas une décision de signalement : on garde « warning ».
        update public.reports set status = 'reviewed',
               decision = case when p_kind = 'limit' then 'warning' else p_kind end, explanation = p_explanation,
               decided_by = auth.uid(), decided_at = now()
         where id = p_report;
    end if;
    -- Le contenu est masqué : les autres signalements du même contenu sont réglés avec.
    if p_kind = 'hide' then
        update public.reports set status = 'reviewed', decision = 'hide', explanation = p_explanation,
               decided_by = auth.uid(), decided_at = now()
         where status = 'open' and id <> p_report
           and (post_id = rep.post_id or comment_id = rep.comment_id);
    end if;

    insert into public.push_outbox (user_id, kind, dedupe_key, payload, quiet)
    values (p_user, 'sanction', 'sanction:' || s,
            jsonb_strip_nulls(jsonb_build_object('sanction_id', s, 'sanction', p_kind, 'until', until)),
            public.is_quiet_for(tz));

    perform public.admin_log('sanction', p_user, name, coalesce(p_reason, ''),
        jsonb_build_object('kind', p_kind, 'days', p_days, 'report', p_report, 'sanction', s));
    return s;
end;
$$;

-- Ce contenu est-il encore masqué par une décision en cours ?
create or replace function public.content_hidden_by_team(p_post uuid, p_comment uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.sanctions s join public.reports r on r.id = s.report_id
        where s.kind = 'hide' and s.lifted_at is null and (r.post_id = p_post or r.comment_id = p_comment));
$$;

create or replace function public.admin_lift_sanction(p_sanction uuid, p_reason text default '', p_reopen boolean default true)
returns void language plpgsql security definer set search_path = '' as $$
declare
    s public.sanctions;
    rep public.reports;
begin
    perform public.admin_require('moderator');
    select * into s from public.sanctions where id = p_sanction and lifted_at is null;
    if s.id is null then raise exception 'no active sanction'; end if;
    if s.kind = 'ban' then perform public.admin_require('admin'); end if;
    update public.sanctions set lifted_at = now(), lifted_by = auth.uid() where id = p_sanction;
    if s.kind in ('suspension', 'ban') and not exists (
        select 1 from public.sanctions x where x.user_id = s.user_id and x.id <> s.id and x.lifted_at is null
          and x.kind in ('suspension', 'ban') and (x.ends_at is null or x.ends_at > now())) then
        update auth.users set banned_until = null where id = s.user_id;
    end if;
    if s.kind = 'ban' then
        delete from public.banned_email_hashes where sanction_id = s.id;
    end if;
    if s.kind = 'hide' and s.report_id is not null then
        select * into rep from public.reports r where r.id = s.report_id;
        if not public.content_hidden_by_team(rep.post_id, rep.comment_id) then
            update public.posts set hidden = false where id = rep.post_id;
            update public.post_comments set hidden = false where id = rep.comment_id;
        end if;
    end if;
    if p_reopen and s.report_id is not null then
        update public.reports set status = 'open', decision = null, decided_by = null, decided_at = null
        where id = s.report_id;
    end if;
    -- Après un recours accepté, la réponse du support l'annonce déjà.
    if not exists (select 1 from public.support_tickets t where t.sanction_id = s.id and t.outcome = 'overturned') then
        insert into public.push_outbox (user_id, kind, dedupe_key, payload, quiet)
        select s.user_id, 'sanction_lifted', 'sanction_lifted:' || s.id,
               jsonb_build_object('sanction_id', s.id, 'sanction', s.kind), public.is_quiet_for(p.time_zone)
        from public.profiles p where p.id = s.user_id
        on conflict (dedupe_key) do nothing;
    end if;
    perform public.admin_log('sanction', s.user_id, (select p.first_name from public.profiles p where p.id = s.user_id),
        coalesce(nullif(p_reason, ''), 'Sanction levée'), jsonb_build_object('lifted', s.id, 'kind', s.kind));
end;
$$;

create or replace function public.admin_set_reports(p_ids uuid[], p_open boolean, p_reason text default '')
returns void language plpgsql security definer set search_path = '' as $$
declare
    r record;
begin
    perform public.admin_require('moderator');
    for r in select x.id, x.reported_id, x.comment_id, p.first_name from public.reports x
             left join public.profiles p on p.id = x.reported_id where x.id = any(p_ids) loop
        update public.reports set
            status = case when p_open then 'open' else 'dismissed' end,
            decision = case when p_open then null else 'dismissed' end,
            decided_by = case when p_open then null else auth.uid() end,
            decided_at = case when p_open then null else now() end
        where id = r.id;
        -- Trois signalements masquent un commentaire tout seuls : classés sans suite, il revient.
        if not p_open and r.comment_id is not null
           and not exists (select 1 from public.reports o where o.comment_id = r.comment_id and o.status = 'open')
           and not public.content_hidden_by_team(null, r.comment_id) then
            update public.post_comments set hidden = false where id = r.comment_id;
        end if;
        perform public.admin_log('sanction', r.reported_id, coalesce(r.first_name, 'compte supprimé'),
            case when p_open then 'Signalement rouvert' else coalesce(nullif(p_reason, ''), 'Classé sans suite') end,
            jsonb_build_object('report', r.id));
    end loop;
end;
$$;

-- Une réponse du support prévient la personne, quel que soit le chemin qui l'écrit.
create or replace function public.queue_support_reply()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    insert into public.push_outbox (user_id, kind, dedupe_key, payload, quiet)
    select new.user_id, 'support_reply', 'support_reply:' || new.id || ':' || md5(new.reply),
           jsonb_strip_nulls(jsonb_build_object('ticket_id', new.id, 'outcome', new.outcome)),
           public.is_quiet_for(p.time_zone)
    from public.profiles p where p.id = new.user_id
    on conflict (dedupe_key) do nothing;
    return new;
end;
$$;
drop trigger if exists support_tickets_queue_reply on public.support_tickets;
create trigger support_tickets_queue_reply after update of reply on public.support_tickets
    for each row when (new.reply is not null and new.reply is distinct from old.reply and new.user_id is not null)
    execute function public.queue_support_reply();

---------------------------------------------------------------------------
-- 3. Limites et interrupteur des photos
---------------------------------------------------------------------------
-- L'interrupteur « photos » disait « coupé » alors que les photos marchaient : il part de la réalité, une seule fois.
update public.app_settings
   set value = value || '{"photos": true, "photos_enforced": true}'
 where key = 'kill_switches' and not value ? 'photos_enforced';

create or replace function public.photos_open()
returns boolean language sql stable security definer set search_path = '' as $$
    select coalesce((select (s.value ->> 'photos')::boolean from public.app_settings s where s.key = 'kill_switches'), true);
$$;

create index if not exists messages_sender_created_idx on public.messages (sender_id, created_at desc);
create or replace function public.guard_message()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    -- Seulement ce qu'une personne envoie elle-même, pas ce que la base écrit.
    if auth.uid() is null or new.sender_id is distinct from auth.uid() then return new; end if;
    if new.kind = 'photo' and not public.photos_open() then
        raise exception 'photos_disabled' using errcode = 'P0001';
    end if;
    if (select count(*) from public.messages m
        where m.sender_id = new.sender_id and m.created_at > now() - interval '1 minute')
       >= public.app_limit('messages', 30) then
        raise exception 'message rate limit' using errcode = 'PT429'; -- PostgREST répond 429 : l'app réessaie seule
    end if;
    return new;
end;
$$;
drop trigger if exists messages_guard on public.messages;
create trigger messages_guard before insert on public.messages
    for each row execute function public.guard_message();

create or replace function public.guard_post_photo()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is not null and not public.photos_open() then
        raise exception 'photos_disabled' using errcode = 'P0001';
    end if;
    return new;
end;
$$;
drop trigger if exists posts_guard_photo on public.posts;
create trigger posts_guard_photo before insert on public.posts
    for each row when (new.kind = 'photo') execute function public.guard_post_photo();

-- Appeler : même règle qu'avant, la limite par heure vient des réglages.
create or replace function public.start_call(p_conversation uuid)
returns table (call_id uuid, status text)
language plpgsql security definer set search_path = '' as $$
declare
    me uuid := auth.uid();
    other uuid;
    other_tz text;
    existing record;
    new_id uuid;
    my_name text;
begin
    if me is null then
        raise exception 'not signed in' using errcode = '42501';
    end if;
    if not public.can_post_in(p_conversation) then
        raise exception 'call_not_allowed' using errcode = '42501';
    end if;
    select m.user_id, p.time_zone into other, other_tz
    from public.conversation_members m join public.profiles p on p.id = m.user_id
    where m.conversation_id = p_conversation and m.user_id <> me
    limit 1;
    if other is null then
        raise exception 'call_not_allowed' using errcode = '42501';
    end if;

    perform public.expire_calls();

    select c.id, c.status, c.caller_id into existing
    from public.calls c
    where c.conversation_id = p_conversation and c.status in ('ringing', 'active')
    order by c.created_at desc
    limit 1;
    if existing.id is not null then
        if existing.status = 'ringing' and existing.caller_id = other then
            update public.calls c set status = 'active', answered_at = now() where c.id = existing.id;
            return query select existing.id, 'active'::text;
        else
            return query select existing.id, existing.status;
        end if;
        return;
    end if;

    if public.is_quiet_for(other_tz) and not public.has_planned_call(p_conversation) then
        raise exception 'partner_asleep' using errcode = 'P0001';
    end if;
    if (select count(*) from public.calls c where c.caller_id = me and c.created_at > now() - interval '1 hour') 
       >= public.app_limit('calls', 10) then
        raise exception 'too_many_calls' using errcode = 'P0001';
    end if;

    insert into public.calls (conversation_id, caller_id, callee_id)
    values (p_conversation, me, other)
    returning id into new_id;

    select p.first_name into my_name from public.profiles p where p.id = me;
    insert into public.push_outbox (user_id, kind, payload)
    values (other, 'call_ring', jsonb_build_object(
        'call_id', new_id,
        'conversation_id', p_conversation,
        'caller_id', me,
        'caller_name', coalesce(my_name, 'Quelqu''un')
    ));
    return query select new_id, 'ringing'::text;
end;
$$;

---------------------------------------------------------------------------
-- 4. Le bandeau d'annonce
---------------------------------------------------------------------------
create or replace function public.app_config()
returns jsonb language plpgsql stable security definer set search_path = '' as $$
begin
    return jsonb_build_object(
        'switches', (select s.value from public.app_settings s where s.key = 'kill_switches'),
        'maintenance_message', (select s.value from public.app_settings s where s.key = 'maintenance_message'),
        'limits', (select s.value from public.app_settings s where s.key = 'limits'),
        'interests', (select s.value from public.app_settings s where s.key = 'interests'),
        'topics', (select s.value from public.app_settings s where s.key = 'topics'),
        'versions', (select coalesce(jsonb_object_agg(v.platform,
                        jsonb_build_object('min', v.min_version, 'latest', v.latest_version)), '{}')
                     from public.app_versions v),
        -- Bandeau en cours : le plus récent des 7 derniers jours. « key » : l'app retient qu'il a été fermé.
        'banner', (select jsonb_build_object('key', a.id, 'fr', a.body_fr, 'id', a.body_id, 'audience', a.audience)
                   from public.announcements a
                   where a.kind = 'banner' and a.cancelled_at is null
                     and a.scheduled_at <= now() and a.scheduled_at > now() - interval '7 days'
                   order by a.scheduled_at desc limit 1));
end;
$$;

---------------------------------------------------------------------------
-- 5. Réactions : prévenir l'auteur du message
---------------------------------------------------------------------------
alter table public.notification_prefs add column if not exists reactions boolean not null default true;

drop function if exists public.my_notification_prefs();
create function public.my_notification_prefs()
returns table (messages boolean, reminders boolean, reactions boolean)
language sql stable security definer set search_path = '' as $$
    select coalesce(p.messages, true), coalesce(p.reminders, true), coalesce(p.reactions, true)
    from (select auth.uid() as id) me
    left join public.notification_prefs p on p.user_id = me.id
    where me.id is not null;
$$;
-- Une app d'avant n'envoie que deux réglages : le troisième ne bouge pas.
drop function if exists public.set_notification_prefs(boolean, boolean);
create or replace function public.set_notification_prefs(p_messages boolean, p_reminders boolean, p_reactions boolean default null)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null then
        raise exception 'not signed in';
    end if;
    insert into public.notification_prefs (user_id, messages, reminders, reactions)
    values (auth.uid(), p_messages, p_reminders, coalesce(p_reactions, true))
    on conflict (user_id) do update set messages = excluded.messages, reminders = excluded.reminders,
        reactions = coalesce(p_reactions, public.notification_prefs.reactions), updated_at = now();
end;
$$;

create or replace function public.react_to_message(p_message uuid, p_emoji text)
returns void language plpgsql security definer set search_path = '' as $$
declare
    m public.messages;
begin
    if p_emoji is not null and p_emoji not in ('❤️', '😂', '😮', '😢', '👏', '🙏') then
        raise exception 'invalid reaction';
    end if;
    update public.messages x
       set reactions = case when p_emoji is null then x.reactions - auth.uid()::text
                            else x.reactions || jsonb_build_object(auth.uid()::text, p_emoji) end
     where x.id = p_message and x.deleted_at is null
       and public.can_post_in(x.conversation_id)
       and exists (select 1 from public.conversations c where c.id = x.conversation_id and c.status = 'accepted')
    returning * into m;
    if m.id is null then raise exception 'reaction not allowed'; end if;

    -- Une seule notification par message et par personne : changer d'avis ne sonne pas deux fois.
    if p_emoji is not null and m.sender_id is not null and m.sender_id <> auth.uid() then
        insert into public.push_outbox (user_id, kind, dedupe_key, payload, quiet)
        select a.id, 'reaction', 'reaction:' || m.id || ':' || auth.uid(),
               jsonb_build_object('conversation_id', m.conversation_id, 'message_id', m.id, 'sender_id', auth.uid(),
                   'sender_name', coalesce(me.first_name, 'Quelqu''un'), 'emoji', p_emoji,
                   'preview', left(public.push_preview(m.kind, m.body), 120)),
               public.is_quiet_for(a.time_zone)
        from public.profiles a
        left join public.profiles me on me.id = auth.uid()
        left join public.notification_prefs np on np.user_id = a.id
        where a.id = m.sender_id and coalesce(np.reactions, true)
        on conflict (dedupe_key) do nothing;
    end if;
end;
$$;

---------------------------------------------------------------------------
-- 6. Réviser ses messages gardés, comme les mots du carnet
---------------------------------------------------------------------------
-- Un message gardé revient le lendemain, puis de plus en plus tard tant qu'on le comprend.
alter table public.kept_messages add column if not exists box int not null default 0 check (box between 0 and 5);
alter table public.kept_messages add column if not exists due_at timestamptz not null default now() + interval '1 day';

create or replace function public.my_kept_reviews()
returns table (id uuid, conversation_id uuid, body text, author text, mine boolean, language text, due boolean, kept_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select x.id, x.conversation_id, x.body, x.author, x.mine, x.language, x.due, x.kept_at from (
        select m.id, m.conversation_id,
               case when m.kind = 'correction' then public.safe_jsonb(m.body) ->> 'corrected' else m.body end as body,
               coalesce(p.first_name, '') as author, m.sender_id = k.user_id as mine,
               -- La langue de la personne qui a écrit ; pour mes messages, celle que j'apprends.
               (select l.language_code from public.user_languages l
                where l.user_id = m.sender_id and l.is_native = (m.sender_id <> k.user_id) order by l.language_code limit 1) as language,
               k.due_at <= now() as due, k.kept_at, k.due_at
        from public.kept_messages k
        join public.messages m on m.id = k.message_id
        join public.conversation_members me on me.conversation_id = m.conversation_id and me.user_id = k.user_id
        left join public.profiles p on p.id = m.sender_id
        where k.user_id = auth.uid() and m.deleted_at is null and m.kind in ('text', 'correction')) x
    where coalesce(btrim(x.body), '') <> ''
    order by x.due_at
    limit 200;
$$;

create or replace function public.review_kept_message(p_message uuid, p_known boolean)
returns void language sql security definer set search_path = '' as $$
    update public.kept_messages k
       set box = case when p_known then least(k.box + 1, 5) else 0 end,
           due_at = case when p_known
                         then now() + make_interval(days => (array[1, 2, 4, 8, 16, 32])[least(k.box + 1, 5) + 1])
                         else now() + interval '10 minutes' end
     where k.message_id = p_message and k.user_id = auth.uid();
$$;

-- « 8 à revoir » dans l'onglet Moi : les mots et les messages gardés.
create or replace function public.reviews_due(p_user uuid)
returns bigint language sql stable security definer set search_path = '' as $$
    select (select count(*) from public.notebook_entries n where n.user_id = p_user and n.due_at <= now())
         + (select count(*) from public.kept_messages k join public.messages m on m.id = k.message_id
            where k.user_id = p_user and k.due_at <= now() and m.deleted_at is null and m.kind in ('text', 'correction'));
$$;
create or replace function public.profile_summary(p_user uuid)
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_object(
        'posts', (select count(*) from public.posts p
                  where p.author_id = p_user and (p.show_on_profile or p_user = auth.uid()) and public.can_see_post(p)),
        'reviews', (select count(*) from public.partner_reviews r where r.reviewee_id = p_user),
        'rating', (select round(avg(r.rating)::numeric, 1) from public.partner_reviews r where r.reviewee_id = p_user),
        'reviewed_by_me', exists (select 1 from public.partner_reviews r where r.reviewee_id = p_user and r.reviewer_id = auth.uid()),
        'words', case when p_user = auth.uid() then (select count(*) from public.notebook_entries n where n.user_id = p_user) end,
        'words_due', case when p_user = auth.uid() then public.reviews_due(p_user) end,
        'voice_path', (select pr.voice_intro_path from public.profiles pr where pr.id = p_user),
        'voice_seconds', (select pr.voice_intro_seconds from public.profiles pr where pr.id = p_user),
        'avatar_path', (select pr.avatar_path from public.profiles pr where pr.id = p_user),
        'cover_path', (select pr.cover_path from public.profiles pr where pr.id = p_user)
    )
    where auth.uid() is not null and not public.is_blocked_between(p_user, auth.uid());
$$;

-- Les centres d'intérêt proposés viennent maintenant du serveur : mêmes noms que dans l'app (ils servent
-- d'identifiant), tant que l'équipe n'y a pas touché.
update public.app_settings
   set value = '["Cinéma", "Cuisine", "Voyage", "Musique", "Foot", "Lecture", "Jeux vidéo", "Randonnée", "Photo", "Art", "Tech", "Yoga", "Animaux", "Théâtre", "Écologie", "Podcasts", "Mode", "Badminton", "K-pop"]'
 where key = 'interests' and updated_by is null;

---------------------------------------------------------------------------
-- 7. Salons et Ziko Plus, pour l'équipe
---------------------------------------------------------------------------
create or replace function public.admin_salons()
returns table (
    id uuid, title text, kind text, language text, level text, host_id uuid, host text, state text,
    starts_at timestamptz, started_at timestamptz, ended_at timestamptz, people int, present int, removed int)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select s.id, s.title, s.kind, s.language, s.level, s.host_id, coalesce(p.first_name, 'compte supprimé'),
           case when s.ended_at is not null then 'ended' when s.started_at is not null then 'live' else 'planned' end,
           s.starts_at, s.started_at, s.ended_at,
           (select count(*) from public.salon_members m where m.salon_id = s.id)::int,
           (select count(*) from public.salon_members m where m.salon_id = s.id and s.ended_at is null
               and m.left_at is null and m.last_seen_at > now() - interval '2 minutes')::int,
           (select count(*) from public.salon_members m where m.salon_id = s.id and m.removed)::int
    from public.salons s left join public.profiles p on p.id = s.host_id
    where s.ended_at is null or s.ended_at > now() - interval '7 days'
    order by (s.ended_at is null) desc, s.starts_at desc
    limit 200;
end;
$$;

create or replace function public.admin_end_salon(p_salon uuid, p_reason text)
returns void language plpgsql security definer set search_path = '' as $$
declare
    s public.salons;
begin
    perform public.admin_require('moderator');
    if char_length(btrim(coalesce(p_reason, ''))) = 0 then raise exception 'reason required'; end if;
    update public.salons x set ended_at = now() where x.id = p_salon and x.ended_at is null returning * into s;
    if s.id is null then raise exception 'salon already ended'; end if;
    perform public.admin_log('content', s.host_id, 'salon ' || s.title, btrim(p_reason), jsonb_build_object('salon', s.id));
end;
$$;

-- Des totaux seulement : l'équipe n'a pas besoin de savoir qui paie.
create or replace function public.admin_plus_stats()
returns jsonb language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return (
        with live as (
            select * from public.subscriptions s
            where s.status in ('trial', 'active', 'grace', 'cancelled') and (s.expires_at is null or s.expires_at > now()))
        select jsonb_build_object(
            'members', (select count(*) from live),
            'trial', (select count(*) from live l where l.status = 'trial'),
            'grace', (select count(*) from live l where l.status = 'grace'),
            'leaving', (select count(*) from live l where l.status = 'cancelled' or not l.renews),
            'new_30d', (select count(*) from live l where l.member_since > current_date - 30),
            'lost_30d', (select count(*) from public.subscriptions s
                         where s.expires_at between now() - interval '30 days' and now()),
            'gifts_30d', (select count(*) from public.plus_gifts g where g.created_at > now() - interval '30 days'),
            'plans', (select coalesce(jsonb_object_agg(x.plan, x.n), '{}')
                      from (select l.plan, count(*) n from live l group by l.plan) x),
            'platforms', (select coalesce(jsonb_object_agg(x.platform, x.n), '{}')
                          from (select l.platform, count(*) n from live l group by l.platform) x)));
end;
$$;

---------------------------------------------------------------------------
-- 8. Sondes : seulement ce qu'on mesure
---------------------------------------------------------------------------
delete from public.service_probes where id in
    ('lk-eu', 'lk-sg', 'powersync', 'email', 'backup', 'scans', 'q-bw', 'q-lk', 'api', 'attack', 'deliver', 'push-ok', 'stores');
insert into public.service_probes (id, layer, name) values
    ('livekit', 'Services externes', 'LiveKit (appels et salons)')
on conflict (id) do nothing;

-- Une mesure : la valeur du moment et 24 h d'historique (une mesure toutes les 5 minutes).
create or replace function public.record_probe(
    p_id text, p_state text, p_value text, p_sub text, p_usage numeric default null, p_ms int default null)
returns void language plpgsql security definer set search_path = '' as $$
declare
    before text;
begin
    select s.state into before from public.service_probes s where s.id = p_id for update;
    if not found then return; end if;
    update public.service_probes s set state = p_state, value = p_value, sub = p_sub, usage = p_usage, checked_at = now(),
        history = case when p_ms is null then s.history else (
            select coalesce(jsonb_agg(h.v order by h.v ->> 'at'), '[]')
            from (select v from jsonb_array_elements(s.history || jsonb_build_object('at', now(), 'ms', p_ms)) v
                  where (v ->> 'at')::timestamptz > now() - interval '24 hours') h) end
     where s.id = p_id;
    -- Une panne ouvre un incident, le retour à la normale le ferme.
    if p_state = 'down' and before <> 'down' and not exists (
        select 1 from public.service_incidents i where i.probe_id = p_id and i.resolved_at is null) then
        insert into public.service_incidents (probe_id, title)
        select s.id, s.name || ' : ' || p_sub from public.service_probes s where s.id = p_id;
    elsif p_state = 'ok' then
        update public.service_incidents i set resolved_at = now() where i.probe_id = p_id and i.resolved_at is null;
    end if;
end;
$$;

-- Ce que la base mesure toute seule.
create or replace function public.measure_probes()
returns void language plpgsql security definer set search_path = '' as $$
declare
    started timestamptz := clock_timestamp();
    ms int;
    backlog int;
    oldest interval;
    used numeric;
    n int;
    bad int;
    last_run timestamptz;
    run_status text;
    db_gb constant numeric := 8;       -- forfait Supabase Pro
    storage_gb constant numeric := 100; -- forfait Supabase Pro
    p record;
begin
    perform 1 from public.profiles limit 1;
    ms := greatest(1, extract(milliseconds from clock_timestamp() - started)::int);
    perform public.record_probe('db', 'ok', ms || ' ms', 'requête de contrôle', null, ms);

    select count(*), now() - min(o.created_at) into backlog, oldest from public.push_outbox o
    where o.sent_at is null and o.created_at > now() - interval '6 hours';
    perform public.record_probe('queue',
        case when backlog > 500 or oldest > interval '30 minutes' then 'down'
             when backlog > 100 or oldest > interval '5 minutes' then 'warn' else 'ok' end,
        backlog || ' tâche' || case when backlog > 1 then 's' else '' end,
        case when backlog = 0 then 'file vide' else 'plus ancienne : ' || to_char(oldest, 'HH24"h"MI') end);

    select count(*), count(*) filter (where o.error is not null) into n, bad
    from public.push_outbox o where o.created_at > now() - interval '24 hours' and o.claimed_at is not null;
    perform public.record_probe('push',
        case when n = 0 then 'unknown' when bad * 2 > n then 'down' when bad * 10 > n then 'warn' else 'ok' end,
        case when n = 0 then '—' else bad || ' en erreur' end, 'sur ' || n || ' envois en 24 h');

    used := round(pg_database_size(current_database()) / 1024.0 ^ 3, 1);
    perform public.record_probe('q-db', case when used / db_gb >= 0.8 then 'warn' else 'ok' end,
        replace(used::text, '.', ',') || ' / ' || db_gb || ' Go', round(100 * used / db_gb) || ' %', round(100 * used / db_gb));

    for p in select * from (values ('android', 'crash-a'), ('ios', 'crash-i')) v(platform, id) loop
        select coalesce(sum(c.hits), 0) into n from public.crash_reports c
        where c.platform = p.platform and c.day > current_date - 7;
        perform public.record_probe(p.id, case when n >= 20 then 'warn' else 'ok' end,
            n || ' en 7 jours', 'envoyés avec l''accord de la personne');
    end loop;

    -- Tables absentes d'une base locale : la sonde reste « pas encore mesurée ».
    begin
        select round(coalesce(sum((o.metadata ->> 'size')::numeric), 0) / 1024.0 ^ 3, 1) into used from storage.objects o;
        perform public.record_probe('q-storage', case when used / storage_gb >= 0.8 then 'warn' else 'ok' end,
            replace(used::text, '.', ',') || ' / ' || storage_gb || ' Go', round(100 * used / storage_gb) || ' %',
            round(100 * used / storage_gb));
    exception when undefined_column or undefined_table then null;
    end;
    begin
        select d.start_time, d.status into last_run, run_status
        from cron.job j join cron.job_run_details d on d.jobid = j.jobid
        where j.jobname = 'kiko-privacy-cleanup' order by d.start_time desc limit 1;
        perform public.record_probe('purge',
            case when last_run is null then 'unknown'
                 when run_status <> 'succeeded' or last_run < now() - interval '26 hours' then 'warn' else 'ok' end,
            coalesce(to_char(last_run at time zone 'Europe/Paris', 'DD/MM HH24:MI'), 'jamais'), coalesce(run_status, '—'));
    exception when undefined_table or invalid_schema_name then null;
    end;

    -- La fonction « monitor » n'a rien envoyé depuis un quart d'heure : les fonctions Edge ne répondent plus.
    if exists (select 1 from public.service_probes s where s.id = 'edge' and s.checked_at < now() - interval '15 minutes') then
        perform public.record_probe('edge', 'down', '—', 'aucune réponse depuis un quart d''heure');
    end if;
end;
$$;

create or replace function public.admin_refresh_live_probes()
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    perform public.measure_probes();
end;
$$;

do $$
begin
    perform cron.schedule('ziko-monitor', '*/5 * * * *',
        'select public.measure_probes(); select public.call_edge_function(''monitor'');');
exception when others then
    raise notice 'pg_cron indisponible (base locale ?) : %', sqlerrm;
end;
$$;

---------------------------------------------------------------------------
-- 9. Droits
---------------------------------------------------------------------------
do $$
declare
    f text;
begin
    -- Appelées par l'app ou par le tableau de bord (chacune vérifie qui appelle).
    foreach f in array array[
        'public.admin_reports()', 'public.admin_salons()', 'public.admin_end_salon(uuid, text)', 'public.admin_plus_stats()',
        'public.my_notification_prefs()', 'public.set_notification_prefs(boolean, boolean, boolean)',
        'public.react_to_message(uuid, text)', 'public.start_call(uuid)', 'public.my_kept_reviews()',
        'public.review_kept_message(uuid, boolean)', 'public.profile_summary(uuid)'] loop
        execute format('revoke execute on function %s from public, anon', f);
        execute format('grant execute on function %s to authenticated', f);
    end loop;
    -- Internes.
    foreach f in array array[
        'public.reported_post_snapshot(uuid)', 'public.reported_comment_snapshot(uuid)', 'public.forward_post_report()',
        'public.forward_comment_report()', 'public.sync_post_report_status()', 'public.content_hidden_by_team(uuid, uuid)',
        'public.queue_support_reply()', 'public.reviews_due(uuid)', 'public.photos_open()', 'public.guard_message()', 'public.guard_post_photo()',
        'public.record_probe(text, text, text, text, numeric, int)', 'public.measure_probes()'] loop
        execute format('revoke execute on function %s from public, anon, authenticated', f);
    end loop;
end;
$$;
grant execute on function public.record_probe(text, text, text, text, numeric, int) to service_role;
