# Kuzey Arcade — Membership plan (Free / Pro / Premium)

Paid memberships we'll switch on once the payment side (Polar.sh, in Dad's name) is ready.
**Premium is the TOP tier (best); Pro is the mid tier.**
Nothing is paywalled yet — `KZLOOK.FREE_FOR_NOW = true` in look.js keeps everything free.

Visual pricing chart (design + the real preview): Claude artifact "Arcade memberships".

## Tiers (decided 2026-12-15)

### 🆓 Free — for every player — $0
- 75+ games, instant play on phone & computer
- Avatar, coins, badges
- Leaderboards, friends, safe chat
- Standard Kuzey AI helper (Gemini)
- Try the 4 mega games

### ✨ Pro (mid) — "Level up & stand out" — ~$3.99/mo (or ~$29/yr, ~5 months free)
Everything in Free, plus:
- 🥇 Gold **Pro badge**
- ✨ **Glowing name** + join sparkle
- 🎯 **Full unlock** of the 4 mega games (endless + powers)
- 💬 **More AI questions** per day
- 💰 Welcome coin bonus + **double-coin weekends**
- 🌈 2 premium **home themes**
- 🏅 Exclusive Pro achievements + loyalty rewards

### 💎 Premium (top, BEST VALUE) — "The ultimate pass" — ~$6.99/mo (or ~$49/yr, ~5 months free)
Everything in Pro, plus:
- 💎 **Animated Premium badge**
- 👑 **Founding Member** numbered badge — first 100 only, never earnable again (scarcity hook)
- 🧠 **Smart AI (Claude)** — unlimited, remembers you, homework tutor mode
- 📦 **Monthly drop** — a new exclusive game/skin every month (keeps subs active)
- 🌈 **All** premium home themes
- 🚪 **Secret arcade room**
- 🎂 Birthday bonus + full **loyalty tiers**
- ⭐ Eligible for **Member of the Week**

Prices are examples — Kuzey + Dad set the final ones. Monthly is priced higher and yearly lower
on purpose, so yearly (~5 months free, ~40% off) is the obvious deal — pushes up-front yearly signups.

## 🛍️ Shop items marked for members
Added 2026-12-16. In `hub.js` these SHOP items have `tier:'pro'` or `tier:'premium'`. They show a ✨ PRO / 💎 PREMIUM tag
and are listed in the **💎 Members** tab of the profile shop. Today anyone can buy them with coins.
- ✨ Pro: Hologram frame, "Arcade Royalty" title, 🤴 and 👸 avatars, Aurora sky home, 🛸 UFO pet
- 💎 Premium: Phoenix, Black hole and Prism frames, "Legend of Kuzey" title, Black & gold and Galaxy core homes, 🐲 Dragon king pet

When tiers go live: set `KZLOOK.FREE_FOR_NOW = false` (look.js) and save the member's tier as
`tier: 'pro' | 'premium'` in `kuzey:profile`. Others then see "Pro only" / "Premium only";
anything already bought stays theirs. The shop ranks Free < Pro < Premium.

⚠️ `look.js` still has `TIER_RANK = { free:0, premium:1, pro:2 }` (Pro above Premium), which is the
old order. The Avatar Designer uses it, so its items tagged PRO are treated as the top tier there.

## What makes it sell (the thinking)
1. **Visible status** — badge, glowing name, join sparkle (others see it → kids want it).
2. **Don't break free play** — perks = flair + content + convenience, NOT pay-to-win.
3. **Scarcity** — Founding Member (first 100).
4. **Keep giving** — monthly drop, so it stays worth paying.
5. **Loyalty** — longer membership = more unlocks (reduces cancelling).
6. **Feel good** — supporting Kuzey, a kid making games.

## Build approach
- Build the whole tier system NOW but keep it free (badges, glow, perks all work via `FREE_FOR_NOW`).
- When payments are ready: flip `KZLOOK.FREE_FOR_NOW = false` + connect Polar.sh checkout.

## How we'd actually sell it (from the research)
- Lowest-friction legal path: **merchant-of-record** (Polar.sh) in Dad's name — Turkey supported,
  no company needed, handles VAT. Full report: "Türkiyede dijital abonelik satışı".
