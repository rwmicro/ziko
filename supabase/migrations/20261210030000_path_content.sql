-- Premier contenu des parcours : A1 et A2, dans les deux sens de l'app.
--   language = 'id', written_in = 'fr' : des francophones qui apprennent l'indonésien ;
--   language = 'fr', written_in = 'id' : des Indonésiens qui apprennent le français.
-- Notes de l'équipe Ziko (author_label), à faire relire par des natifs ; elles pourront ensuite
-- être améliorées dans l'app. Rejouer cette migration met le contenu à jour sans rien dupliquer.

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

---------------------------------------------------------------------------
-- Apprendre l'indonésien (notes en français)
---------------------------------------------------------------------------
select pg_temp.step('id', 'fr', 'A1', 1, 'note', pg_temp.note(
    'id-apa-kabar', 'id', 'fr', 'expressions', 'A1', 'Apa kabar ? Saluer en indonésien', 3,
    $j$[
      {"type":"p","text":"En Indonésie, on salue souvent selon le moment de la journée. **Selamat** veut dire « heureux, bon » : on le fait suivre du moment."},
      {"type":"examples","rows":[
        {"text":"Selamat pagi","detail":"bonjour (jusqu'à 11 h)"},
        {"text":"Selamat siang","detail":"bonjour (11 h – 15 h)"},
        {"text":"Selamat sore","detail":"bon après-midi (15 h – 18 h)"},
        {"text":"Selamat malam","detail":"bonsoir"}
      ]},
      {"type":"p","text":"Entre amis, **Halo !** ou **Hai !** suffisent. Pour demander des nouvelles : **Apa kabar ?** On répond **Baik, terima kasih**, « bien, merci »."},
      {"type":"tip","text":"Dans le doute, Selamat pagi le matin ne se trompe jamais. Et on sourit : ça compte autant que les mots."}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A1', 2, 'mission', null, pg_temp.mission(
    'id-perkenalan', 'id', 'fr', 'A1', 'Présente-toi',
    'Dans une vraie conversation, à l''écrit ou en appel', 10,
    $j$[
      {"text":"Nama saya…","match":"nama saya","meaning":"je m'appelle…"},
      {"text":"Saya dari…","match":"saya dari","meaning":"je viens de…"},
      {"text":"Senang kenalan","match":"senang kenalan","meaning":"enchanté·e"},
      {"text":"Sampai jumpa","match":"sampai jumpa","meaning":"à bientôt"}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A1', 3, 'note', pg_temp.note(
    'id-tanpa-konjugasi', 'id', 'fr', 'grammar', 'A1', 'Pas de conjugaison, vraiment ?', 4,
    $j$[
      {"type":"p","text":"Bonne nouvelle : en indonésien, le verbe **ne change pas**. Ni selon la personne, ni selon le temps."},
      {"type":"examples","rows":[
        {"text":"Saya makan","detail":"je mange"},
        {"text":"Dia makan","detail":"il ou elle mange"},
        {"text":"Kami makan","detail":"nous mangeons (sans toi)"},
        {"text":"Kita makan","detail":"nous mangeons (avec toi)"}
      ]},
      {"type":"p","text":"Attention à **kami** et **kita** : les deux veulent dire « nous », mais **kita** inclut la personne à qui l'on parle."},
      {"type":"tip","text":"Invite ton partenaire avec kita : « Kita ngobrol besok ? », on se parle demain ?"}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A1', 4, 'call_test');

select pg_temp.step('id', 'fr', 'A2', 1, 'note', pg_temp.note(
    'id-sudah-belum', 'id', 'fr', 'grammar', 'A2', 'Sudah, belum, sedang : le temps sans conjugaison', 4,
    $j$[
      {"type":"p","text":"Puisque le verbe ne change pas, ce sont de petits mots qui placent l'action dans le temps."},
      {"type":"examples","rows":[
        {"text":"Saya sudah makan","detail":"j'ai déjà mangé"},
        {"text":"Saya belum makan","detail":"je n'ai pas encore mangé"},
        {"text":"Saya sedang makan","detail":"je suis en train de manger"},
        {"text":"Saya akan makan","detail":"je vais manger"}
      ]},
      {"type":"p","text":"**Sudah makan ?** (« tu as déjà mangé ? ») est aussi une façon très courante de demander des nouvelles."},
      {"type":"tip","text":"Réponds « Belum ! » avec un sourire : tu viens peut-être de gagner une invitation à dîner."}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A2', 2, 'mission', null, pg_temp.mission(
    'id-keluarga', 'id', 'fr', 'A2', 'Présente ta famille',
    'Parle de tes proches à ton partenaire, à l''écrit ou en appel', 10,
    $j$[
      {"text":"Saya punya…","match":"saya punya","meaning":"j'ai…"},
      {"text":"kakak","match":"kakak","meaning":"grand frère ou grande sœur"},
      {"text":"adik","match":"adik","meaning":"petit frère ou petite sœur"},
      {"text":"orang tua saya","match":"orang tua","meaning":"mes parents"}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A2', 3, 'note', pg_temp.note(
    'id-kamu-anda', 'id', 'fr', 'culture', 'A2', 'Kamu, Anda ou Bapak : qui tutoyer ?', 6,
    $j$[
      {"type":"p","text":"En Indonésie, on évite souvent de dire « tu ». Avec quelqu'un de plus âgé ou qu'on respecte, on l'appelle **Bapak** (Pak) ou **Ibu** (Bu), comme on dirait « Monsieur » ou « Madame »."},
      {"type":"examples","rows":[
        {"text":"Kamu mau ke mana ?","detail":"amis, même âge"},
        {"text":"Anda mau ke mana ?","detail":"poli, un peu formel"},
        {"text":"Bapak mau ke mana ?","detail":"un homme plus âgé"},
        {"text":"Kak, mau ke mana ?","detail":"quelqu'un d'un peu plus âgé"}
      ]},
      {"type":"tip","text":"Dans le doute, commence par Kak : c'est chaleureux et respectueux. Kamu peut sembler familier au début."}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A2', 4, 'mission', null, pg_temp.mission(
    'id-akhir-pekan', 'id', 'fr', 'A2', 'Raconte ton week-end',
    'Dans une vraie conversation, à l''écrit ou en appel', 10,
    $j$[
      {"text":"Hari Sabtu saya…","match":"hari sabtu","meaning":"samedi, je…"},
      {"text":"Seru banget !","match":"seru banget","meaning":"c'était génial !"},
      {"text":"Kemarin hujan","match":"hujan","meaning":"hier il pleuvait"},
      {"text":"Akhirnya…","match":"akhirnya","meaning":"finalement…"}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A2', 5, 'note', pg_temp.note(
    'id-kemarin-tadi', 'id', 'fr', 'grammar', 'A2', 'Le passé d''un coup d''œil : kemarin, tadi, dulu', 4,
    $j$[
      {"type":"p","text":"Pour parler du passé, il suffit souvent d'un mot de temps au début ou à la fin de la phrase."},
      {"type":"examples","rows":[
        {"text":"tadi pagi","detail":"ce matin (c'est passé)"},
        {"text":"kemarin","detail":"hier"},
        {"text":"minggu lalu","detail":"la semaine dernière"},
        {"text":"dulu","detail":"autrefois, avant"}
      ]},
      {"type":"tip","text":"Tadi est très pratique : « Tadi saya ke pasar », tout à l'heure je suis allé au marché."}
    ]$j$::jsonb));
select pg_temp.step('id', 'fr', 'A2', 6, 'call_test');

---------------------------------------------------------------------------
-- Belajar bahasa Prancis (catatan dalam bahasa Indonesia)
---------------------------------------------------------------------------
select pg_temp.step('fr', 'id', 'A1', 1, 'note', pg_temp.note(
    'fr-bonjour-salut', 'fr', 'id', 'expressions', 'A1', 'Bonjour, salut, coucou : menyapa dalam bahasa Prancis', 3,
    $j$[
      {"type":"p","text":"**Bonjour** dipakai sepanjang hari, ke siapa saja. Malam hari, ganti dengan **bonsoir**."},
      {"type":"examples","rows":[
        {"text":"Bonjour !","detail":"halo, selamat pagi/siang"},
        {"text":"Salut !","detail":"hai (teman)"},
        {"text":"Coucou !","detail":"hai (akrab sekali)"},
        {"text":"Bonsoir !","detail":"selamat malam"}
      ]},
      {"type":"p","text":"Di toko atau bus, orang Prancis selalu bilang **bonjour** dulu sebelum bicara. Tanpa itu, kamu bisa terdengar kurang sopan."},
      {"type":"tip","text":"Ingat aturan emasnya: bonjour dulu, baru pertanyaanmu."}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A1', 2, 'mission', null, pg_temp.mission(
    'fr-se-presenter', 'fr', 'id', 'A1', 'Perkenalkan dirimu',
    'Dalam percakapan nyata, lewat tulisan atau telepon', 10,
    $j$[
      {"text":"Je m'appelle…","match":"je m'appelle","meaning":"nama saya…"},
      {"text":"Je viens de…","match":"je viens de","meaning":"saya dari…"},
      {"text":"Enchanté·e","match":"enchant","meaning":"senang berkenalan"},
      {"text":"À bientôt","match":"à bientôt","meaning":"sampai jumpa"}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A1', 3, 'note', pg_temp.note(
    'fr-tu-vous', 'fr', 'id', 'culture', 'A1', 'Tu atau vous : kapan pakai yang mana ?', 5,
    $j$[
      {"type":"p","text":"**Tu** untuk teman, keluarga, dan anak muda seumuran. **Vous** untuk orang yang belum dikenal, orang lebih tua, atau situasi resmi. **Vous** juga berarti « kalian »."},
      {"type":"examples","rows":[
        {"text":"Tu vas bien ?","detail":"teman, keluarga"},
        {"text":"Vous allez bien ?","detail":"sopan, belum kenal"},
        {"text":"On se tutoie ?","detail":"boleh pakai tu ?"}
      ]},
      {"type":"tip","text":"Kalau ragu, mulai dengan vous. Orang Prancis akan bilang « on peut se tutoyer » kalau sudah nyaman."}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A1', 4, 'call_test');

select pg_temp.step('fr', 'id', 'A2', 1, 'note', pg_temp.note(
    'fr-passe-compose', 'fr', 'id', 'grammar', 'A2', 'Passé composé : avoir atau être ?', 5,
    $j$[
      {"type":"p","text":"Passé composé dipakai untuk kejadian yang sudah selesai. Bentuknya: **avoir** atau **être** + participe passé."},
      {"type":"examples","rows":[
        {"text":"J'ai mangé","detail":"saya sudah makan (avoir)"},
        {"text":"Je suis allé·e","detail":"saya pergi (être)"},
        {"text":"Elle est venue","detail":"dia datang (être)"},
        {"text":"Nous avons parlé","detail":"kami berbicara (avoir)"}
      ]},
      {"type":"p","text":"Kebanyakan kata kerja memakai **avoir**. Kata kerja gerak seperti **aller, venir, partir, arriver** memakai **être**."},
      {"type":"tip","text":"Dengan être, participe-nya ikut jenis kelamin: il est allé, elle est allée."}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A2', 2, 'mission', null, pg_temp.mission(
    'fr-famille', 'fr', 'id', 'A2', 'Ceritakan keluargamu',
    'Bicarakan keluargamu dengan partnermu, lewat tulisan atau telepon', 10,
    $j$[
      {"text":"J'ai un frère / une sœur","match":"j'ai un","meaning":"saya punya saudara"},
      {"text":"mes parents","match":"mes parents","meaning":"orang tua saya"},
      {"text":"Nous sommes…","match":"nous sommes","meaning":"kami ada…"},
      {"text":"Il / Elle habite à…","match":"habite","meaning":"dia tinggal di…"}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A2', 3, 'note', pg_temp.note(
    'fr-avoir-la-flemme', 'fr', 'id', 'expressions', 'A2', '« Avoir la flemme » : ungkapan sehari-hari', 3,
    $j$[
      {"type":"p","text":"**Avoir la flemme** artinya malas, tidak ada semangat untuk melakukan sesuatu. Biasa dipakai di antara teman dan rekan kerja."},
      {"type":"examples","rows":[
        {"text":"J'ai la flemme de cuisiner","detail":"aku malas masak"},
        {"text":"Quelle flemme…","detail":"duh, malas banget…"},
        {"text":"Flemme !","detail":"(singkat) malas !"}
      ]},
      {"type":"tip","text":"Santai tapi tidak kasar: aman diucapkan di kantor, tapi jangan di wawancara kerja."}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A2', 4, 'mission', null, pg_temp.mission(
    'fr-week-end', 'fr', 'id', 'A2', 'Ceritakan akhir pekanmu',
    'Dalam percakapan nyata, lewat tulisan atau telepon', 10,
    $j$[
      {"text":"Samedi, je suis allé·e…","match":"samedi","meaning":"hari Sabtu saya pergi…"},
      {"text":"C'était génial !","match":"c'était génial","meaning":"seru banget !"},
      {"text":"Il pleuvait","match":"il pleuvait","meaning":"hujan"},
      {"text":"Finalement…","match":"finalement","meaning":"akhirnya…"}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A2', 5, 'note', pg_temp.note(
    'fr-imparfait', 'fr', 'id', 'grammar', 'A2', 'Imparfait atau passé composé ?', 5,
    $j$[
      {"type":"p","text":"**Imparfait** menggambarkan suasana atau kebiasaan di masa lalu. **Passé composé** menceritakan kejadian yang terjadi sekali."},
      {"type":"examples","rows":[
        {"text":"Il pleuvait…","detail":"suasana: sedang hujan"},
        {"text":"…quand je suis sorti·e","detail":"kejadian: saya keluar"},
        {"text":"Avant, j'habitais à Bandung","detail":"kebiasaan dulu"}
      ]},
      {"type":"tip","text":"Bayangkan film: imparfait adalah latar belakangnya, passé composé adalah aksinya."}
    ]$j$::jsonb));
select pg_temp.step('fr', 'id', 'A2', 6, 'call_test');
