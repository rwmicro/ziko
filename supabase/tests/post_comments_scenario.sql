-- Scénario commentaires du Fil : écrire, lire, compter, supprimer, signaler, bloquer.
-- À lancer sur une base locale, jamais sur Supabase.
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

-- a = Ana (publie), b = Budi, c = Citra, d = Dewi, e = Eko : ils commentent.
insert into auth.users (id) values
 ('00000000-0000-0000-0000-0000000001a1'), ('00000000-0000-0000-0000-0000000001b1'),
 ('00000000-0000-0000-0000-0000000001c1'), ('00000000-0000-0000-0000-0000000001d1'),
 ('00000000-0000-0000-0000-0000000001e1');
insert into public.profiles (id, first_name, birth_date, city, time_zone) values
 ('00000000-0000-0000-0000-0000000001a1', 'Ana', '1995-01-01', 'Lyon', 'Europe/Paris'),
 ('00000000-0000-0000-0000-0000000001b1', 'Budi', '1996-02-02', 'Bandung', 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-0000000001c1', 'Citra', '1997-03-03', 'Jakarta', 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-0000000001d1', 'Dewi', '1998-04-04', 'Medan', 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-0000000001e1', 'Eko', '1999-05-05', 'Solo', 'Asia/Jakarta');
insert into public.user_languages (user_id, language_code, is_native, level) values
 ('00000000-0000-0000-0000-0000000001a1', 'fr', true, null),
 ('00000000-0000-0000-0000-0000000001a1', 'id', false, 'A2'),
 ('00000000-0000-0000-0000-0000000001b1', 'id', true, null),
 ('00000000-0000-0000-0000-0000000001b1', 'fr', false, 'A2'),
 ('00000000-0000-0000-0000-0000000001c1', 'id', true, null),
 ('00000000-0000-0000-0000-0000000001c1', 'fr', false, 'A1'),
 ('00000000-0000-0000-0000-0000000001d1', 'id', true, null),
 ('00000000-0000-0000-0000-0000000001d1', 'fr', false, 'A1'),
 ('00000000-0000-0000-0000-0000000001e1', 'id', true, null),
 ('00000000-0000-0000-0000-0000000001e1', 'fr', false, 'A1');

set role authenticated;

\echo 'La table est fermée'
select pg_temp.as_user('00000000-0000-0000-0000-0000000001b1');
select pg_temp.refused($$select * from public.post_comments$$);
select pg_temp.refused($$insert into public.post_comments (post_id, author_id, body) values (gen_random_uuid(), '00000000-0000-0000-0000-0000000001b1', 'x')$$);
select pg_temp.refused($$select * from public.post_comment_reports$$);

\echo 'Ana publie, Budi et Citra commentent'
select pg_temp.as_user('00000000-0000-0000-0000-0000000001a1');
select public.create_post('00000000-0000-0000-0000-0000000c0a01', 'id', 'text', 'Saya suka film Prancis.');
select pg_temp.as_user('00000000-0000-0000-0000-0000000001b1');
select public.comment_post('00000000-0000-0000-0000-0000000c0a01', '  Coba nonton Amélie !  ');
select pg_temp.refused($$select public.comment_post('00000000-0000-0000-0000-0000000c0a01', '   ')$$);
select pg_temp.refused($$select public.comment_post('00000000-0000-0000-0000-0000000c0a01', repeat('a', 1001))$$);
select pg_temp.refused($$select public.comment_post(gen_random_uuid(), 'x')$$);
select pg_temp.as_user('00000000-0000-0000-0000-0000000001c1');
select public.comment_post('00000000-0000-0000-0000-0000000c0a01', 'Intouchables juga bagus.');

\echo 'Lire et compter'
select pg_temp.as_user('00000000-0000-0000-0000-0000000001a1');
select pg_temp.check((select count(*) from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01')) = 2, 'deux commentaires');
select pg_temp.check((select body from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01') limit 1) = 'Coba nonton Amélie !', 'le plus ancien d''abord, espaces retirés');
select pg_temp.check((select bool_and(can_delete) from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01')), 'l''autrice peut tout supprimer sous sa publication');
select pg_temp.check((select comments from public.feed('mine') where id = '00000000-0000-0000-0000-0000000c0a01') = 2, 'le Fil compte deux commentaires');

\echo 'Supprimer : le sien oui, celui des autres non (sauf sous sa publication)'
select pg_temp.as_user('00000000-0000-0000-0000-0000000001c1');
select pg_temp.check((select count(*) from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01') where can_delete) = 1, 'Citra ne peut supprimer que le sien');
select pg_temp.refused($$select public.delete_post_comment((select id from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01') where not mine))$$);
select public.delete_post_comment((select id from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01') where mine));
select pg_temp.check((select count(*) from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01')) = 1, 'il reste celui de Budi');

\echo 'Bloquer cache les commentaires dans les deux sens'
select pg_temp.as_user('00000000-0000-0000-0000-0000000001a1');
insert into public.blocks (blocker_id, blocked_id) values ('00000000-0000-0000-0000-0000000001a1', '00000000-0000-0000-0000-0000000001b1');
select pg_temp.check((select count(*) from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01')) = 0, 'Ana ne voit plus Budi');
select pg_temp.check((select comments from public.feed('mine') where id = '00000000-0000-0000-0000-0000000c0a01') = 0, 'ni dans le compteur');
delete from public.blocks where blocker_id = '00000000-0000-0000-0000-0000000001a1';

\echo 'Trois signalements masquent le commentaire, sauf pour son auteur'
select pg_temp.refused($$select public.report_post_comment((select id from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01') limit 1), 'nope')$$);
select public.report_post_comment((select id from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01') limit 1), 'mockery');
select pg_temp.as_user('00000000-0000-0000-0000-0000000001d1');
select public.report_post_comment((select id from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01') limit 1), 'hateful');
select pg_temp.check((select count(*) from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01')) = 1, 'encore visible après deux');
select pg_temp.as_user('00000000-0000-0000-0000-0000000001e1');
select public.report_post_comment((select id from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01') limit 1), 'other', p_block => true);
select pg_temp.check((select count(*) from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01')) = 0, 'masqué après trois (et Eko a bloqué Budi)');
select pg_temp.as_user('00000000-0000-0000-0000-0000000001a1');
select pg_temp.check((select count(*) from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01')) = 0, 'masqué pour Ana');
select pg_temp.as_user('00000000-0000-0000-0000-0000000001b1');
select pg_temp.check((select count(*) from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01')) = 1, 'Budi voit encore le sien');
select pg_temp.refused($$select public.report_post_comment((select id from public.post_comments_of('00000000-0000-0000-0000-0000000c0a01') limit 1), 'other')$$);

reset role;
