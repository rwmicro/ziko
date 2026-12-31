// Les textes des notifications en anglais, espagnol, portugais du Brésil et japonais.
// Le français et l'indonésien sont dans copy.ts, avec le choix des variantes et leurs conditions.
// Premier jet : à faire relire par des personnes dont c'est la langue maternelle.
import type { Candidate, Template } from "./copy.ts";
import type { Lang } from "./langs.ts";

type Text = Pick<Template, "title" | "body">;

/** Tout ce qu'une langue doit savoir dire. */
export interface Words {
  locale: string;
  duration: (months: number) => string;
  today: string;
  tomorrow: string;
  someone: string;
  /** « Demain à 18:00 » : le jour commence déjà par une majuscule. */
  dayAt: (day: string, time: string) => string;
  noTime: string;
  request: (who: string) => string;
  correction: (who: string) => string;
  call: (who: string) => string;
  callAccepted: (who: string) => string;
  callSoon: (who: string, minutes: number) => string;
  callSoonBody: (mine: string, theirs: string, city: string) => string;
  milestone: (days: number, who: string) => string;
  milestoneBody: (days: number, who: string) => string;
  salonLive: (host: string) => string;
  salonLiveBody: (title: string) => string;
  salonSoon: (title: string) => string;
  salonSoonBody: (host: string, time: string | null) => string;
  reaction: (who: string, emoji: string) => string;
  sanctions: Record<string, string>;
  sanctionOther: string;
  sanctionBody: string;
  sanctionLifted: string;
  sanctionLiftedBody: string;
  supportReply: string;
  supportReplyBody: string;
  templates: Record<string, Text>;
}

const count = (n: number, one: string, many: string) => `${n} ${n === 1 ? one : many}`;
const named = (c: Candidate) => c.partner_name != null;

const pEn = (c: Candidate) => c.partner_name ?? "your partner";
const PEn = (c: Candidate) => c.partner_name ?? "Your partner";
const daysEn = (c: Candidate) => count(c.streak ?? 0, "day", "days");
const cardsEn = (c: Candidate) => count(c.cards ?? 0, "card", "cards");
const durationEn = (m: number) => m < 12 ? count(m, "month", "months") : count(Math.floor(m / 12), "year", "years");

