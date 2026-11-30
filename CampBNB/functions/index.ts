/**
 * NOTICE: This file was AI-assisted. The verbatim prompts for this work are recorded in
 * ../../AI_Disclosure/Wyatt_AI_Use.md.
 *
 * US 02.05.01 executed under the assumed Blaze plan: after a lottery's registration
 * period ends, winners are drawn and notified without opening the app and without any
 * owner action. The design and the no-Blaze investigation are documented in
 * ../../../documentation/AutomaticDraws.md; the wire fields here mirror the Kotlin data
 * classes exactly (models/Lottery.kt, models/WaitingListEntry.kt, models/Notification.kt).
 *
 * Every entrant hears the result, as with LotteryController.forceCloseLottery: winners get
 * a WIN record and everyone else a LOSE record (US 01.03.01, US 01.03.02), and a record's
 * pushAllowed follows the entrant's notification opt-out (US 01.10.01).
 */

import admin from 'firebase-admin';
import { onSchedule } from 'firebase-functions/scheduler';

admin.initializeApp();
const db = admin.firestore();

/**
 * Picks `count` distinct winners uniformly at random from `ids` by running a partial
 * Fisher-Yates over the pool (each draw is uniform over the remaining pool, so every
 * entrant has the same chance of being picked).
 *
 * @param ids Every entrant id on the lottery's waiting list.
 * @param count How many winners the lottery asks for (clamped to the pool size).
 * @return The picked winner ids.
 */
function pickWinners(ids: string[], count: number): string[] {
  const pool = ids.slice();
  const picked: string[] = [];
  for (let i = 0; i < count && pool.length > 0; i++) {
    const j = Math.floor(Math.random() * pool.length);
    picked.push(pool[j]);
    pool[j] = pool[pool.length - 1];
    pool.pop();
  }
  return picked;
}

/** The campsite name a result notification describes, or an empty when it cannot be read. */
async function campsiteNameOf(campsiteId: string): Promise<string> {
  if (!campsiteId) {
    return '';
  }
  const res = await db.doc(`campsites/${campsiteId}`).get();

  return res.exists ? String(res.get('campName') ?? '') : '';
}

/**
 * The ids of the users who turned notifications off (the same read the app's opt-out
 * check makes). A failed read returns null, and then nobody is allowed a push, so a
 * failure can never push to someone who opted out.
 */
async function optedOutUserIds(): Promise<Set<string> | null> {
  try {
    const res = await db.collection('users').where('notificationsEnabled', '==', false).get();
    return new Set(res.docs.map((user) => user.id));
  } catch (error) {
    console.error('opt-out list not read, so no push is allowed:', error);
    return null;
  }
}

/**
 * Claims and draws one due lottery inside a Firestore transaction: the transaction
 * re-reads the lottery and only sets drawn=true if it is still false, so even if two
 * runs ever see the same due lottery, the winner set is decided exactly once.
 * Notification records carry deterministic ids, so their writes stay idempotent.
 *
 * @param lotteryId The lottery to draw.
 * @param numberOfWinners How many winners the lottery asks for.
 * @return The winners and the entrants who were not selected, or null if another run
 * drew first.
 */
async function drawAndClaim(
  lotteryId: string,
  numberOfWinners: number
): Promise<{ winners: string[]; losers: string[] } | null> {
  const entries = await db
    .collection('waitingList')
    .where('lotteryId', '==', lotteryId)
    .get();
  const entrantIds = entries.docs
    .map((entry) => String(entry.get('userId')))
    .filter((userId) => userId !== '');
  const winners = pickWinners(entrantIds, numberOfWinners);

  const claimed = await db.runTransaction(async (tx: admin.firestore.Transaction) => {
    const docRef = db.doc(`lotteries/${lotteryId}`)
    const current = await tx.get(docRef);
    if (current.get('drawn') === true) {
      return false;
    }
    tx.update(docRef, { drawn: true, winnerIds: winners });
    return true;
  });

  if (!claimed) {
    return null;
  }

  // The app only lets an entrant accept, decline or book from WON_AWAITING_RESPONSE, and
  // lists everyone else as not selected, so every entry takes its side of the draw here
  // (the same statuses LotteryController.forceCloseLottery writes). Batches stay under
  // Firestore's 500 writes per batch.
  // A failed write is logged and not thrown: the draw itself is already stored, so the
  // entrants must still be told.
  try {
    const docs = entries.docs;
    for (let start = 0; start < docs.length; start += 400) {
      const batch = db.batch();
      for (const entry of docs.slice(start, start + 400)) {
        const won = winners.includes(String(entry.get('userId')));
        batch.update(entry.ref, { status: won ? 'WON_AWAITING_RESPONSE' : 'NOT_SELECTED' });
      }
      await batch.commit();
    }
  } catch (error) {
    console.error(`entry statuses not updated for ${lotteryId}:`, error);
  }

  return { winners, losers: entrantIds.filter((userId) => !winners.includes(userId)) };
}

