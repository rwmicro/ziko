-- Suite du contenu des parcours : de quoi continuer après les cinq premières notes, et un premier niveau B1,
-- dans les deux sens de l'app. Mêmes règles que 20261210030000_path_content.sql : notes de l'équipe Ziko,
-- à faire relire par des natifs ; rejouer cette migration ne duplique rien.

create or replace function pg_temp.note(
    p_slug text, p_language text, p_written_in text, p_topic text, p_level text, p_title text, p_minutes int, p_blocks jsonb
) returns uuid language sql as $$
    insert into public.notes (slug, language, written_in, topic, level, title, read_minutes, blocks, author_label, reviewers)
    values (p_slug, p_language, p_written_in, p_topic, p_level::public.cefr_level, p_title, p_minutes, p_blocks, 'Ziko', 0)
    on conflict (slug) do update set
        language = excluded.language, written_in = excluded.written_in, topic = excluded.topic, level = excluded.level,
        title = excluded.title, read_minutes = excluded.read_minutes,
        -- Une note déjà améliorée par des natifs garde leur version.
        blocks = case when exists (select 1 from public.note_proposals p where p.note_id = public.notes.id and p.status = 'accepted')
                      then public.notes.blocks else excluded.blocks end
    returning id;
$$;

create or replace function pg_temp.mission(
    p_slug text, p_language text, p_written_in text, p_level text, p_title text, p_description text, p_minutes int, p_expressions jsonb
) returns uuid language sql as $$
    insert into public.missions (slug, language, written_in, level, title, description, minutes, expressions)
    values (p_slug, p_language, p_written_in, p_level::public.cefr_level, p_title, p_description, p_minutes, p_expressions)
    on conflict (slug) do update set
        language = excluded.language, written_in = excluded.written_in, level = excluded.level, title = excluded.title,
        description = excluded.description, minutes = excluded.minutes, expressions = excluded.expressions
    returning id;
$$;

create or replace function pg_temp.step(
    p_language text, p_written_in text, p_level text, p_position int, p_kind text, p_note uuid default null, p_mission uuid default null
) returns void language sql as $$
    insert into public.path_steps (language, written_in, level, position, kind, note_id, mission_id)
    values (p_language, p_written_in, p_level::public.cefr_level, p_position, p_kind, p_note, p_mission)
    on conflict (language, written_in, level, position) do update set
        kind = excluded.kind, note_id = excluded.note_id, mission_id = excluded.mission_id;
$$;

-- L'appel de fin de niveau reste la dernière étape : il recule pour laisser la place, avec sa progression.
create or replace function pg_temp.move_test(p_language text, p_written_in text, p_level text, p_to int)
returns void language sql as $$
    update public.path_steps s set position = p_to
     where s.language = p_language and s.written_in = p_written_in and s.level = p_level::public.cefr_level
       and s.kind = 'call_test' and s.position <> p_to
       and not exists (select 1 from public.path_steps o where o.language = p_language and o.written_in = p_written_in
                         and o.level = p_level::public.cefr_level and o.position = p_to);
$$;

