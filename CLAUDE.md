# Kuzey Arcade — notes for Claude

Free browser arcade. Static site, served from `main` on GitHub Pages at **kuzeyarcade.fun**
(deploys ~30–90s after a PR merges to `main`).

## IMPORTANT: Keep the "Kuzey AI" helper in sync on every update

The site has an AI helper ("Ask the Helper" / the `/ai/` page). It answers visitor
questions about the arcade using a SYSTEM prompt that lists the games and features.

**Whenever you add or change games or features, you must also update the AI so it can
answer "what's new?" correctly.** The AI does not read the site — it only knows what's in
its prompt.

How to update it:
1. The helper is the Supabase Edge Function **`ai-chat`** on project **`ahdidgzraaisooduipkt`**.
2. Fetch its source (`get_edge_function`), edit the `SYSTEM` prompt string — update the
   game count, add the new game(s) to the games list, and refresh the "NEWEST games" line
   so "what's new" points at the latest additions.
3. Redeploy with `deploy_edge_function` (keep `verify_jwt: false`).
4. Verify with a free (no-token) call — it uses the Gemini fallback and the same prompt:
   ```
   curl -s -X POST https://ahdidgzraaisooduipkt.supabase.co/functions/v1/ai-chat \
     -H 'content-type: application/json' \
     -H 'apikey: <publishable key>' \
     --data '{"message":"what are the newest games?"}'
   ```

Don't put secrets in this repo — it is **public**. The Anthropic API key lives only in
Supabase Edge Function secrets.

## Deploy workflow

Pushing to `main` directly is blocked. Commit to the dev branch, open a PR, and the
owner merges it on GitHub. After a merge, bump `VERSION` in `sw.js` so clients get the
new files (it's already bumped as part of each change here).

## Layout

- One flat HTML file per game at repo root; each includes `<script src="kit.js"></script>`.
- `kit.js` (`window.KIT`) is the shared game kit: profile, sfx, FX, scores, achievements,
  on-screen pad, UI helpers. It also adds the "Ask the Helper" button.
- `index.html` is the home grid; each game is a card with a small live preview canvas.

## Fracture SMP rules (from the owner)

The Fracture code now lives in the PRIVATE repo `kuzeyozer1/fracture-private` (it was moved out of this public repo).
Don't add Fracture code back here.

- Claiming a kit **replaces the player's whole inventory** (armour and offhand too; the ender chest stays). Keep this
  behaviour in every kit change (`kitsReplaceInventory`, on by default).
- Operators never get kit cooldowns.
- The Unstable SMP `.litematic` builds are paid content: never commit them or put them in the public jar. They only go
  into a private server jar (`bundled_structures/`), which is sent to the owner directly.
