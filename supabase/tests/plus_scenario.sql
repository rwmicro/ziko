-- Scénario Ziko Plus : abonnement écrit par le serveur seulement, cadeaux, Duo, limite de saluts
-- gratuits, gels de série, mode voyage. À lancer sur une base locale, jamais sur Supabase.
\set ON_ERROR_STOP 1

create function pg_temp.refused(sql text) returns text language plpgsql as $$
begin
    execute sql;
    raise exception 'NOT REFUSED: %', sql;
exception when others then
    if sqlerrm like 'NOT REFUSED%' then raise; end if;
    return 'refusé : ' || sqlerrm;
end $$;

create function pg_temp.check(ok boolean, what text) returns text language plpgsql as $$
begin
    if not coalesce(ok, false) then raise exception 'ÉCHEC : %', what; end if;
    return 'ok : ' || what;
end $$;

create function pg_temp.as_user(u text) returns void language plpgsql as $$
begin
    perform set_config('request.jwt.claim.sub', u, false);
end $$;

-- k = Kevin (fr → id), a = Ayu (id → fr, Jakarta), b = Budi (id → fr, Jakarta, ville cachée), s = Sari (id → fr, Bandung)
insert into auth.users (id) values
 ('00000000-0000-0000-0000-00000000000b'), ('00000000-0000-0000-0000-00000000000c'),
 ('00000000-0000-0000-0000-00000000000d'), ('00000000-0000-0000-0000-00000000000e');
insert into public.profiles (id, first_name, birth_date, city, show_city, time_zone) values
 ('00000000-0000-0000-0000-00000000000b', 'Kevin', '1995-01-01', 'Lyon', true, 'Europe/Paris'),
 ('00000000-0000-0000-0000-00000000000c', 'Ayu', '2001-07-09', 'Jakarta', true, 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-00000000000d', 'Budi', '1999-03-02', 'Jakarta', false, 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-00000000000e', 'Sari', '1998-11-20', 'Bandung', true, 'Asia/Jakarta');
insert into public.user_languages values
 ('00000000-0000-0000-0000-00000000000b', 'fr', true, null), ('00000000-0000-0000-0000-00000000000b', 'id', false, 'A1'),
 ('00000000-0000-0000-0000-00000000000c', 'id', true, null), ('00000000-0000-0000-0000-00000000000c', 'fr', false, 'B1'),
 ('00000000-0000-0000-0000-00000000000d', 'id', true, null), ('00000000-0000-0000-0000-00000000000d', 'fr', false, 'A2'),
 ('00000000-0000-0000-0000-00000000000e', 'id', true, null), ('00000000-0000-0000-0000-00000000000e', 'fr', false, 'A2');

set role authenticated;

\echo 'Sans abonnement : pas membre, et rien à écrire soi-même'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select pg_temp.check((public.my_plus() ->> 'active')::boolean = false, 'Kevin n''est pas membre');
select pg_temp.check((public.my_plus() ->> 'freezes_left')::int = 1, 'un gel par mois sans Plus');
select pg_temp.refused($$insert into public.subscriptions (user_id, plan, platform, status) values ('00000000-0000-0000-0000-00000000000b', 'yearly', 'ios', 'active')$$);
select pg_temp.refused($$select public.plus_record_subscription('00000000-0000-0000-0000-00000000000b', 'ios', 'x', 'app.kiko.plus.yearly', 'yearly', 'active', now() + interval '1 year', null, true)$$);
select pg_temp.refused($$select public.plus_record_gift('ios', 't', '00000000-0000-0000-0000-00000000000c', '00000000-0000-0000-0000-00000000000b', 3)$$);
select pg_temp.refused($$select public.is_plus('00000000-0000-0000-0000-00000000000c')$$);
select pg_temp.refused($$select public.set_travel('Jakarta', current_date + 21)$$);
select pg_temp.refused($$update public.profiles set travel_city = 'Jakarta' where id = auth.uid()$$);

