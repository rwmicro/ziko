-- Scénario langues de l'interface : les six langues de l'app passent, les autres non.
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

insert into auth.users (id) values ('00000000-0000-0000-0000-0000000002b1');
insert into public.profiles (id, first_name, birth_date, city, time_zone) values
 ('00000000-0000-0000-0000-0000000002b1', 'Yuki', '1995-01-01', 'Osaka', 'Asia/Tokyo');
select pg_temp.check(ui_language = 'fr', 'une version qui ne dit pas sa langue reste en français')
from public.profiles where id = '00000000-0000-0000-0000-0000000002b1';

set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-0000000002b1', false);

\echo 'La personne choisit sa langue et écrit à l''aide dans cette langue'
do $$
declare
    l text;
begin
    foreach l in array array['id', 'en', 'es', 'pt', 'ja', 'fr'] loop
        update public.profiles set ui_language = l where id = '00000000-0000-0000-0000-0000000002b1';
        if not found then raise exception 'ÉCHEC : langue % non enregistrée', l; end if;
        -- Cinq messages par jour au plus : le français passe déjà ailleurs.
        if l <> 'fr' then
            perform public.contact_support('question', 'Sujet', 'Un message assez long pour passer.', null, l);
        end if;
    end loop;
end $$;
select pg_temp.refused($$update public.profiles set ui_language = 'ko' where id = '00000000-0000-0000-0000-0000000002b1'$$);
select pg_temp.refused($$select public.contact_support('question', 'Sujet', 'Un message assez long.', null, 'ko')$$);
reset role;
select pg_temp.check((select count(distinct language) from public.support_tickets
                      where user_id = '00000000-0000-0000-0000-0000000002b1') = 5, 'cinq messages, cinq langues');