/**
 * The notification record one entrant gets for a draw. The wording, the id
 * (`${lotteryId}_${userId}_${type}`) and the fields are the ones
 * NotificationController.lotteryNotice writes for a forced draw.
 *
 * @param optedOut Who turned notifications off, or null when that could not be read.
 */
function resultNotice(
  lotteryId: string,
  userId: string,
  won: boolean,
  place: string,
  optedOut: Set<string> | null
) {
  const named = place || 'the campsite'; // same fallback as NotificationController.
  return {
    id: `${lotteryId}_${userId}_${won ? 'WIN' : 'LOSE'}`,
    data: {
      recipientId: userId,
      senderId: '', // the draw is system-created, like the Kotlin model's docs say.
      type: won ? 'WIN' : 'LOSE',
      audience: 'GENERAL',
      title: won ? `You won the lottery for ${named}!` : `Lottery result for ${named}`,
      message: won
        ? 'Congratulations! You were selected in the draw for ' +
          `${named}. Action needed: open the app and choose your dates before the booking window closes.`
        : 'Unfortunately you were not selected in the draw this time. Thank you for entering',
      lotteryId,
      reservationId: '',
      campsiteName: place,
      status: 'UNREAD',
      pushAllowed: optedOut !== null && !optedOut.has(userId),
      sentAt: admin.firestore.Timestamp.fromMillis(Date.now()),
      readAt: null,
    },
  };
}

/**
 * Draws every lottery whose registration period has ended but which has not been drawn
 * yet, and writes one WIN or LOSE notification record per entrant. Time-scheduled so the
 * draw happens while every app is closed; the app side only ever reads the result
 * (LotteryController.checkIfWon, the notification inbox), so no Kotlin changes are
 * needed. One failed lottery must not leave the later due ones behind, so each is
 * isolated.
 *
 * The schedule is Unix crontab syntax (every minute). The query reads only the undrawn
 * lotteries and compares registrationEnd here: a drawn == false plus registrationEnd range
 * query needs a composite index this project does not define, and without it every run
 * would fail before drawing anything.
 */
export const drawDueLotteries = onSchedule('* * * * *', async () => {
  const now = Date.now();
  const dueDocs = (
    await db.collection('lotteries')
      .where('drawn', '==', false)
      .get()
  ).docs.filter((res) => {
    const end = Number(res.get('registrationEnd') ?? 0);
    return end > 0 && end <= now; // 0 means the period was never set.
  });

  if (dueDocs.length === 0) {
    return;
  }
  const optedOut = await optedOutUserIds();

  for (const res of dueDocs) {
    try {
      const drawn = await drawAndClaim(
        res.id,
        Number(res.get('numberOfWinners') ?? 0)
      );
      if (drawn === null) {
        continue;
      }
      const campsiteIds = (res.get('campsiteIds') as string[] | undefined) ?? [];
      // Every campsite the lottery covers is named, like the app's forced draw does.
      const place = (await Promise.all(campsiteIds.map(campsiteNameOf)))
        .filter((name) => name !== '')
        .join(', ');

      const notices = [
        ...drawn.winners.map((userId) => resultNotice(res.id, userId, true, place, optedOut)),
        ...drawn.losers.map((userId) => resultNotice(res.id, userId, false, place, optedOut)),
      ];
      for (let start = 0; start < notices.length; start += 400) {
        const batch = db.batch();
        for (const notice of notices.slice(start, start + 400)) {
          batch.set(db.doc(`notifications/${notice.id}`), notice.data);
        }
        await batch.commit();
      }
      console.log(`drew ${drawn.winners.length} winners and ${drawn.losers.length} others for ${res.id}`);
    } catch (error) {
      console.error(`draw failed for ${res.id}:`, error);
    }
  }
});