---------------------------------------------------------------------------
-- Apprendre l'indonésien (notes en français)
---------------------------------------------------------------------------
select pg_temp.move_test('id', 'fr', 'A1', 7);
select pg_temp.step('id', 'fr', 'A1', 4, 'note', pg_temp.note(
    'id-angka-harga', 'id', 'fr', 'vocabulary', 'A1', 'Compter et demander un prix', 4,
    $j$[
      {"type": "p", "text": "Les nombres se construisent comme des briques : **belas** pour 11 à 19, **puluh** pour les dizaines, **ratus** pour les centaines, **ribu** pour les milliers."},
      {"type": "examples", "rows": [
        {"text": "satu, dua, tiga, empat, lima", "detail": "1, 2, 3, 4, 5"},
        {"text": "enam, tujuh, delapan, sembilan, sepuluh", "detail": "6, 7, 8, 9, 10"},
        {"text": "sebelas, dua belas", "detail": "11, 12"},
        {"text": "dua puluh lima", "detail": "25"},
        {"text": "seratus, seribu", "detail": "100, 1 000"}
      ]},
      {"type": "p", "text": "Quand il n'y en a qu'un, **satu** devient **se-** : sepuluh, sebelas, seratus, seribu."},
      {"type": "examples", "rows": [
        {"text": "Berapa harganya ?", "detail": "combien ça coûte ?"},
        {"text": "Dua puluh lima ribu", "detail": "25 000 roupies"}
      ]},
      {"type": "tip", "text": "À l'oral, on oublie souvent « ribu » : si on te dit « dua puluh » pour un café, c'est 20 000 roupies, pas 20."}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A1', 5, 'mission', null, pg_temp.mission(
    'id-pesan-makanan', 'id', 'fr', 'A1', 'Commande à manger', 'Jouez la scène : ton partenaire tient un warung, toi tu as faim', 10,
    $j$[
      {"text": "Saya mau…", "match": "saya mau", "meaning": "je voudrais…"},
      {"text": "Tidak pedas", "match": "tidak pedas", "meaning": "pas épicé"},
      {"text": "Berapa semuanya ?", "match": "berapa", "meaning": "combien en tout ?"},
      {"text": "Enak sekali !", "match": "enak", "meaning": "c'est délicieux !"}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A1', 6, 'note', pg_temp.note(
    'id-pelafalan', 'id', 'fr', 'pronunciation', 'A1', 'Lire l''indonésien à voix haute', 4,
    $j$[
      {"type": "p", "text": "Bonne nouvelle : l'indonésien se lit presque comme il s'écrit. Seules quelques lettres surprennent un francophone."},
      {"type": "examples", "rows": [
        {"text": "cinta", "detail": "c se dit « tch » : tchin-ta (amour)"},
        {"text": "jalan", "detail": "j se dit « dj » : dja-lan (rue)"},
        {"text": "buku", "detail": "u se dit « ou » : bou-kou (livre)"},
        {"text": "bunga", "detail": "ng comme dans « parking » : bou-nga (fleur)"},
        {"text": "mangga", "detail": "ngg : le même son, puis un g : mang-ga (mangue)"}
      ]},
      {"type": "p", "text": "Le **r** est roulé, et le **h** s'entend, même à la fin : **rumah** (maison) se termine par un souffle."},
      {"type": "tip", "text": "Demande à ton partenaire de t'envoyer « rumah » et « bunga » en vocal, puis réponds avec les tiens."}
    ]$j$::jsonb));
select pg_temp.move_test('id', 'fr', 'A2', 8);
select pg_temp.step('id', 'fr', 'A2', 6, 'note', pg_temp.note(
    'id-imbuhan', 'id', 'fr', 'grammar', 'A2', 'Ber-, me- : les verbes et leurs préfixes', 5,
    $j$[
      {"type": "p", "text": "Beaucoup de verbes sont une racine avec un préfixe devant. **Ber-** décrit souvent une activité, **me-** une action sur quelque chose."},
      {"type": "examples", "rows": [
        {"text": "belajar", "detail": "étudier (racine : ajar)"},
        {"text": "bermain", "detail": "jouer (racine : main)"},
        {"text": "membaca buku", "detail": "lire un livre (racine : baca)"},
        {"text": "menulis surat", "detail": "écrire une lettre (racine : tulis)"},
        {"text": "menonton film", "detail": "regarder un film (racine : tonton)"}
      ]},
      {"type": "p", "text": "Entre amis, **me-** disparaît très souvent : « Aku baca buku », « Aku nonton film »."},
      {"type": "tip", "text": "Un mot introuvable dans le dictionnaire ? Cherche sa racine : menulis est rangé à tulis."}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A2', 7, 'mission', null, pg_temp.mission(
    'id-rencana-bareng', 'id', 'fr', 'A2', 'Organisez quelque chose ensemble', 'Un appel, un film à regarder chacun chez soi, une recette : décidez quoi et quand', 10,
    $j$[
      {"text": "Kamu ada waktu ?", "match": "ada waktu", "meaning": "tu as du temps ?"},
      {"text": "Bagaimana kalau…", "match": "bagaimana kalau", "meaning": "et si…"},
      {"text": "Jam berapa ?", "match": "jam berapa", "meaning": "à quelle heure ?"},
      {"text": "Boleh !", "match": "boleh", "meaning": "d'accord, avec plaisir !"}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'B1', 1, 'note', pg_temp.note(
    'id-yang', 'id', 'fr', 'grammar', 'B1', 'Yang : le mot qui relie tout', 5,
    $j$[
      {"type": "p", "text": "**Yang** relie un nom à ce qu'on en dit. Il traduit à la fois « qui », « que » et « celui qui »."},
      {"type": "examples", "rows": [
        {"text": "orang yang tinggal di sini", "detail": "la personne qui habite ici"},
        {"text": "film yang saya tonton", "detail": "le film que j'ai regardé"},
        {"text": "yang merah", "detail": "celui qui est rouge, le rouge"},
        {"text": "Kamu mau yang mana ?", "detail": "tu veux lequel ?"}
      ]},
      {"type": "p", "text": "Avec un seul adjectif, on peut s'en passer : **rumah besar**, une grande maison. Avec yang, on insiste : **rumah yang besar**, la maison qui est grande (pas l'autre)."},
      {"type": "tip", "text": "Pour poser une question sur une personne, commence par « Siapa yang… ? » : « Siapa yang masak ? », qui a cuisiné ?"}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'B1', 2, 'mission', null, pg_temp.mission(
    'id-pendapat', 'id', 'fr', 'B1', 'Donne ton avis', 'Choisissez un sujet léger (ville ou campagne, café ou thé…) et comparez vos avis', 10,
    $j$[
      {"text": "Menurut saya…", "match": "menurut saya", "meaning": "à mon avis…"},
      {"text": "Saya setuju", "match": "saya setuju", "meaning": "je suis d'accord"},
      {"text": "Saya kurang setuju", "match": "kurang setuju", "meaning": "je ne suis pas vraiment d'accord"},
      {"text": "Tergantung…", "match": "tergantung", "meaning": "ça dépend…"}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'B1', 3, 'note', pg_temp.note(
    'id-bahasa-gaul', 'id', 'fr', 'expressions', 'B1', 'Bahasa gaul : l''indonésien des messages', 5,
    $j$[
      {"type": "p", "text": "Entre amis, surtout à Jakarta, la langue change. Tu liras ces mots partout dans les messages."},
      {"type": "examples", "rows": [
        {"text": "nggak / gak", "detail": "non, ne… pas (au lieu de tidak)"},
        {"text": "gue, lo", "detail": "moi, toi (Jakarta, très familier)"},
        {"text": "banget", "detail": "très, trop : lucu banget, trop drôle"},
        {"text": "lagi", "detail": "être en train de : lagi makan"},
        {"text": "gimana ?", "detail": "comment ? (au lieu de bagaimana)"}
      ]},
      {"type": "p", "text": "De petits mots donnent le ton : **dong** insiste gentiment (« Ayo dong ! », allez, viens !), **sih** adoucit une question ou une nuance, **kok** marque l'étonnement (« Kok bisa ? », comment ça se fait ?)."},
      {"type": "tip", "text": "Gue et lo peuvent sembler brusques hors de Jakarta. Avec aku et kamu, tu ne te trompes pas entre amis."}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'B1', 4, 'mission', null, pg_temp.mission(
    'id-cerita-perjalanan', 'id', 'fr', 'B1', 'Raconte un souvenir de voyage', 'Une galère, une belle surprise : raconte-la avec du suspense', 10,
    $j$[
      {"text": "Waktu itu…", "match": "waktu itu", "meaning": "cette fois-là…"},
      {"text": "Tiba-tiba…", "match": "tiba-tiba", "meaning": "tout à coup…"},
      {"text": "Untungnya…", "match": "untungnya", "meaning": "heureusement…"},
      {"text": "Pengalaman yang…", "match": "pengalaman", "meaning": "une expérience…"}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'B1', 5, 'note', pg_temp.note(
    'id-kalimat-pasif', 'id', 'fr', 'grammar', 'B1', 'Le passif, partout en indonésien', 6,
    $j$[
      {"type": "p", "text": "L'indonésien aime parler d'abord de la chose, puis de qui l'a faite. Avec **di-**, l'action est subie."},
      {"type": "examples", "rows": [
        {"text": "Buku ini ditulis oleh Pramoedya", "detail": "ce livre a été écrit par Pramoedya"},
        {"text": "Pintunya dikunci", "detail": "la porte est fermée à clé"},
        {"text": "Kuenya sudah dimakan", "detail": "le gâteau a déjà été mangé"}
      ]},
      {"type": "p", "text": "Quand c'est **moi** ou **toi** qui agis, pas de di- : la personne se met juste devant la racine."},
      {"type": "examples", "rows": [
        {"text": "Buku itu sudah saya baca", "detail": "ce livre, je l'ai déjà lu"},
        {"text": "Filmnya sudah kamu tonton ?", "detail": "le film, tu l'as déjà vu ?"}
      ]},
      {"type": "tip", "text": "Ne confonds pas di- (collé au verbe : dimakan) et di (séparé, « à, dans ») : di rumah, à la maison."}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'B1', 6, 'call_test');
---------------------------------------------------------------------------
-- Belajar bahasa Prancis (catatan dalam bahasa Indonesia)
---------------------------------------------------------------------------
select pg_temp.move_test('fr', 'id', 'A1', 7);
select pg_temp.step('fr', 'id', 'A1', 4, 'note', pg_temp.note(
    'fr-nombres-prix', 'fr', 'id', 'vocabulary', 'A1', 'Angka dan harga dalam bahasa Prancis', 4,
    $j$[
      {"type": "p", "text": "Sampai 69, angka Prancis cukup teratur. Setelah itu, siap-siap berhitung: 70 adalah **60 + 10**, dan 80 adalah **4 × 20**."},
      {"type": "examples", "rows": [
        {"text": "un, deux, trois, quatre, cinq", "detail": "1, 2, 3, 4, 5"},
        {"text": "six, sept, huit, neuf, dix", "detail": "6, 7, 8, 9, 10"},
        {"text": "soixante-dix", "detail": "70 (60 + 10)"},
        {"text": "quatre-vingts", "detail": "80 (4 × 20)"},
        {"text": "quatre-vingt-dix", "detail": "90 (4 × 20 + 10)"}
      ]},
      {"type": "examples", "rows": [
        {"text": "Ça coûte combien ?", "detail": "berapa harganya?"},
        {"text": "Douze euros cinquante", "detail": "12,50 euro"}
      ]},
      {"type": "tip", "text": "Di Belgia dan Swiss, orang bilang septante (70) dan nonante (90). Lebih mudah, kan?"}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A1', 5, 'mission', null, pg_temp.mission(
    'fr-commander', 'fr', 'id', 'A1', 'Pesan makanan di kafe', 'Bermain peran: partnermu jadi pelayan, kamu jadi tamu', 10,
    $j$[
      {"text": "Je voudrais…", "match": "je voudrais", "meaning": "saya mau… (sopan)"},
      {"text": "S'il vous plaît", "match": "s'il vous pla", "meaning": "tolong"},
      {"text": "L'addition", "match": "l'addition", "meaning": "tagihannya"},
      {"text": "C'était très bon", "match": "très bon", "meaning": "enak sekali"}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A1', 6, 'note', pg_temp.note(
    'fr-prononciation', 'fr', 'id', 'pronunciation', 'A1', 'Huruf yang tidak dibaca', 4,
    $j$[
      {"type": "p", "text": "Dalam bahasa Prancis, konsonan di akhir kata biasanya **tidak dibaca**: petit, grand, Paris. Begitu juga **e** di akhir kata."},
      {"type": "examples", "rows": [
        {"text": "Paris", "detail": "dibaca « pari »"},
        {"text": "tu", "detail": "u: bibir seperti « u », lidah seperti « i »"},
        {"text": "tout", "detail": "ou dibaca « u » seperti dalam « buku »"},
        {"text": "bon, pain, vent", "detail": "vokal sengau: udara lewat hidung, n tidak dibaca"}
      ]},
      {"type": "p", "text": "Kalau kata berikutnya diawali vokal, huruf yang bisu bisa muncul lagi: **les amis** dibaca « lé-zami ». Ini disebut **liaison**."},
      {"type": "tip", "text": "Minta partnermu mengirim pesan suara « tu » dan « tout », lalu coba tirukan."}
    ]$j$::jsonb));
select pg_temp.move_test('fr', 'id', 'A2', 8);
select pg_temp.step('fr', 'id', 'A2', 6, 'note', pg_temp.note(
    'fr-futur-proche', 'fr', 'id', 'grammar', 'A2', 'Je vais… : membicarakan rencana', 4,
    $j$[
      {"type": "p", "text": "Cara termudah untuk membicarakan rencana: **aller** + kata kerja bentuk dasar. Mirip dengan « akan » atau « mau »."},
      {"type": "examples", "rows": [
        {"text": "Je vais cuisiner", "detail": "saya akan masak"},
        {"text": "Tu vas adorer", "detail": "kamu pasti suka"},
        {"text": "On va partir demain", "detail": "kita akan berangkat besok"},
        {"text": "Je ne vais pas dormir", "detail": "saya tidak akan tidur"}
      ]},
      {"type": "p", "text": "Untuk kalimat negatif, **ne… pas** mengapit **aller**, bukan kata kerja kedua."},
      {"type": "tip", "text": "Untuk hal yang baru saja terjadi, pakai venir de: « Je viens de manger », saya baru saja makan."}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A2', 7, 'mission', null, pg_temp.mission(
    'fr-organiser', 'fr', 'id', 'A2', 'Buat rencana bersama', 'Telepon, nonton film di rumah masing-masing, masak bersama: putuskan apa dan kapan', 10,
    $j$[
      {"text": "Tu es libre… ?", "match": "libre", "meaning": "kamu ada waktu…?"},
      {"text": "On pourrait…", "match": "on pourrait", "meaning": "bagaimana kalau kita…"},
      {"text": "À quelle heure ?", "match": "quelle heure", "meaning": "jam berapa?"},
      {"text": "Ça marche !", "match": "ça marche", "meaning": "oke, setuju!"}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'B1', 1, 'note', pg_temp.note(
    'fr-qui-que-ou', 'fr', 'id', 'grammar', 'B1', 'Qui, que, où : satu « yang », tiga kata', 5,
    $j$[
      {"type": "p", "text": "Bahasa Indonesia cukup dengan **yang**. Bahasa Prancis memilih menurut perannya dalam kalimat."},
      {"type": "examples", "rows": [
        {"text": "l'ami qui parle", "detail": "teman yang berbicara (qui = subjek)"},
        {"text": "le film que j'aime", "detail": "film yang saya suka (que = objek)"},
        {"text": "la ville où j'habite", "detail": "kota tempat saya tinggal"},
        {"text": "le jour où on s'est rencontrés", "detail": "hari ketika kita bertemu"}
      ]},
      {"type": "p", "text": "Cara cepat: setelah **qui** langsung ada kata kerja; setelah **que** ada subjek baru (je, tu, on…)."},
      {"type": "tip", "text": "Que menjadi qu' di depan vokal: le livre qu'il lit. Qui tidak pernah berubah."}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'B1', 2, 'mission', null, pg_temp.mission(
    'fr-donner-son-avis', 'fr', 'id', 'B1', 'Sampaikan pendapatmu', 'Pilih topik ringan (kota atau desa, kopi atau teh…) lalu bandingkan pendapat kalian', 10,
    $j$[
      {"text": "À mon avis…", "match": "à mon avis", "meaning": "menurut saya…"},
      {"text": "Je suis d'accord", "match": "je suis d'accord", "meaning": "saya setuju"},
      {"text": "Je ne suis pas d'accord", "match": "pas d'accord", "meaning": "saya tidak setuju"},
      {"text": "Ça dépend…", "match": "ça dépend", "meaning": "tergantung…"}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'B1', 3, 'note', pg_temp.note(
    'fr-francais-parle', 'fr', 'id', 'expressions', 'B1', 'Bahasa Prancis di chat dan obrolan', 5,
    $j$[
      {"type": "p", "text": "Dalam percakapan santai, **ne** hampir selalu hilang, dan banyak kata dipendekkan."},
      {"type": "examples", "rows": [
        {"text": "Je sais pas / chais pas", "detail": "saya tidak tahu (= je ne sais pas)"},
        {"text": "ouais", "detail": "iya (santai)"},
        {"text": "du coup", "detail": "jadi, karena itu"},
        {"text": "en fait", "detail": "sebenarnya"},
        {"text": "un truc", "detail": "sesuatu, barang"},
        {"text": "mdr", "detail": "wkwk (mort de rire)"}
      ]},
      {"type": "p", "text": "**On** menggantikan **nous** hampir di mana-mana: « On y va ? », kita berangkat?"},
      {"type": "tip", "text": "Pakai gaya ini dengan teman. Di email kerja, tulis lengkap: je ne sais pas."}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'B1', 4, 'mission', null, pg_temp.mission(
    'fr-souvenir-voyage', 'fr', 'id', 'B1', 'Ceritakan kenangan perjalanan', 'Kejadian lucu atau kejutan indah: ceritakan dengan sedikit ketegangan', 10,
    $j$[
      {"text": "Je me souviens…", "match": "je me souviens", "meaning": "saya ingat…"},
      {"text": "Ce jour-là…", "match": "ce jour-là", "meaning": "hari itu…"},
      {"text": "Tout à coup…", "match": "tout à coup", "meaning": "tiba-tiba…"},
      {"text": "Heureusement…", "match": "heureusement", "meaning": "untungnya…"}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'B1', 5, 'note', pg_temp.note(
    'fr-conditionnel', 'fr', 'id', 'grammar', 'B1', 'Conditionnel : sopan dan berandai-andai', 6,
    $j$[
      {"type": "p", "text": "**Conditionnel** membuat permintaan terdengar halus. Beberapa bentuknya layak dihafal."},
      {"type": "examples", "rows": [
        {"text": "Je voudrais un café", "detail": "saya mau kopi (sopan)"},
        {"text": "Tu pourrais m'aider ?", "detail": "bisa bantu saya?"},
        {"text": "J'aimerais venir", "detail": "saya ingin datang"}
      ]},
      {"type": "p", "text": "Untuk berandai-andai: **si** + imparfait, lalu conditionnel."},
      {"type": "examples", "rows": [
        {"text": "Si j'avais le temps, je voyagerais", "detail": "kalau punya waktu, saya akan jalan-jalan"},
        {"text": "Si tu venais, on irait à la mer", "detail": "kalau kamu datang, kita akan ke laut"}
      ]},
      {"type": "tip", "text": "Orang Prancis suka mengingatkan: « les si n'aiment pas les -rais ». Setelah si, jangan pakai conditionnel."}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'B1', 6, 'call_test');