\echo 'Limite de saluts gratuits : 10 depuis 8 h, puis « free greeting limit »'
-- Neuf saluts déjà envoyés aujourd'hui (à des comptes de test sans profil complet, posés directement).
reset role;
insert into auth.users (id) select ('00000000-0000-0000-0000-0000000001' || lpad(i::text, 2, '0'))::uuid from generate_series(1, 9) i;
insert into public.profiles (id, first_name, birth_date)
    select ('00000000-0000-0000-0000-0000000001' || lpad(i::text, 2, '0'))::uuid, 'P' || i, '1990-01-01' from generate_series(1, 9) i;
insert into public.conversations (requested_by, created_at)
    select '00000000-0000-0000-0000-00000000000b', public.greetings_window_start('00000000-0000-0000-0000-00000000000b') + interval '1 minute'
    from generate_series(1, 9);
insert into public.conversations (requested_by, created_at)
    values ('00000000-0000-0000-0000-00000000000b', public.greetings_window_start('00000000-0000-0000-0000-00000000000b') - interval '1 minute');
select pg_temp.check(public.greetings_window_start('00000000-0000-0000-0000-00000000000b') <= now()
    and public.greetings_window_start('00000000-0000-0000-0000-00000000000b') > now() - interval '1 day', 'fenêtre depuis le dernier 8 h');
select pg_temp.check(
    extract(hour from public.greetings_window_start('00000000-0000-0000-0000-00000000000b') at time zone 'Europe/Paris') = 8,
    'remise à zéro à 8 h, heure de Paris');
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select public.send_greeting('00000000-0000-0000-0000-00000000000c', 'Halo Ayu !') as conv_ayu \gset
select pg_temp.refused($$select public.send_greeting('00000000-0000-0000-0000-00000000000e', 'Halo Sari !')$$);

\echo 'Achat vérifié par le serveur : Kevin devient membre (essai), avec un numéro'
reset role;
set role service_role;
select public.plus_record_subscription('00000000-0000-0000-0000-00000000000b', 'ios', '2000000111', 'app.kiko.plus.duo',
    'duo', 'trial', now() + interval '7 days', now() + interval '7 days', true, '89,99 €');
-- Le même reçu ne sert pas deux comptes.
select pg_temp.refused($$select public.plus_record_subscription('00000000-0000-0000-0000-00000000000c', 'ios', '2000000111', 'app.kiko.plus.duo', 'duo', 'active', now() + interval '1 year', null, true)$$);
reset role;
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select pg_temp.check((public.my_plus() ->> 'active')::boolean, 'Kevin est membre');
select pg_temp.check(public.my_plus() ->> 'status' = 'trial' and (public.my_plus() ->> 'member_number') is not null, 'essai et numéro de membre');
select pg_temp.check((public.my_plus() ->> 'freezes_left')::int = 3, 'trois gels par mois avec Plus');
select pg_temp.check((select count(*) = 1 from public.subscriptions), 'Kevin ne lit que sa ligne');
select public.send_greeting('00000000-0000-0000-0000-00000000000e', 'Halo Sari !') as conv_sari \gset

\echo 'Duo : seulement avec une discussion acceptée'
select pg_temp.refused($$select public.invite_duo('00000000-0000-0000-0000-00000000000c')$$);
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select public.respond_to_request(:'conv_ayu', true);
select pg_temp.check(not (select (public.my_plus() ->> 'active')::boolean), 'Ayu pas encore membre');
select pg_temp.refused($$select public.invite_duo('00000000-0000-0000-0000-00000000000b')$$);
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select public.invite_duo('00000000-0000-0000-0000-00000000000c');
select pg_temp.check(public.my_plus() ->> 'duo_partner_id' = '00000000-0000-0000-0000-00000000000c', 'Ayu est la partenaire Duo');
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select pg_temp.check((public.my_plus() ->> 'active')::boolean, 'Ayu profite de Plus grâce au Duo');

\echo 'Fin du Duo : Ayu perd Plus avec l''abonnement de Kevin'
reset role;
set role service_role;
select public.plus_record_subscription('00000000-0000-0000-0000-00000000000b', 'ios', '2000000111', 'app.kiko.plus.yearly',
    'yearly', 'active', now() + interval '1 year', null, true, '59,99 €');
