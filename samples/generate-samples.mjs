#!/usr/bin/env node
// Generates the three demo-persona bank statements (Jun-Nov 2026) used by FairScore.
// Deterministic: re-running produces byte-identical files.
//   node samples/generate-samples.mjs
// Output: samples/*.csv and backend/src/main/resources/samples/*.csv (used by the mock Account Aggregator).

import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const MONTHS = ['2026-06', '2026-07', '2026-08', '2026-09', '2026-10', '2026-11'];

function rng(seed) {
  // mulberry32
  return () => {
    seed |= 0; seed = (seed + 0x6d2b79f5) | 0;
    let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function statement(openingBalance, rows) {
  rows.sort((a, b) => (a.date === b.date ? a.seq - b.seq : a.date < b.date ? -1 : 1));
  let balance = openingBalance;
  const lines = ['date,description,debit,credit,balance'];
  for (const r of rows) {
    balance += r.credit ? r.amount : -r.amount;
    const amt = r.amount.toFixed(2);
    lines.push([r.date, r.description, r.credit ? '' : amt, r.credit ? amt : '', balance.toFixed(2)].join(','));
  }
  return lines.join('\n') + '\n';
}

let seq = 0;
const d = (month, day) => `${month}-${String(day).padStart(2, '0')}`;
const debit = (date, description, amount) => ({ date, description, amount: Math.round(amount), credit: false, seq: seq++ });
const credit = (date, description, amount) => ({ date, description, amount: Math.round(amount), credit: true, seq: seq++ });

// ---------------------------------------------------------------- Priya: salaried, steady, saves
function priya() {
  const r = rng(11);
  const rows = [];
  for (const m of MONTHS) {
    rows.push(credit(d(m, 1), 'SALARY CREDIT ACME TECHNOLOGIES PVT LTD', 65000));
    rows.push(debit(d(m, 3), 'RENT TRANSFER TO LANDLORD', 18000));
    rows.push(debit(d(m, 5), 'SIP HDFC MUTUAL FUND', 8000));
    rows.push(debit(d(m, 7), 'BESCOM ELECTRICITY BILL', 1200 + r() * 700));
    rows.push(debit(d(m, 10), 'AIRTEL POSTPAID BILL', 799));
    for (const day of [6, 13, 20, 27]) rows.push(debit(d(m, day), 'UPI/DR BIGBASKET GROCERIES', 1500 + r() * 1500));
    rows.push(debit(d(m, 12), 'UPI/DR SWIGGY ORDER', 300 + r() * 400));
    rows.push(debit(d(m, 22), 'UPI/DR SWIGGY ORDER', 300 + r() * 400));
    rows.push(debit(d(m, 15), 'AMAZON PAY SHOPPING', 1000 + r() * 3000));
    rows.push(debit(d(m, 18), 'ATM WITHDRAWAL', 3000));
    rows.push(debit(d(m, 25), 'LIC INSURANCE PREMIUM', 2500));
    rows.push(credit(d(m, 28), 'INTEREST CREDIT SAVINGS', 40 + r() * 30));
  }
  return statement(42000, rows);
}

// ---------------------------------------------------------------- Arjun: delivery partner, no bureau history
function arjun() {
  const r = rng(23);
  const monthlyIncome = [16500, 24000, 19500, 30000, 12000, 27000];
  const avg = monthlyIncome.reduce((a, b) => a + b, 0) / monthlyIncome.length;
  const targetSpend = Math.round(avg * 0.95);
  const rows = [];
  MONTHS.forEach((m, i) => {
    const tips = 300 + Math.round(r() * 400);
    const payoutTotal = monthlyIncome[i] - tips;
    const weights = [r() + 0.6, r() + 0.6, r() + 0.6, r() + 0.6];
    const sum = weights.reduce((a, b) => a + b, 0);
    let paid = 0;
    [2, 9, 16, 23].forEach((day, k) => {
      const amt = k === 3 ? payoutTotal - paid : Math.round((payoutTotal * weights[k]) / sum);
      paid += amt;
      rows.push(credit(d(m, day), 'SWIGGY PAYOUT DELIVERY PARTNER', amt));
    });
    rows.push(credit(d(m, 19), 'UPI/CR CUSTOMER TIP', tips));

    let spent = 0;
    const spend = (day, desc, amt) => { rows.push(debit(d(m, day), desc, amt)); spent += Math.round(amt); };
    if (m === '2026-09') spend(5, 'RENT PAID ROOM AUG+SEP', 12000);
    else if (m !== '2026-08') spend(5, 'RENT PAID ROOM', 6000);
    if (m !== '2026-08') spend(11, 'JIO PREPAID RECHARGE', 299);
    spend(8, 'HP PETROL PUMP FUEL', 2500 + r() * 1000);
    for (const day of [4, 12, 18, 26]) spend(day, 'UPI/DR KIRANA STORE', 1000 + r() * 500);
    spend(14, 'UPI/DR TRANSFER TO MOTHER', 3000);
    const rest = targetSpend - spent;
    if (rest > 0) spend(28, 'ATM WITHDRAWAL', rest);
  });
  return statement(8000, rows);
}

// ---------------------------------------------------------------- Karthik: irregular income, bounces, betting
function karthik() {
  const r = rng(37);
  const income = { '2026-06': 25000, '2026-07': 0, '2026-08': 14000, '2026-09': 30000, '2026-10': 0, '2026-11': 21000 };
  const rows = [];
  for (const m of MONTHS) {
    const amt = income[m];
    if (amt > 0) {
      rows.push(credit(d(m, 3), 'NEFT CR FROM CLIENT PAYMENT', Math.round(amt * 0.6)));
      rows.push(credit(d(m, 17), 'UPI/CR FREELANCE PROJECT', amt - Math.round(amt * 0.6)));
    }
    const bounced = m === '2026-07' || m === '2026-10';
    if (bounced) {
      rows.push(debit(d(m, 6), 'NACH RTN CHG BAJAJ FINANCE', 590));
      rows.push(debit(d(m, 6), 'INSUFFICIENT FUNDS CHARGES', 295));
    } else {
      rows.push(debit(d(m, 5), 'BAJAJ FINANCE EMI BIKE LOAN', 3200));
    }
    if (m === '2026-06' || m === '2026-09') {
      rows.push(debit(d(m, 4), 'RENT TRANSFER', 7000));
      rows.push(debit(d(m, 9), 'TNEB ELECTRICITY BILL', 900));
    }
    rows.push(debit(d(m, 13), 'DREAM11 GAME DEPOSIT', 1000));
    if (m === '2026-09') rows.push(debit(d(m, 21), 'RUMMY CIRCLE DEPOSIT', 1200));
    rows.push(debit(d(m, 11), 'UPI/DR ZOMATO ORDER', 400 + r() * 600));
    rows.push(debit(d(m, 15), 'AMAZON PAY SHOPPING', 1500 + r() * 2500));
    rows.push(debit(d(m, 24), 'ATM WITHDRAWAL', amt > 0 ? 5000 + r() * 3000 : 3000));
  }
  return statement(12000, rows);
}

const files = { 'priya_statement.csv': priya(), 'arjun_statement.csv': arjun(), 'karthik_statement.csv': karthik() };
for (const dir of [join(root, 'samples'), join(root, 'backend', 'src', 'main', 'resources', 'samples')]) {
  mkdirSync(dir, { recursive: true });
  for (const [name, content] of Object.entries(files)) writeFileSync(join(dir, name), content);
}
console.log('Wrote', Object.keys(files).join(', '));