const english: Words = {
  locale: "en-GB",
  duration: durationEn,
  today: "today",
  tomorrow: "tomorrow",
  someone: "Someone",
  dayAt: (day, time) => `${day} at ${time}`,
  noTime: "Open the chat to see the time.",
  request: (who) => `${who} wants to chat with you`,
  correction: (who) => `${who} corrected your message`,
  call: (who) => `${who} suggests a call`,
  callAccepted: (who) => `${who} accepted your call`,
  callSoon: (who, min) => `Call with ${who} in ${min} min`,
  callSoonBody: (mine, theirs, city) => `${mine} for you · ${theirs} in ${city}`,
  milestone: (n, who) => `${n} days with ${who}!`,
  milestoneBody: (n, who) => {
    switch (n) {
      case 7: return `One week together, your best streak. Send ${who} a well done.`;
      case 30: return `A whole month without missing a day. Send ${who} a well done, it's their win too.`;
      case 100: return "One hundred days! Few pairs last this long. Well done to you both.";
      default: return `A year of chats with ${who}. Well done to you both.`;
    }
  },
  salonLive: (host) => `${host} is opening a room`,
  salonLiveBody: (title) => `“${title}” · live now, come and listen`,
  salonSoon: (title) => `Room in 10 min: ${title}`,
  salonSoonBody: (host, time) => time ? `With ${host}, at ${time} your time` : `With ${host}, at the planned time`,
  reaction: (who, emoji) => `${who} reacted ${emoji} to your message`,
  sanctions: {
    warning: "A warning from the Ziko team",
    hide: "Something you posted was hidden",
    suspension: "Your account is suspended",
    ban: "Your account is closed",
  },
  sanctionOther: "A decision about your account",
  sanctionBody: "Open the app to read why, and to appeal if you disagree.",
  sanctionLifted: "A decision was reversed",
  sanctionLiftedBody: "The restriction on your account is lifted. Thanks for your patience.",
  supportReply: "The Ziko team replied to you",
  supportReplyBody: "Open the app to read the reply.",
  templates: {
    streak_countdown: {
      title: (c) => `${count(c.minutes_left ?? 0, "minute", "minutes")} left to save your streak`,
      body: (c) => `${PEn(c)} wrote today. Now it's your turn.`,
    },
    streak_flame: {
      title: (c) => `🔥 ${daysEn(c)} with ${pEn(c)}`,
      body: (c) => `${PEn(c)} has already written today. One short message keeps the flame alive.`,
    },
    streak_watching: {
      title: () => "Ziko isn't saying anything…",
      body: (c) => `Ziko is just looking at your streak with ${pEn(c)}: ${daysEn(c)}. 👀`,
    },
    anniversary_cake: {
      title: (c) => `${PEn(c)}: ${durationEn(c.months ?? 1)} of friendship`,
      body: (c) => `${durationEn(c.months ?? 1)} ago, you said your first “halo” to each other. 🎂`,
    },
    anniversary_progress: {
      title: (c) => `Already ${durationEn(c.months ?? 1)} with ${pEn(c)}!`,
      body: () => "How about telling each other what you've learned since the start?",
    },
    review_waiting: {
      title: (c) => `${cardsEn(c)} waiting for you`,
      body: () => "A few minutes of review, and these words stay with you.",
    },
    review_remember: {
      title: () => "Do you still remember?",
      body: (c) => `Ready to review in your Notebook: ${cardsEn(c)}.`,
    },
    review_moment: {
      title: () => "It's a good time to review",
      body: (c) => `${cardsEn(c)} to review, just before you forget.`,
    },
    d1_warm_seat: {
      title: () => "Ziko kept your seat warm",
      body: (c) =>
        !named(c)
          ? "Your future partners are waiting for you."
          : c.online_partners > 0
          ? `${pEn(c)} is online. How about a little “halo”?`
          : `A quick message to ${pEn(c)}?`,
    },
    d1_waiting: {
      title: (c) => `${PEn(c)} wrote to you`,
      body: () => "Their message is waiting for your reply. Two minutes is enough.",
    },
    d1_question: {
      title: () => "Question of the day",
      body: (c) => `What dish reminds you of your childhood? Ask ${pEn(c)}, then answer in their language.`,
    },
    d2_waiting: {
      title: (c) => `${PEn(c)} is waiting for your reply`,
      body: () => "Their last message is still there. One sentence is enough to pick up again.",
    },
    d2_no_pressure: {
      title: () => "It's been two days",
      body: (c) => named(c) ? `No pressure. ${pEn(c)} and Ziko are here whenever you like.` : "No pressure. Ziko is here whenever you like.",
    },
    d3_melted: {
      title: () => "Your streak has melted 🫠",
      body: () => "No big deal. One chat and you're off again, Ziko has kept count.",
    },
    d3_sulking: {
      title: () => "Ziko is sulking a little 💧",
      body: (c) => named(c) ? `Three days without news. One message to ${pEn(c)} and all is forgiven.` : "Three days without news. It's fine, come back whenever you like.",
    },
    d7_week: {
      title: () => "A week already",
      body: () => "Your partners are still chatting. Two minutes is enough to catch up.",
    },
    d7_voice: {
      title: () => "Ziko has an idea",
      body: (c) => `Send ${pEn(c)} a 10-second voice message. It's the easiest way to start again.`,
    },
    d14_goodbye: {
      title: () => "We're stopping the reminders",
      body: () => "They don't seem to help. Ziko won't write to you again, but will be here when you come back. 💛",
    },
  },
};

const pEs = (c: Candidate) => c.partner_name ?? "tu compañero";
const PEs = (c: Candidate) => c.partner_name ?? "Tu compañero";
const daysEs = (c: Candidate) => count(c.streak ?? 0, "día", "días");
const cardsEs = (c: Candidate) => count(c.cards ?? 0, "tarjeta", "tarjetas");
const durationEs = (m: number) => m < 12 ? count(m, "mes", "meses") : count(Math.floor(m / 12), "año", "años");

