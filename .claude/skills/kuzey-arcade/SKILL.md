---
name: kuzey-arcade
description: "Use when the user wants to add, change or fix something on their game website kuzeyarcade.fun (new games, pages, scores, design). Read the site and its kuzey-arcade GitHub repository first, then make the change."
---

# Kuzey Arcade (the website)

Use when the user wants to add, change or fix something on **kuzeyarcade.fun** (new games, pages, scores, design).

1. **Read first.** Open the repo's `CLAUDE.md` and follow it exactly — it is the source of truth for this site.
2. Understand the layout: one flat HTML file per game at the repo root, each including `kit.js` (the shared `window.KIT` kit); `index.html` is the home grid.
3. Make the change in the right file(s). Keep each game's internal IDs/score keys stable so players don't lose progress.
4. **Keep the "Kuzey AI" helper in sync** — whenever games or features change, update the `ai-chat` Supabase Edge Function's SYSTEM prompt and redeploy (see `CLAUDE.md`).
5. **Deploy workflow:** pushing to `main` is blocked — commit to the dev branch, bump `VERSION` in `sw.js`, and open a PR for the owner to merge. Don't put secrets in the repo (it's public).
6. Test before shipping (a quick local server + Playwright smoke check is ideal).

Reply in the user's language. Be careful and double-check changes to a live site.
