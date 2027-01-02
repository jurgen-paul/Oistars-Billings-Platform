// Read-only balances: Stripe + ING (through Ponto). Money is returned in minor units.
const { listAccounts } = require("./ponto");

async function ingBalances() {
  const accounts = await listAccounts();
  return accounts.map((a) => ({
    id: a.id,
    name: a.name,
    ibanLast4: a.ibanLast4,
    currency: a.currency,
    current: a.currentMinor,
    available: a.availableMinor,
    synchronizedAt: a.synchronizedAt,
  }));
}

// Stripe amounts are already in minor units.
async function stripeBalances(stripe, accountId) {
  if (!stripe) throw new Error("Stripe is not configured");
  const read = async (account, options) => {
    const b = await stripe.balance.retrieve({}, options);
    return { account, livemode: b.livemode, available: b.available, pending: b.pending };
  };
  const list = [await read("platform")];
  if (accountId) list.push(await read("payout", { stripeAccount: accountId }));
  return list;
}

// One source failing must not hide the other, and must never look like a zero balance.
let cache = null;
async function getBalances(stripe, accountId) {
  if (cache && Date.now() - cache.at < 60_000) return cache.body;
  const wrap = (p) =>
    p.then(
      (accounts) => ({ ok: true, accounts }),
      (err) => {
        console.error("Balance sync failed:", err.type || err.message);
        return { ok: false, accounts: [] };
      }
    );
  const [s, i] = await Promise.all([wrap(stripeBalances(stripe, accountId)), wrap(ingBalances())]);
  const body = { fetchedAt: new Date().toISOString(), stripe: s, ing: i };
  if (s.ok && i.ok) cache = { at: Date.now(), body };
  return body;
}

module.exports = { getBalances };