const spanish: Words = {
  locale: "es-ES",
  duration: durationEs,
  today: "hoy",
  tomorrow: "mañana",
  someone: "Alguien",
  dayAt: (day, time) => `${day}, ${time}`,
  noTime: "Abre el chat para ver la hora.",
  request: (who) => `${who} quiere hablar contigo`,
  correction: (who) => `${who} corrigió tu mensaje`,
  call: (who) => `${who} te propone una llamada`,
  callAccepted: (who) => `${who} aceptó tu llamada`,
  callSoon: (who, min) => `Llamada con ${who} en ${min} min`,
  callSoonBody: (mine, theirs, city) => `${mine} para ti · ${theirs} en ${city}`,
  milestone: (n, who) => `¡${n} días con ${who}!`,
  milestoneBody: (n, who) => {
    switch (n) {
      case 7: return `Una semana juntos, su mejor racha. Envía un bravo a ${who}.`;
      case 30: return `Un mes sin fallar ni un día. Envía un bravo a ${who}, este logro también es suyo.`;
      case 100: return "¡Cien días! Pocas parejas de idiomas aguantan tanto. Bravo a los dos.";
      default: return `Un año de conversaciones con ${who}. Bravo a los dos.`;
    }
  },
  salonLive: (host) => `${host} abre una sala`,
  salonLiveBody: (title) => `«${title}» · en directo, ven a escuchar`,
  salonSoon: (title) => `Sala en 10 min: ${title}`,
  salonSoonBody: (host, time) => time ? `Con ${host}, tu hora: ${time}` : `Con ${host}, a la hora prevista`,
  reaction: (who, emoji) => `${who} reaccionó ${emoji} a tu mensaje`,
  sanctions: {
    warning: "Un aviso del equipo de Ziko",
    hide: "Se ocultó algo que publicaste",
    suspension: "Tu cuenta está suspendida",
    ban: "Tu cuenta está cerrada",
  },
  sanctionOther: "Una decisión sobre tu cuenta",
  sanctionBody: "Abre la app para leer el motivo y reclamar si no estás de acuerdo.",
  sanctionLifted: "Se anuló una decisión",
  sanctionLiftedBody: "La sanción de tu cuenta se ha levantado. Gracias por tu paciencia.",
  supportReply: "El equipo de Ziko te respondió",
  supportReplyBody: "Abre la app para leer la respuesta.",
  templates: {
    streak_countdown: {
      title: (c) => `${count(c.minutes_left ?? 0, "minuto", "minutos")} para salvar la racha`,
      body: (c) => `${PEs(c)} escribió hoy. Solo faltas tú.`,
    },
    streak_flame: {
      title: (c) => `🔥 ${daysEs(c)} con ${pEs(c)}`,
      body: (c) => `${PEs(c)} ya cumplió hoy. Un mensajito y la llama sigue viva.`,
    },
    streak_watching: {
      title: () => "Ziko no dice nada…",
      body: (c) => `Ziko solo mira tu racha con ${pEs(c)}: ${daysEs(c)}. 👀`,
    },
    anniversary_cake: {
      title: (c) => `${PEs(c)}: ${durationEs(c.months ?? 1)} de amistad`,
      body: (c) => `Hace ${durationEs(c.months ?? 1)} se dijeron su primer «halo». 🎂`,
    },
    anniversary_progress: {
      title: (c) => `¡Ya ${durationEs(c.months ?? 1)} con ${pEs(c)}!`,
      body: () => "¿Y si se cuentan lo que ha aprendido cada uno desde el principio?",
    },
    review_waiting: {
      title: (c) => `Te esperan ${cardsEs(c)}`,
      body: () => "Unos minutos de repaso y estas palabras se quedan contigo.",
    },
    review_remember: {
      title: () => "¿Todavía te acuerdas?",
      body: (c) => `Para repasar en tu Cuaderno: ${cardsEs(c)}.`,
    },
    review_moment: {
      title: () => "Es buen momento para repasar",
      body: (c) => `${cardsEs(c)} para repasar, justo antes de olvidar.`,
    },
    d1_warm_seat: {
      title: () => "Ziko te guardó un sitio",
      body: (c) =>
        !named(c)
          ? "Tus futuros compañeros te esperan."
          : c.online_partners > 0
          ? `${pEs(c)} está en línea. ¿Un pequeño «halo»?`
          : `¿Un mensajito a ${pEs(c)}?`,
    },
    d1_waiting: {
      title: (c) => `${PEs(c)} te escribió`,
      body: () => "Su mensaje espera tu respuesta. Con dos minutos basta.",
    },
    d1_question: {
      title: () => "Pregunta del día",
      body: (c) => `¿Qué plato te recuerda a tu infancia? Pregúntale a ${pEs(c)} y responde en su idioma.`,
    },
    d2_waiting: {
      title: (c) => `${PEs(c)} espera tu respuesta`,
      body: () => "Su último mensaje sigue ahí. Una frase basta para retomar.",
    },
    d2_no_pressure: {
      title: () => "Ya van dos días",
      body: (c) => named(c) ? `Sin presión. ${pEs(c)} y Ziko están aquí cuando quieras.` : "Sin presión. Ziko está aquí cuando quieras.",
    },
    d3_melted: {
      title: () => "Tu racha se derritió 🫠",
      body: () => "No pasa nada. Una conversación y vuelve a empezar, Ziko guardó la cuenta.",
    },
    d3_sulking: {
      title: () => "Ziko está un poco enfurruñado 💧",
      body: (c) => named(c) ? `Tres días sin noticias. Un mensaje a ${pEs(c)} y todo olvidado.` : "Tres días sin noticias. No pasa nada, vuelve cuando quieras.",
    },
    d7_week: {
      title: () => "Ya pasó una semana",
      body: () => "Tus compañeros siguen hablando. Con dos minutos retomas el hilo.",
    },
    d7_voice: {
      title: () => "Ziko tiene una idea",
      body: (c) => `Envía un audio de 10 segundos a ${pEs(c)}. Es la forma más fácil de retomar.`,
    },
    d14_goodbye: {
      title: () => "Dejamos los recordatorios",
      body: () => "Parece que no ayudan. Ziko no te escribirá más, pero estará aquí cuando vuelvas. 💛",
    },
  },
};

