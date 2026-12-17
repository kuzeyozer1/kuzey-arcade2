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

When tiers go live these items need the membership (see the checklist below). Anything already bought stays theirs.

## ✅ What's built (2026-12-17)
The membership system works today; it's just free for everyone while `KZLOOK.FREE_FOR_NOW = true`.
- **Server** (`supabase-membership.sql`, applied): table `kz_memberships` holds each member's tier, end date and
  Founding number. The tier lives **only** on the server: the browser can't set it, and `kuzey:profile.tier` is ignored
  (players can edit their own profile). The first 100 **paid** Premium members get a 👑 Founding Member number automatically.
- **Admin**: Admin page → Moderation → **💎 Members**: give anyone Pro/Premium (with or without an end date), or take it away.
  Use it to test the perks on your own account.
- **Site** (`hub.js`): `KZ.tier()`, `KZ.member()`, and one list of every perk, `KZ.PERKS`, checked with `KZ.has('perk')`.
  *Status* perks (badge, glowing name, sparkle, Founding number) only ever show for real members.
  *Content* perks (member items, and later mega games, double coins…) are free for everyone while `FREE_FOR_NOW` is true.
- **Badges**: ✨ PRO / 💎 PREMIUM (+ 👑 #number) on the home account bar, profile, friends' cards, leaderboards and the admin page.
- **Membership page**: `/membership/` compares the three plans, shows your plan and says "Coming soon". Linked from the profile's
  "My plan" card. No prices are shown yet.

## 🚀 To launch (in order)
1. Set up Polar.sh (in Dad's name) with two products, Pro and Premium (monthly + yearly). Decide the final prices.
2. Build a small Edge Function `membership-webhook`: Polar calls it when someone pays, renews or cancels. It checks Polar's
   signature, then calls `kz_member_grant(username, tier, until, 'paid')` with the service role. (The username goes into
   the checkout as metadata.) Never trust a tier sent from the browser.
3. On `/membership/`, swap "Coming soon" for a "Ask a grown-up" checkout link and show the prices.
4. Flip `KZLOOK.FREE_FOR_NOW = false` in look.js.
5. Build the perks still marked `todo:true` in `KZ.PERKS`: full mega games, double-coin weekends, more AI questions,
   Smart AI (Claude) for Premium (check the tier **on the server** inside the ai-chat function, never in the browser),
   monthly drop, secret room, birthday bonus.
6. Update the AI helper's prompt so it explains how to join.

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