reset role;
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select pg_temp.check(not (select (public.my_plus() ->> 'active')::boolean), 'Ayu n''est plus membre après le passage en annuel');

\echo 'Cadeau : Kevin offre 3 mois à Ayu'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select pg_temp.check(public.can_gift_plus('00000000-0000-0000-0000-00000000000c'), 'offrir à Ayu possible');
select pg_temp.check(not public.can_gift_plus('00000000-0000-0000-0000-00000000000e'), 'pas à Sari (demande pas acceptée)');
reset role;
set role service_role;
select pg_temp.check(public.plus_record_gift('android', 'GPA.1', '00000000-0000-0000-0000-00000000000b',
    '00000000-0000-0000-0000-00000000000c', 3) = 'applied', 'cadeau appliqué');
select pg_temp.check(public.plus_record_gift('android', 'GPA.1', '00000000-0000-0000-0000-00000000000b',
    '00000000-0000-0000-0000-00000000000c', 3) = 'duplicate', 'le même reçu ne compte qu''une fois');
-- Un cadeau à quelqu'un qui paie déjà est mis de côté, puis appliqué quand son abonnement s'arrête.
select pg_temp.check(public.plus_record_gift('ios', '2000000999', '00000000-0000-0000-0000-00000000000c',
    '00000000-0000-0000-0000-00000000000b', 1) = 'pending', 'cadeau à un membre payant mis de côté');
select public.plus_record_subscription('00000000-0000-0000-0000-00000000000b', 'ios', '2000000111', 'app.kiko.plus.yearly',
    'yearly', 'expired', now() - interval '1 minute', null, false);
reset role;
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select pg_temp.check(public.my_plus() ->> 'platform' = 'gift' and (public.my_plus() ->> 'active')::boolean,
    'à l''expiration, le cadeau mis de côté prend le relais');
select pg_temp.check(not (public.my_plus() ->> 'cancelled')::boolean, 'un cadeau n''apparaît pas comme résilié');
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select pg_temp.check((public.my_plus() ->> 'active')::boolean and public.my_plus() ->> 'platform' = 'gift', 'Ayu membre par cadeau');
select pg_temp.check((public.my_plus() ->> 'expires_at')::timestamptz > now() + interval '85 days', 'trois mois');

\echo 'Gels : une série de deux jours, Ayu a écrit aujourd''hui, Kevin pas encore'
reset role;
update public.messages set created_at = now() - interval '3 days' where conversation_id = :'conv_ayu';
insert into public.messages (id, conversation_id, sender_id, kind, body, created_at) values
 (gen_random_uuid(), :'conv_ayu', '00000000-0000-0000-0000-00000000000b', 'text', 'j-2', now() - interval '2 days'),
 (gen_random_uuid(), :'conv_ayu', '00000000-0000-0000-0000-00000000000c', 'text', 'j-2', now() - interval '2 days'),
 (gen_random_uuid(), :'conv_ayu', '00000000-0000-0000-0000-00000000000b', 'text', 'j-1', now() - interval '1 day'),
 (gen_random_uuid(), :'conv_ayu', '00000000-0000-0000-0000-00000000000c', 'text', 'j-1', now() - interval '1 day'),
 (gen_random_uuid(), :'conv_ayu', '00000000-0000-0000-0000-00000000000c', 'text', 'today', now());
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-00000000000e');
select pg_temp.refused(format('select public.use_streak_freeze(%L)', :'conv_ayu'));
select pg_temp.check(public.conversation_streak(:'conv_ayu') is null, 'Sari ne voit pas la série des autres');
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select pg_temp.check(public.conversation_streak(:'conv_ayu') = 2, 'série de 2 jours, aujourd''hui pas encore acquis');
select pg_temp.check(public.use_streak_freeze(:'conv_ayu') = 2, 'Kevin (Plus) gèle aujourd''hui : 2 gels restants');
select pg_temp.check(public.conversation_streak(:'conv_ayu') = 3, 'le jour gelé compte dans la série');
select pg_temp.check(public.use_streak_freeze(:'conv_ayu') = 2, 'geler deux fois le même jour ne coûte rien');
select pg_temp.check((select count(*) = 1 from public.streak_freezes), 'Kevin voit le gel de sa discussion');
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select pg_temp.check(public.conversation_streak(:'conv_ayu') = 3, 'Ayu voit la même série');