const pPt = (c: Candidate) => c.partner_name ?? "seu parceiro";
const PPt = (c: Candidate) => c.partner_name ?? "Seu parceiro";
const daysPt = (c: Candidate) => count(c.streak ?? 0, "dia", "dias");
const cardsPt = (c: Candidate) => count(c.cards ?? 0, "cartão", "cartões");
const durationPt = (m: number) => m < 12 ? count(m, "mês", "meses") : count(Math.floor(m / 12), "ano", "anos");

const portuguese: Words = {
  locale: "pt-BR",
  duration: durationPt,
  today: "hoje",
  tomorrow: "amanhã",
  someone: "Alguém",
  dayAt: (day, time) => `${day}, ${time}`,
  noTime: "Abra a conversa para ver o horário.",
  request: (who) => `${who} quer conversar com você`,
  correction: (who) => `${who} corrigiu sua mensagem`,
  call: (who) => `${who} propõe uma chamada`,
  callAccepted: (who) => `${who} aceitou sua chamada`,
  callSoon: (who, min) => `Chamada com ${who} em ${min} min`,
  callSoonBody: (mine, theirs, city) => `${mine} para você · ${theirs} em ${city}`,
  milestone: (n, who) => `${n} dias com ${who}!`,
  milestoneBody: (n, who) => {
    switch (n) {
      case 7: return `Uma semana em dupla, a melhor sequência de vocês. Mande parabéns para ${who}.`;
      case 30: return `Um mês sem falhar nenhum dia. Mande parabéns para ${who}, essa conquista é de vocês dois.`;
      case 100: return "Cem dias! Poucas duplas chegam tão longe. Parabéns para vocês dois.";
      default: return `Um ano de conversas com ${who}. Parabéns para vocês dois.`;
    }
  },
  salonLive: (host) => `${host} está abrindo uma sala`,
  salonLiveBody: (title) => `“${title}” · ao vivo, venha ouvir`,
  salonSoon: (title) => `Sala em 10 min: ${title}`,
  salonSoonBody: (host, time) => time ? `Com ${host}, seu horário: ${time}` : `Com ${host}, no horário marcado`,
  reaction: (who, emoji) => `${who} reagiu ${emoji} à sua mensagem`,
  sanctions: {
    warning: "Um aviso da equipe do Ziko",
    hide: "Algo que você publicou foi ocultado",
    suspension: "Sua conta está suspensa",
    ban: "Sua conta foi encerrada",
  },
  sanctionOther: "Uma decisão sobre sua conta",
  sanctionBody: "Abra o app para ler o motivo e contestar se não concordar.",
  sanctionLifted: "Uma decisão foi anulada",
  sanctionLiftedBody: "A punição na sua conta foi retirada. Agradecemos a paciência.",
  supportReply: "A equipe do Ziko respondeu",
  supportReplyBody: "Abra o app para ler a resposta.",
  templates: {
    streak_countdown: {
      title: (c) => `${count(c.minutes_left ?? 0, "minuto", "minutos")} para salvar a sequência`,
      body: (c) => `${PPt(c)} escreveu hoje. Só falta você.`,
    },
    streak_flame: {
      title: (c) => `🔥 ${daysPt(c)} com ${pPt(c)}`,
      body: (c) => `${PPt(c)} já fez a parte de hoje. Uma mensagem curta e a chama continua acesa.`,
    },
    streak_watching: {
      title: () => "O Ziko não diz nada…",
      body: (c) => `O Ziko só está olhando a sua sequência com ${pPt(c)}: ${daysPt(c)}. 👀`,
    },
    anniversary_cake: {
      title: (c) => `${PPt(c)}: ${durationPt(c.months ?? 1)} de amizade`,
      body: (c) => `Há ${durationPt(c.months ?? 1)}, vocês trocaram o primeiro “halo”. 🎂`,
    },
    anniversary_progress: {
      title: (c) => `Já ${durationPt(c.months ?? 1)} com ${pPt(c)}!`,
      body: () => "Que tal contar um ao outro o que aprenderam desde o começo?",
    },
    review_waiting: {
      title: (c) => `${cardsPt(c)} esperando por você`,
      body: () => "Alguns minutos de revisão, e essas palavras ficam.",
    },
    review_remember: {
      title: () => "Você ainda lembra?",
      body: (c) => `Para revisar no seu Caderno: ${cardsPt(c)}.`,
    },
    review_moment: {
      title: () => "É uma boa hora para revisar",
      body: (c) => `${cardsPt(c)} para revisar, pouco antes de esquecer.`,
    },
    d1_warm_seat: {
      title: () => "O Ziko guardou seu lugar",
      body: (c) =>
        !named(c)
          ? "Seus futuros parceiros esperam por você."
          : c.online_partners > 0
          ? `${pPt(c)} está online. Que tal um “halo”?`
          : `Que tal uma mensagem para ${pPt(c)}?`,
    },
    d1_waiting: {
      title: (c) => `${PPt(c)} escreveu para você`,
      body: () => "A mensagem espera sua resposta. Dois minutos bastam.",
    },
    d1_question: {
      title: () => "Pergunta do dia",
      body: (c) => `Que prato lembra a sua infância? Pergunte para ${pPt(c)} e responda no idioma da outra pessoa.`,
    },
    d2_waiting: {
      title: (c) => `${PPt(c)} espera sua resposta`,
      body: () => "A última mensagem continua lá. Uma frase basta para retomar.",
    },
    d2_no_pressure: {
      title: () => "Já faz dois dias",
      body: (c) => named(c) ? `Sem pressão. ${pPt(c)} e o Ziko estão aqui quando você quiser.` : "Sem pressão. O Ziko está aqui quando você quiser.",
    },
    d3_melted: {
      title: () => "Sua sequência derreteu 🫠",
      body: () => "Tudo bem. Uma conversa e ela recomeça, o Ziko guardou a contagem.",
    },
    d3_sulking: {
      title: () => "O Ziko está meio emburrado 💧",
      body: (c) => named(c) ? `Três dias sem notícias. Uma mensagem para ${pPt(c)} e está tudo esquecido.` : "Três dias sem notícias. Tudo bem, volte quando quiser.",
    },
    d7_week: {
      title: () => "Já faz uma semana",
      body: () => "Seus parceiros continuam conversando. Dois minutos bastam para retomar.",
    },
    d7_voice: {
      title: () => "O Ziko teve uma ideia",
      body: (c) => `Mande um áudio de 10 segundos para ${pPt(c)}. É o jeito mais fácil de retomar.`,
    },
    d14_goodbye: {
      title: () => "Vamos parar com os lembretes",
      body: () => "Parece que eles não ajudam. O Ziko não vai mais escrever, mas estará aqui quando você voltar. 💛",
    },
  },
};

