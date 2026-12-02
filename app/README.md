# Kuzey Arcade – phone app

This folder turns the Kuzey Arcade website into a real Android and iPhone app with
[Capacitor](https://capacitorjs.com). The games, the Reader and the English class are
bundled inside the app, so most of it works offline. Accounts, friends and the Book Club
still use Supabase over the internet, exactly like the website.

## How it is built
Every push to `main` runs `.github/workflows/app.yml`:
- **Android** → `KuzeyArcade.apk` on the Releases page (tag `app-latest`).
- **iPhone** → a test build for the simulator, to check the project compiles.

To build by hand (needs Node 24):
```
cd app
npm ci
bash build-www.sh      # copies the website into app/www
npx cap sync           # puts it into android/ and ios/
npx cap open android   # Android Studio
npx cap open ios       # Xcode (Mac only)
```

## Getting into the stores
- **Google Play:** Google Play Console account ($25 once). Needs a signed release build (.aab).
- **App Store:** Apple Developer Program ($99 a year) and a Mac with Xcode, or a signing
  setup in GitHub Actions. Both stores need the account holder to be 18+, so a parent signs up.
- Both need: privacy policy page, screenshots, description, age rating.

App id: `com.kuzeyarcade.app`
