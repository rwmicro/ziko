-- Scénario « série du jour », saluts restants et liste des discussions (photo, série gardée aujourd'hui).
-- À lancer sur une base locale, jamais sur Supabase.
\set ON_ERROR_STOP 1

create function pg_temp.check(ok boolean, what text) returns text language plpgsql as $$
begin
    if not coalesce(ok, false) then raise exception 'ÉCHEC : %', what; end if;
    return 'ok : ' || what;
end $$;

create function pg_temp.refused(sql text) returns text language plpgsql as $$
begin
    execute sql;
    raise exception 'NOT REFUSED: %', sql;
exception when others then
    if sqlerrm like 'NOT REFUSED%' then raise; end if;
    return 'refusé : ' || sqlerrm;
end $$;

create function pg_temp.as_user(u text) returns void language plpgsql as $$
begin
    perform set_config('request.jwt.claim.sub', u, false);
end $$;

-- Le jour local d'Ana (Paris), comme open_today le calcule.
create function pg_temp.today() returns date language sql as $$
    select (now() at time zone 'Europe/Paris')::date
$$;

-- Repart d'un historique donné (en superutilisateur), puis rouvre l'app en tant qu'Ana.
create function pg_temp.history(days int[], freezes int) returns void language plpgsql as $$
begin
    reset role;
    delete from public.daily_opens where user_id = '00000000-0000-0000-0000-0000000000a4';
    insert into public.daily_opens (user_id, day)
        select '00000000-0000-0000-0000-0000000000a4', pg_temp.today() - d from unnest(days) d;
    update public.daily_streaks set bonus_freezes = freezes where user_id = '00000000-0000-0000-0000-0000000000a4';
    set role authenticated;
end $$;

insert into auth.users (id) values
 ('00000000-0000-0000-0000-0000000000a4'), ('00000000-0000-0000-0000-0000000000b4');
insert into public.profiles (id, first_name, birth_date, city, show_city, time_zone, avatar_path) values
 ('00000000-0000-0000-0000-0000000000a4', 'Ana', '1995-01-01', 'Lyon', true, 'Europe/Paris', null),
 ('00000000-0000-0000-0000-0000000000b4', 'Budi', '1996-02-02', 'Bandung', true, 'Asia/Jakarta',
  '00000000-0000-0000-0000-0000000000b4/avatar-1.jpg');
insert into public.user_languages (user_id, language_code, is_native, level) values
 ('00000000-0000-0000-0000-0000000000a4', 'fr', true, null),
 ('00000000-0000-0000-0000-0000000000a4', 'id', false, 'A2'),
 ('00000000-0000-0000-0000-0000000000b4', 'id', true, null),
 ('00000000-0000-0000-0000-0000000000b4', 'fr', false, 'B1');

set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a4');

\echo 'Première ouverture : une flamme, puis plus rien le même jour'
select pg_temp.check((select streak_days = 1 and first_open and week_day = 1 from public.open_today()), 'jour 1');
select pg_temp.check((select streak_days = 1 and not first_open from public.open_today()), 'rouvrir ne compte pas deux fois');
select pg_temp.check((select count(*) from public.daily_opens) = 1, 'Ana lit ses jours d''ouverture');

\echo 'Septième jour : un gel offert, la semaine repart'
select pg_temp.history(array[1, 2, 3, 4, 5, 6], 0);
select pg_temp.check((select streak_days = 7 and rewarded and week_day = 7 and freezes = 1 from public.open_today()),
    'jour 7 : cadeau');
select pg_temp.check((select best_days = 7 and rewards_total = 1 from public.open_today()), 'record et cadeaux');
select pg_temp.check(public.freezes_left() = 2, 'le gel gagné s''ajoute au gel du mois');
select pg_temp.history(array[1, 2, 3, 4, 5, 6, 7], 1);
select pg_temp.check((select streak_days = 8 and week_day = 1 and not rewarded from public.open_today()), 'jour 8 : nouvelle semaine');

\echo 'Réserve pleine : rien d''ajouté, donc rien d''annoncé'
select pg_temp.history(array[1, 2, 3, 4, 5, 6], 5);
select pg_temp.check((select streak_days = 7 and not rewarded and freezes = 5 and rewards_total = 1 from public.open_today()),
    'pas de cadeau au-delà de 5');

\echo 'Un jour manqué avec un gel : rattrapé tout seul'
select pg_temp.history(array[2, 3], 1);
select pg_temp.check((select streak_days = 4 and saved_by_freeze and freezes = 0 from public.open_today()), 'série sauvée');
select pg_temp.check((select saved from public.daily_opens where day = pg_temp.today() - 1), 'le jour manqué est marqué');

\echo 'Un jour manqué sans gel, ou deux jours manqués : on repart à 1 avec le record en rappel'
select pg_temp.history(array[2, 3, 4], 0);
select pg_temp.check((select streak_days = 1 and previous_days = 3 and not saved_by_freeze from public.open_today()),
    'repart à 1');
select pg_temp.history(array[3, 4], 2);
select pg_temp.check((select streak_days = 1 and not saved_by_freeze and freezes = 2 from public.open_today()),
    'deux jours manqués : le gel ne suffit pas');

\echo 'Personne ne touche aux tables directement'
select pg_temp.refused($$insert into public.daily_opens (user_id, day) values ('00000000-0000-0000-0000-0000000000a4', current_date + 1)$$);
select pg_temp.refused($$update public.daily_streaks set bonus_freezes = 5$$);
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b4');
select pg_temp.check((select count(*) from public.daily_opens) = 0, 'Budi ne voit pas les jours d''Ana');
select pg_temp.check((select count(*) from public.daily_streaks) = 0, 'ni sa série');

\echo 'Saluts restants'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a4');
select pg_temp.check((select not plus and remaining = daily and daily = 10 from public.greetings_quota()), '10 saluts');
select public.send_greeting('00000000-0000-0000-0000-0000000000b4', 'Halo Budi !');
select pg_temp.check((select remaining = 9 from public.greetings_quota()), 'un salut en moins');

\echo 'Discussions : la photo de Budi, la série pas encore gardée'
select pg_temp.check((select partner_avatar_path from public.my_conversations())
    = '00000000-0000-0000-0000-0000000000b4/avatar-1.jpg', 'photo de l''autre');
select pg_temp.check((select not streak_safe_today from public.my_conversations()), 'une seule personne a écrit');
reset role;
update public.conversations set status = 'accepted';
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b4');
insert into public.messages (id, conversation_id, sender_id, kind, body)
    select gen_random_uuid(), id, '00000000-0000-0000-0000-0000000000b4', 'text', 'Halo Ana !'
    from public.my_conversations();
select pg_temp.check((select streak_safe_today from public.my_conversations()), 'les deux ont écrit aujourd''hui');

\echo 'Un gel du mois utilisé : il reste le gel gagné'
reset role;
update public.daily_streaks set bonus_freezes = 1 where user_id = '00000000-0000-0000-0000-0000000000a4';
insert into public.streak_freezes (conversation_id, day, user_id)
    select id, (now() at time zone 'UTC')::date, '00000000-0000-0000-0000-0000000000a4' from public.conversations;
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a4');
select pg_temp.check(public.freezes_left() = 1, 'allocation du mois épuisée, stock gagné intact');

reset role;
set role anon;
select pg_temp.check(not has_function_privilege('anon', 'public.open_today()', 'execute'), 'anon refusé');
reset role;