\echo 'Sans Plus : un seul gel par mois'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000e');
select public.respond_to_request(:'conv_sari', true);
select pg_temp.refused(format('select public.use_streak_freeze(%L)', :'conv_sari'));
reset role;
update public.messages set created_at = now() - interval '1 day' where conversation_id = :'conv_sari';
insert into public.messages (id, conversation_id, sender_id, kind, body, created_at) values
 (gen_random_uuid(), :'conv_sari', '00000000-0000-0000-0000-00000000000e', 'text', 'j-1', now() - interval '1 day');
insert into public.conversations (id, requested_by, status) values
 ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-00000000000d', 'accepted');
insert into public.conversation_members values
 ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-00000000000d'),
 ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-00000000000e');
insert into public.messages (id, conversation_id, sender_id, kind, body, created_at) values
 (gen_random_uuid(), '00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-00000000000d', 'text', 'j-1', now() - interval '1 day'),
 (gen_random_uuid(), '00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-00000000000e', 'text', 'j-1', now() - interval '1 day');
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-00000000000e');
select pg_temp.check(public.freezes_left() = 1, 'Sari a un gel');
select pg_temp.check(public.use_streak_freeze(:'conv_sari') = 0, 'Sari gèle sa série avec Kevin');
select pg_temp.refused($$select public.use_streak_freeze('00000000-0000-0000-0000-0000000000f1')$$);

\echo 'Mode voyage : Kevin (Plus) part à Jakarta dans 3 semaines'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select pg_temp.check(public.travel_partners('jakarta ') = 1, 'un partenaire qui montre sa ville à Jakarta (Budi la cache)');
select pg_temp.check(public.travel_partners('Bandung') = 1, 'un à Bandung');
select pg_temp.check(public.travel_partners('') = 0, 'ville vide');
select pg_temp.refused($$select public.set_travel('Jakarta', current_date + 400)$$);
select public.set_travel('Jakarta', current_date + 21);
select pg_temp.check(public.my_travel() ->> 'city' = 'Jakarta', 'destination enregistrée');

\echo 'Les suggestions mettent le voyageur en tête, seulement 7 jours avant l''arrivée'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000d');
select pg_temp.check((select count(*) = 1 from public.partner_suggestions(10) where id = '00000000-0000-0000-0000-00000000000b'), 'Budi voit Kevin');
select public.set_travel('', null) is null as cleared_nothing;
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select public.set_travel('Jakarta', current_date + 5);
reset role;
-- Une autre voyageuse vers Jakarta, sans Plus (colonnes posées à la main) : pas de priorité.
insert into auth.users (id) values ('00000000-0000-0000-0000-0000000000aa');
insert into public.profiles (id, first_name, birth_date, last_seen_at, travel_city, travel_arrives)
    values ('00000000-0000-0000-0000-0000000000aa', 'Lea', '1990-01-01', now() + interval '1 hour', 'Jakarta', current_date + 3);
insert into public.user_languages values
 ('00000000-0000-0000-0000-0000000000aa', 'fr', true, null), ('00000000-0000-0000-0000-0000000000aa', 'id', false, 'A1');
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-00000000000d');
select pg_temp.check((select id from public.partner_suggestions(10) limit 1) = '00000000-0000-0000-0000-00000000000b',
    'Kevin, qui arrive à Jakarta, passe en premier pour Budi');
select pg_temp.check((select id from public.partner_suggestions(10) offset 1 limit 1) = '00000000-0000-0000-0000-0000000000aa',
    'Lea sans Plus ne passe pas devant');
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select public.set_travel(null, null);
select pg_temp.check(public.my_travel() ->> 'city' is null, 'mode voyage coupé');
reset role;