const pJa = (c: Candidate) => c.partner_name ? `${c.partner_name}さん` : "パートナー";
const durationJa = (m: number) => m < 12 ? `${m}か月` : `${Math.floor(m / 12)}年`;

const japanese: Words = {
  locale: "ja-JP",
  duration: durationJa,
  today: "今日",
  tomorrow: "明日",
  someone: "誰か",
  dayAt: (day, time) => `${day} ${time}`,
  noTime: "トークを開いて時間を確認しましょう。",
  request: (who) => `${who}さんがあなたと話したがっています`,
  correction: (who) => `${who}さんがメッセージを添削しました`,
  call: (who) => `${who}さんから通話の提案`,
  callAccepted: (who) => `${who}さんが通話を承認しました`,
  callSoon: (who, min) => `あと${min}分で${who}さんと通話`,
  callSoonBody: (mine, theirs, city) => `あなた ${mine} · ${city} ${theirs}`,
  milestone: (n, who) => `${who}さんと${n}日達成!`,
  milestoneBody: (n, who) => {
    switch (n) {
      case 7: return `2人で1週間、これまでの最長記録です。${who}さんに「おめでとう」を送りましょう。`;
      case 30: return `1日も休まず1か月。2人の成果です。${who}さんに「おめでとう」を送りましょう。`;
      case 100: return "100日達成! ここまで続くペアはなかなかいません。おめでとうございます。";
      default: return `${who}さんと話し続けて1年。おめでとうございます。`;
    }
  },
  salonLive: (host) => `${host}さんがルームを開きました`,
  salonLiveBody: (title) => `「${title}」· 配信中です。聞きに来ませんか?`,
  salonSoon: (title) => `あと10分でルーム開始: ${title}`,
  salonSoonBody: (host, time) => time ? `${host}さんと、あなたの時間で${time}から` : `${host}さんと、予定の時間から`,
  reaction: (who, emoji) => `${who}さんがメッセージに${emoji}でリアクションしました`,
  sanctions: {
    warning: "Zikoチームからの警告",
    hide: "投稿の1つが非表示になりました",
    suspension: "アカウントが一時停止されました",
    ban: "アカウントが閉鎖されました",
  },
  sanctionOther: "アカウントに関する決定",
  sanctionBody: "アプリを開いて理由を確認してください。納得できない場合は異議を申し立てられます。",
  sanctionLifted: "決定が取り消されました",
  sanctionLiftedBody: "アカウントの制限が解除されました。お待ちいただきありがとうございました。",
  supportReply: "Zikoチームから返信がありました",
  supportReplyBody: "アプリを開いて返信を読みましょう。",
  templates: {
    streak_countdown: {
      title: (c) => `あと${c.minutes_left ?? 0}分で連続記録が途切れます`,
      body: (c) => `${pJa(c)}は今日もう書きました。あとはあなただけです。`,
    },
    streak_flame: {
      title: (c) => `🔥 ${pJa(c)}と${c.streak ?? 0}日`,
      body: (c) => `${pJa(c)}は今日の分を済ませました。短いメッセージ1つで炎は消えません。`,
    },
    streak_watching: {
      title: () => "Zikoは何も言いません…",
      body: (c) => `ただ、${pJa(c)}との${c.streak ?? 0}日の連続記録を見つめています。👀`,
    },
    anniversary_cake: {
      title: (c) => `${pJa(c)}と友だちになって${durationJa(c.months ?? 1)}`,
      body: (c) => `${durationJa(c.months ?? 1)}前、2人は初めての「halo」を交わしました。🎂`,
    },
    anniversary_progress: {
      title: (c) => `${pJa(c)}ともう${durationJa(c.months ?? 1)}!`,
      body: () => "始めてから学んだことを、お互いに話してみませんか?",
    },
    review_waiting: {
      title: (c) => `${c.cards ?? 0}枚のカードが待っています`,
      body: () => "数分の復習で、言葉はしっかり残ります。",
    },
    review_remember: {
      title: () => "まだ覚えていますか?",
      body: (c) => `単語帳のカード${c.cards ?? 0}枚が復習できます。`,
    },
    review_moment: {
      title: () => "復習にぴったりの時間です",
      body: (c) => `忘れる前に、${c.cards ?? 0}枚のカードを復習しましょう。`,
    },
    d1_warm_seat: {
      title: () => "Zikoが席を温めて待っています",
      body: (c) =>
        !named(c)
          ? "未来のパートナーが待っています。"
          : c.online_partners > 0
          ? `${pJa(c)}がオンラインです。「halo」と声をかけてみませんか?`
          : `${pJa(c)}に短いメッセージを送りませんか?`,
    },
    d1_waiting: {
      title: (c) => `${pJa(c)}からメッセージが届いています`,
      body: () => "返信を待っています。2分あれば十分です。",
    },
    d1_question: {
      title: () => "今日の質問",
      body: (c) => `子どものころを思い出す料理は? ${pJa(c)}に聞いて、相手の言語で答えてみましょう。`,
    },
    d2_waiting: {
      title: (c) => `${pJa(c)}が返信を待っています`,
      body: () => "最後のメッセージはまだそこにあります。ひと言で再開できます。",
    },
    d2_no_pressure: {
      title: () => "2日たちました",
      body: (c) => named(c) ? `あせらなくて大丈夫。${pJa(c)}もZikoも、いつでもここにいます。` : "あせらなくて大丈夫。Zikoはいつでもここにいます。",
    },
    d3_melted: {
      title: () => "連続記録が溶けてしまいました 🫠",
      body: () => "大丈夫。トーク1つでまた始められます。Zikoが記録を覚えています。",
    },
    d3_sulking: {
      title: () => "Zikoがちょっとすねています 💧",
      body: (c) => named(c) ? `3日間お休み中。${pJa(c)}にメッセージを送れば元どおりです。` : "3日間お休み中。気にせず、好きなときに戻ってきてください。",
    },
    d7_week: {
      title: () => "もう1週間",
      body: () => "パートナーたちは今も話しています。2分あれば追いつけます。",
    },
    d7_voice: {
      title: () => "Zikoからの提案",
      body: (c) => `${pJa(c)}に10秒のボイスメッセージを送りましょう。いちばん簡単な再開の方法です。`,
    },
    d14_goodbye: {
      title: () => "お知らせはここまでにします",
      body: () => "あまりお役に立てていないようです。Zikoからはもう送りませんが、戻ってきたらいつでもここにいます。💛",
    },
  },
};

/** Les langues écrites ici ; le français et l'indonésien restent dans copy.ts. */
export const words: Partial<Record<Lang, Words>> = {
  en: english,
  es: spanish,
  pt: portuguese,
  ja: japanese,
};
