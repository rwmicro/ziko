-- Scénario signets : garder une publication ou une note, la retrouver, et ne rien voir de ce qui est caché.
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

-- a = Ana (garde), b = Budi (publie), c = Citra (garde aussi).
insert into auth.users (id) values ('00000000-0000-0000-0000-0000000001a1'), ('00000000-0000-0000-0000-0000000001b1'), ('00000000-0000-0000-0000-0000000001c1');
insert into public.profiles (id, first_name, birth_date, city, time_zone) values
 ('00000000-0000-0000-0000-0000000001a1', 'Ana', '1995-01-01', 'Lyon', 'Europe/Paris'),
 ('00000000-0000-0000-0000-0000000001b1', 'Budi', '1996-02-02', 'Bandung', 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-0000000001c1', 'Citra', '1997-03-03', 'Jakarta', 'Asia/Jakarta');
insert into public.user_languages (user_id, language_code, is_native, level) values
 ('00000000-0000-0000-0000-0000000001a1', 'fr', true, null), ('00000000-0000-0000-0000-0000000001a1', 'id', false, 'A2'),
 ('00000000-0000-0000-0000-0000000001b1', 'id', true, null), ('00000000-0000-0000-0000-0000000001b1', 'fr', false, 'A2'),
 ('00000000-0000-0000-0000-0000000001c1', 'id', true, null), ('00000000-0000-0000-0000-0000000001c1', 'fr', false, 'A1');
insert into public.notes (id, slug, language, written_in, topic, level, title, blocks, published) values
 ('00000000-0000-0000-0000-0000000d0b01', 'signet-visible', 'id', 'fr', 'culture', 'A2', 'Une note', '[{"type":"p","text":"Début"}]', true),
 ('00000000-0000-0000-0000-0000000d0b02', 'signet-cachee', 'id', 'fr', 'culture', 'A2', 'Un brouillon', '[]', false);

set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000001b1');
select public.create_post('00000000-0000-0000-0000-0000000c0b01', 'id', 'text', 'Pertama');
select public.create_post('00000000-0000-0000-0000-0000000c0b02', 'id', 'text', 'Kedua');
select public.create_post('00000000-0000-0000-0000-0000000c0b03', 'id', 'text', 'Untuk partner', p_partners_only => true);

\echo 'Les tables sont fermées'
select pg_temp.as_user('00000000-0000-0000-0000-0000000001a1');
select pg_temp.refused($$select * from public.saved_posts$$);
select pg_temp.refused($$insert into public.saved_notes (user_id, note_id) values ('00000000-0000-0000-0000-0000000001a1', '00000000-0000-0000-0000-0000000d0b01')$$);

\echo 'Garder une publication, deux fois sans effet'
select public.save_post('00000000-0000-0000-0000-0000000c0b02', true);
select pg_sleep(0.01);
select public.save_post('00000000-0000-0000-0000-0000000c0b01', true);
select public.save_post('00000000-0000-0000-0000-0000000c0b01', true);
select pg_temp.check((select array_agg(body) = array['Pertama', 'Kedua'] from public.feed('saved')), 'le dernier gardé d''abord');
select pg_temp.check((select count(*) = 2 from public.feed('for_you')), 'le Fil ne change pas');
select pg_temp.refused($$select public.save_post('00000000-0000-0000-0000-0000000c0b03', true)$$);
select pg_temp.refused($$select public.save_post(gen_random_uuid(), true)$$);

\echo 'Mes signets ne sont qu''à moi'
select pg_temp.as_user('00000000-0000-0000-0000-0000000001c1');
select pg_temp.check((select count(*) = 0 from public.feed('saved')), 'Citra ne voit pas ceux d''Ana');
select public.save_post('00000000-0000-0000-0000-0000000c0b01', false);
select pg_temp.as_user('00000000-0000-0000-0000-0000000001a1');
select pg_temp.check((select count(*) = 2 from public.feed('saved')), 'et ne peut pas les retirer');

\echo 'Une note'
select public.save_note('00000000-0000-0000-0000-0000000d0b01', true);
select pg_temp.refused($$select public.save_note('00000000-0000-0000-0000-0000000d0b02', true)$$);
select pg_temp.check((select count(*) = 1 and min(title) = 'Une note' and min(summary) = 'Début' from public.my_saved_notes()), 'la note est gardée');

\echo 'Mes données téléchargées contiennent mes signets'
select pg_temp.check((select jsonb_array_length(e -> 'posts_saved') = 2 and jsonb_array_length(e -> 'notes_saved') = 1
                         and e ? 'messages_kept' from public.export_my_data() e), 'export complet');

\echo 'Ne plus garder'
select public.save_note('00000000-0000-0000-0000-0000000d0b01', false);
select public.save_post('00000000-0000-0000-0000-0000000c0b02', false);
select pg_temp.check((select count(*) = 0 from public.my_saved_notes()) and (select count(*) = 1 from public.feed('saved')), 'retirés');

\echo 'Bloquer cache le signet, supprimer la publication l''efface'
insert into public.blocks (blocker_id, blocked_id) values ('00000000-0000-0000-0000-0000000001a1', '00000000-0000-0000-0000-0000000001b1');
select pg_temp.check((select count(*) = 0 from public.feed('saved')), 'caché tant que Budi est bloqué');
delete from public.blocks where blocker_id = '00000000-0000-0000-0000-0000000001a1';
select pg_temp.check((select count(*) = 1 from public.feed('saved')), 'revenu');
select pg_temp.as_user('00000000-0000-0000-0000-0000000001b1');
select public.delete_post('00000000-0000-0000-0000-0000000c0b01');
reset role;
select pg_temp.check((select count(*) = 0 from public.saved_posts), 'effacé avec la publication');

\echo '200 signets au plus'
insert into public.posts (id, author_id, language, kind, body)
select ('00000000-0000-0000-0000-0000000e' || lpad(n::text, 4, '0'))::uuid, '00000000-0000-0000-0000-0000000001b1', 'id', 'text', 'p' || n from generate_series(1, 201) n;
insert into public.saved_posts (user_id, post_id)
select '00000000-0000-0000-0000-0000000001a1', ('00000000-0000-0000-0000-0000000e' || lpad(n::text, 4, '0'))::uuid from generate_series(1, 200) n;
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000001a1');
select pg_temp.refused($$select public.save_post('00000000-0000-0000-0000-0000000e0201', true)$$);
select public.save_post('00000000-0000-0000-0000-0000000e0200', true);
select pg_temp.check((select count(*) = 200 from public.feed('saved', p_limit => 200)), 'tous d''un coup');
select pg_temp.check((select count(*) = 50 from public.feed('for_you', p_limit => 200)), 'le Fil garde sa limite');

\echo 'Sans compte, rien'
reset role;
set role anon;
select pg_temp.refused($$select public.save_post('00000000-0000-0000-0000-0000000c0b02', true)$$);
select pg_temp.refused($$select * from public.my_saved_notes()$$);
reset role;
