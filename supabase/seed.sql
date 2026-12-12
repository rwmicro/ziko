-- Faux utilisateurs pour la Supabase LOCALE uniquement (supabase start / supabase db reset).
-- Jamais chargé sur le projet de test ni sur la production : supabase db push n'exécute pas ce fichier.
--
-- But : voir toutes les interfaces avec de vraies données (fil, discussions, corrections, séries,
-- demandes, avis, carnet) en passant par la vraie base et ses règles d'accès.
--
-- Connexion depuis l'app (pointée sur la Supabase locale), e-mail + mot de passe :
--   martin@lezo.local  (le compte principal : français, apprend l'indonésien)
--   ayu@lezo.local     (sa partenaire : indonésienne, apprend le français)
--   … et les autres : <prénom>@lezo.local
-- Mot de passe commun, local seulement : lezo-local-2026
--
-- Les dates partent de now() : après chaque « supabase db reset », tout a l'air récent.

begin;

---------------------------------------------------------------------------
-- 1. Les personnes
---------------------------------------------------------------------------
create temporary table seed_people (
    n int primary key, slug text, first_name text, age int, city text, show_city boolean, country text, tz text,
    native text, learning text, level public.cefr_level, interests text[], verified boolean,
    correction public.correction_preference, seen interval
) on commit drop;

insert into seed_people values
 ( 1, 'martin',  'Martin',  29, 'Lyon',        true,  'FR', 'Europe/Paris',        'fr', 'id', 'A2', '{Cinéma,Cuisine,Voyage}',  true,  'major_only', '0 minutes'),
 ( 2, 'ayu',     'Ayu',     26, 'Bandung',     true,  'ID', 'Asia/Jakarta',        'id', 'fr', 'B1', '{Cinéma,Cuisine,Photo}',   true,  'all',        '0 minutes'),
 ( 3, 'budi',    'Budi',    24, 'Jakarta',     true,  'ID', 'Asia/Jakarta',        'id', 'fr', 'B1', '{Foot,Photo}',             false, 'all',        '40 minutes'),
 ( 4, 'sari',    'Sari',    31, 'Yogyakarta',  true,  'ID', 'Asia/Jakarta',        'id', 'fr', 'A1', '{Art,Photo}',              true,  'major_only', '2 hours'),
 ( 5, 'rizky',   'Rizky',   28, 'Denpasar',    true,  'ID', 'Asia/Makassar',       'id', 'fr', 'B2', '{Surf,Musique}',           false, 'all',        '0 minutes'),
 ( 6, 'dewi',    'Dewi',    23, 'Makassar',    false, 'ID', 'Asia/Makassar',       'id', 'fr', 'A2', '{Voyage,Cuisine}',         true,  'all',        '3 hours'),
 ( 7, 'putri',   'Putri',   27, 'Medan',       true,  'ID', 'Asia/Jakarta',        'id', 'fr', 'B1', '{Musique,Cuisine}',        false, 'major_only', '1 day'),
 ( 8, 'nadia',   'Nadia',   29, 'Amsterdam',   true,  'NL', 'Europe/Amsterdam',    'id', 'fr', 'B2', '{Voyage,Cuisine}',         true,  'all',        '0 minutes'),
 ( 9, 'kevin',   'Kevin',   25, 'Singapour',   true,  'SG', 'Asia/Singapore',      'id', 'fr', 'A2', '{Cinéma}',                 false, 'all',        '5 hours'),
 (10, 'maya',    'Maya',    32, 'Montréal',    true,  'CA', 'America/Toronto',     'id', 'fr', 'C1', '{Musique,Voyage}',         true,  'none',       '20 minutes'),
 (11, 'yosef',   'Yosef',   30, 'Jayapura',    true,  'ID', 'Asia/Jayapura',       'id', 'fr', 'B1', '{Randonnée}',              false, 'all',        '2 days'),
 (12, 'lestari', 'Lestari', 27, 'Los Angeles', true,  'US', 'America/Los_Angeles', 'id', 'fr', 'A1', '{Cinéma,Photo}',           false, 'all',        '0 minutes'),
 (13, 'camille', 'Camille', 33, 'Lyon',        true,  'FR', 'Europe/Paris',        'fr', 'id', 'B1', '{Cuisine,Randonnée}',      true,  'all',        '1 hour'),
 -- Sans discussion avec Martin : ils remplissent l'onglet Partenaires.
 (14, 'andi',    'Andi',    34, 'Makassar',    true,  'ID', 'Asia/Makassar',       'id', 'fr', 'A2', '{Foot,Cuisine}',           false, 'all',        '3 hours'),
 (15, 'fajar',   'Fajar',   22, 'Surabaya',    true,  'ID', 'Asia/Jakarta',        'id', 'fr', 'B1', '{Cinéma,Jeux vidéo}',      true,  'all',        '0 minutes'),
 (16, 'intan',   'Intan',   28, 'Berlin',      true,  'DE', 'Europe/Berlin',       'id', 'fr', 'B2', '{Voyage,Photo}',           true,  'major_only', '10 minutes'),
 (17, 'bayu',    'Bayu',    35, 'Tokyo',       true,  'JP', 'Asia/Tokyo',          'id', 'fr', 'A1', '{Cuisine,Randonnée}',      false, 'all',        '6 hours'),
 (18, 'wulan',   'Wulan',   26, 'Bogor',       false, 'ID', 'Asia/Jakarta',        'id', 'fr', 'A2', '{Musique,Art}',            false, 'none',       '1 day');

-- Identifiants stables, faciles à reconnaître : 5eed0000-…-0000000000NN.
create function pg_temp.uid(n int) returns uuid language sql immutable as $$
    select ('5eed0000-0000-0000-0000-' || lpad(n::text, 12, '0'))::uuid
$$;
create function pg_temp.who(s text) returns uuid language sql stable as $$
    select pg_temp.uid(n) from seed_people where slug = s
$$;

insert into auth.users (
    instance_id, id, aud, role, email, encrypted_password, email_confirmed_at,
    raw_app_meta_data, raw_user_meta_data, created_at, updated_at,
    confirmation_token, email_change, email_change_token_new, recovery_token
)
select '00000000-0000-0000-0000-000000000000', pg_temp.uid(n), 'authenticated', 'authenticated',
       slug || '@lezo.local', extensions.crypt('lezo-local-2026', extensions.gen_salt('bf')), now(),
       '{"provider": "email", "providers": ["email"]}', '{}', now() - interval '60 days', now(),
       '', '', '', ''
from seed_people;

insert into auth.identities (id, user_id, provider_id, provider, identity_data, last_sign_in_at, created_at, updated_at)
select gen_random_uuid(), pg_temp.uid(n), pg_temp.uid(n)::text, 'email',
       jsonb_build_object('sub', pg_temp.uid(n)::text, 'email', slug || '@lezo.local', 'email_verified', true),
       now(), now() - interval '60 days', now()
from seed_people;

insert into public.profiles (
    id, first_name, birth_date, city, country_code, show_city, time_zone, correction_preference,
    is_verified, interests, created_at, last_seen_at
)
select pg_temp.uid(n), first_name, (current_date - make_interval(years => age) - interval '45 days')::date,
       city, country, show_city, tz, correction, verified, interests, now() - interval '60 days', now() - seen
from seed_people;

insert into public.user_languages (user_id, language_code, is_native, level)
select pg_temp.uid(n), native, true, null from seed_people
union all
select pg_temp.uid(n), learning, false, level from seed_people;

---------------------------------------------------------------------------
-- 2. Les discussions de Martin
---------------------------------------------------------------------------
-- Pas de notifications pour des messages inventés : les déclencheurs de messages restent muets.
set local session_replication_role = replica;

create temporary table seed_conv (slug text primary key, id uuid, requested_by text, status public.conversation_status)
on commit drop;
insert into seed_conv values
 ('ayu',   gen_random_uuid(), 'martin', 'accepted'),
 ('nadia', gen_random_uuid(), 'nadia',  'accepted'),
 ('putri', gen_random_uuid(), 'putri',  'accepted'),
 ('maya',  gen_random_uuid(), 'martin', 'accepted'),
 ('rizky', gen_random_uuid(), 'rizky',  'accepted'),
 ('sari',  gen_random_uuid(), 'sari',   'requested'),  -- demande reçue
 ('dewi',  gen_random_uuid(), 'dewi',   'requested'),  -- demande reçue
 ('budi',  gen_random_uuid(), 'martin', 'requested');  -- demande envoyée, sans réponse

insert into public.conversations (id, requested_by, status, created_at, background)
select id, pg_temp.who(requested_by), status, now() - interval '20 days',
       case slug when 'nadia' then 'lagoon' when 'maya' then 'forest' else 'sky' end
from seed_conv;

insert into public.conversation_members (conversation_id, user_id, joined_at)
select id, pg_temp.who('martin'), now() - interval '20 days' from seed_conv
union all
select id, pg_temp.who(slug), now() - interval '20 days' from seed_conv;

create function pg_temp.say(conv text, sender text, body text, ago interval,
                            kind public.message_kind default 'text', reply uuid default null)
returns uuid language plpgsql as $$
declare mid uuid := gen_random_uuid();
begin
    insert into public.messages (id, conversation_id, sender_id, kind, body, reply_to_id, created_at)
    values (mid, (select id from seed_conv where slug = conv), pg_temp.who(sender), kind, body, reply, now() - ago);
    return mid;
end $$;

create function pg_temp.correction(original text, corrected text, note text, tag text default 'grammaire')
returns text language sql immutable as $$
    select jsonb_build_object('original', original, 'corrected', corrected, 'note', note, 'tags', jsonb_build_array(tag))::text
$$;

-- Séries : un échange par jour (les deux écrivent), comme le compte conversation_streak.
do $$
declare d int;
begin
    for d in 1..5 loop     -- Ayu : 6 jours d'affilée avec aujourd'hui
        perform pg_temp.say('ayu', 'martin', 'Selamat pagi Ayu! Hari ke-' || (6 - d) || ' 🙂', make_interval(days => d, hours => 2));
        perform pg_temp.say('ayu', 'ayu', 'Bonjour Martin ! Bonne journée à Lyon !', make_interval(days => d, hours => 1));
    end loop;
    for d in 1..13 loop    -- Nadia : 14 jours
        perform pg_temp.say('nadia', 'nadia', 'Halo Martin, apa kabar hari ini?', make_interval(days => d, hours => 3));
        perform pg_temp.say('nadia', 'martin', 'Baik, terima kasih! Dan toi ?', make_interval(days => d, hours => 2));
    end loop;
    for d in 1..2 loop     -- Putri : 2 jours
        perform pg_temp.say('putri', 'putri', 'Kamu suka musik apa?', make_interval(days => d, hours => 4));
        perform pg_temp.say('putri', 'martin', 'Saya suka jazz!', make_interval(days => d, hours => 3));
    end loop;
end $$;

-- Ayu : corrections, proposition d'appel, messages non lus.
do $$
declare mine uuid; call_at timestamptz := date_trunc('hour', now()) + interval '1 day 2 hours';
begin
    perform pg_temp.say('ayu', 'martin', 'Halo Ayu! Film apa yang terakhir membuatmu menangis?', '3 hours');
    perform pg_temp.say('ayu', 'ayu', 'Halo Martin ! « Coco », tu connais ?', '2 hours 50 minutes');
    mine := pg_temp.say('ayu', 'martin', 'Saya suka film itu sangat.', '2 hours 40 minutes');
    perform pg_temp.say('ayu', 'ayu',
        pg_temp.correction('Saya suka film itu sangat.', 'Saya sangat suka film itu.',
                           '« Sangat » se place avant ce qu''il renforce.'),
        '2 hours 38 minutes', 'correction', mine);
    perform pg_temp.say('ayu', 'ayu', jsonb_build_object('at', call_at, 'minutes', 15)::text, '2 hours 30 minutes', 'call_proposal');
    perform pg_temp.say('ayu', 'ayu', 'Ton indonésien est déjà bien !', '5 minutes');
    perform pg_temp.say('ayu', 'ayu', 'Tu fais quoi ce soir ?', '3 minutes');
end $$;

-- Nadia : la dernière chose est une correction (filtre « Corrections »).
do $$
declare mine uuid;
begin
    perform pg_temp.say('nadia', 'nadia', 'Kamu sudah lama tinggal di Lyon?', '2 hours 10 minutes');
    mine := pg_temp.say('nadia', 'martin', 'Saya sudah tinggal di Lyon sejak lima tahun.', '2 hours 5 minutes');
    perform pg_temp.say('nadia', 'nadia',
        pg_temp.correction('Saya sudah tinggal di Lyon sejak lima tahun.', 'Saya sudah tinggal di Lyon selama lima tahun.',
                           '« Sejak » + une date, « selama » + une durée.'),
        '2 hours', 'correction', mine);
end $$;

select pg_temp.say('putri', 'putri', 'Terima kasih banyak !', '1 day 1 hour');
select pg_temp.say('putri', 'martin', 'Sama-sama, à demain !', '1 day');
select pg_temp.say('maya', 'martin', 'Halo Maya! Apa kabar di Kanada?', '7 days');
select pg_temp.say('maya', 'maya', 'Baik ! Il fait -15 °C ici 🥶', '6 days 20 hours');
select pg_temp.say('maya', 'martin', 'Wah, dingin sekali!', '6 days');
select pg_temp.say('rizky', 'rizky', 'Tu viens à Bali quand ? Je t''apprends le surf 🏄', '9 hours');
select pg_temp.say('sari', 'sari', 'Bonjour Martin ! J''ai vu que tu aimes l''art. Tu connais des musées à Lyon ?', '40 minutes');
select pg_temp.say('dewi', 'dewi', 'Salut ! Je vais à Lyon en mars, tu as des conseils ?', '5 hours');
select pg_temp.say('budi', 'martin', 'Halo Budi! Kamu dukung tim mana?', '3 days');

update public.conversations c
set last_message_at = coalesce((select max(m.created_at) from public.messages m where m.conversation_id = c.id), c.created_at)
where c.id in (select id from seed_conv);

-- Ce que Martin a déjà lu : tout, sauf les derniers messages d'Ayu, Sari, Dewi et Rizky.
update public.conversation_members cm
set last_read_message_id = (
    select m.id from public.messages m
    where m.conversation_id = cm.conversation_id
      and (cm.user_id <> pg_temp.who('martin')
           or sc.slug not in ('ayu', 'sari', 'dewi', 'rizky')
           or m.created_at < now() - interval '2 hours 20 minutes' and sc.slug = 'ayu')
    order by m.created_at desc limit 1)
from seed_conv sc
where sc.id = cm.conversation_id;

set local session_replication_role = origin;

---------------------------------------------------------------------------
-- 3. Le fil : publications, corrections, « j'aime »
---------------------------------------------------------------------------
create temporary table seed_posts (k text primary key, id uuid, author text, language text, body text, prompt text, ago interval)
on commit drop;
insert into seed_posts values
 ('ayu1',    gen_random_uuid(), 'ayu',     'fr', 'Je suis très excitée pour mon voyage à Paris le mois prochain ! Des conseils pour un premier séjour ?', null, '2 hours'),
 ('budi1',   gen_random_uuid(), 'budi',    'id', 'Hari ini hujan terus di Jakarta. Cocok buat nonton film sambil minum teh. Ada rekomendasi film Prancis?', null, '3 hours'),
 ('sari1',   gen_random_uuid(), 'sari',    'fr', 'Hier, je suis allé au marché et j''ai acheté des mangues. Elles étaient très bonnes !', null, '5 hours'),
 ('nadia1',  gen_random_uuid(), 'nadia',   'fr', 'Ce week-end, je suis allée à Paris en train. Il a pris seulement trois heures !', null, '7 hours'),
 ('kevin1',  gen_random_uuid(), 'kevin',   'fr', 'Quelqu''un connaît un bon film français pour débutant ?', 'Pose une question à la communauté', '11 hours'),
 ('putri1',  gen_random_uuid(), 'putri',   'id', 'Siapa yang suka masak? Saya baru belajar bikin rendang, ternyata butuh 4 jam!', null, '26 hours'),
 ('maya1',   gen_random_uuid(), 'maya',    'id', 'Di Montréal sudah turun salju pertama. Kalian pernah lihat salju?', null, '30 hours'),
 ('camille1',gen_random_uuid(), 'camille', 'id', 'Saya baru pulang dari Bali. Orang-orangnya ramah sekali!', null, '2 days'),
 ('martin1', gen_random_uuid(), 'martin',  'id', 'Kemarin saya masak nasi goreng untuk pertama kali. Rasanya enak sekali!', null, '20 hours'),
 ('martin2', gen_random_uuid(), 'martin',  'id', 'Kota saya, Lyon, terkenal dengan makanannya. Kalau kamu datang, saya bisa jadi pemandu!', 'Présente ta ville en trois phrases', '3 days'),
 ('martin3', gen_random_uuid(), 'martin',  'id', 'Saya belajar bahasa Indonesia karena saya mau ke Bali tahun depan.', null, '8 days');

insert into public.posts (id, author_id, language, kind, body, prompt, created_at)
select id, pg_temp.who(author), language, 'text', body, prompt, now() - ago from seed_posts;

insert into public.post_corrections (post_id, author_id, original, corrected, note, created_at)
select p.id, pg_temp.who(c.author), c.original, c.corrected, c.note, now() - c.ago
from (values
    ('ayu1',    'camille', 'Je suis très excitée pour', 'J''ai trop hâte de faire', 'Plus naturel à l''oral.', interval '1 hour'),
    ('ayu1',    'martin',  'mon voyage à Paris',        'mon voyage à Paris',      null,                       interval '50 minutes'),
    ('sari1',   'camille', 'je suis allé',              'je suis allée',           'Accord au féminin.',       interval '4 hours'),
    ('nadia1',  'martin',  'Il a pris seulement',       'Ça n''a pris que',        null,                       interval '6 hours'),
    ('martin1', 'ayu',     'enak sekali',               'enak banget',             'Plus familier, à l''oral.', interval '18 hours'),
    ('martin1', 'nadia',   'Kemarin saya masak',        'Kemarin saya memasak',    null,                       interval '17 hours'),
    ('martin3', 'budi',    'karena saya mau ke Bali',   'karena saya ingin ke Bali', null,                     interval '7 days')
) as c(post, author, original, corrected, note, ago)
join seed_posts p on p.k = c.post
where c.original <> c.corrected;

-- Des « j'aime » : chaque publication en reçoit de quelques personnes, jamais de son auteur.
insert into public.post_likes (post_id, user_id, created_at)
select p.id, pg_temp.uid(s.n), now() - p.ago + interval '10 minutes'
from seed_posts p
join seed_people s on s.slug <> p.author and (s.n + length(p.body)) % 3 <> 0;

---------------------------------------------------------------------------
-- 4. Avis reçus par Martin (et un pour Ayu)
---------------------------------------------------------------------------
insert into public.partner_reviews (reviewer_id, reviewee_id, rating, body, created_at)
select pg_temp.who(r), pg_temp.who(t), rating, body, now() - ago
from (values
    ('ayu',   'martin', 5, 'Très patient, et il explique bien les expressions françaises.', interval '2 days'),
    ('budi',  'martin', 5, 'Seru banget ngobrol sama Martin!',                              interval '6 days'),
    ('sari',  'martin', 4, null,                                                            interval '12 days'),
    ('nadia', 'martin', 5, 'On a parlé une heure sans voir le temps passer.',               interval '15 days'),
    ('putri', 'martin', 5, 'Martin corrige avec gentillesse. Terima kasih!',                interval '21 days'),
    ('maya',  'martin', 5, null,                                                            interval '30 days'),
    ('martin','ayu',    5, 'Super patiente, et drôle !',                                    interval '2 days')
) as v(r, t, rating, body, ago);

---------------------------------------------------------------------------
-- 5. Le carnet de Martin : des mots à revoir aujourd'hui, d'autres plus tard
---------------------------------------------------------------------------
insert into public.notebook_entries (user_id, language, term, meaning, example, source, source_name, box, due_at, created_at)
select pg_temp.who('martin'), 'id', term, meaning, example, source, source_name, box, now() + due, now() - interval '10 days'
from (values
    ('sangat',       'très',                'Saya sangat suka film itu.',      'correction', 'Ayu',   1, interval '-2 hours'),
    ('selama',       'pendant (une durée)', 'Selama lima tahun.',              'correction', 'Nadia', 0, interval '-1 hour'),
    ('enak banget',  'trop bon',            'Nasi gorengnya enak banget!',     'post',       'Ayu',   1, interval '-30 minutes'),
    ('pemandu',      'guide',               'Saya bisa jadi pemandu.',         'manual',     null,    2, interval '-10 minutes'),
    ('dingin',       'froid',               'Wah, dingin sekali!',             'call',       'Maya',  0, interval '-5 minutes'),
    ('terima kasih', 'merci',               null,                              'manual',     null,    5, interval '20 days'),
    ('kemarin',      'hier',                'Kemarin saya masak.',             'post',       null,    3, interval '4 days'),
    ('ramah',        'aimable',             'Orang-orangnya ramah sekali!',    'post',       'Camille', 2, interval '2 days')
) as v(term, meaning, example, source, source_name, box, due);

---------------------------------------------------------------------------
-- Série du jour : Martin a ouvert l'app les 13 derniers jours. Sa prochaine ouverture fait
-- le 14ᵉ jour : la bannière du cadeau (un gel de série) s'affiche. Il a déjà gagné un gel.
---------------------------------------------------------------------------
insert into public.daily_opens (user_id, day)
select pg_temp.who('martin'), (now() at time zone 'Europe/Paris')::date - d from generate_series(1, 13) d;
insert into public.daily_streaks (user_id, best, bonus_freezes, rewards)
values (pg_temp.who('martin'), 13, 1, 1);

commit;
