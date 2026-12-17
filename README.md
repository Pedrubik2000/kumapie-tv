# kumapie

Learn Japanese from the anime you watch. kumapie streams an episode with its Japanese lines on screen, every word
coloured by what you know. Pick a word to see its meaning, keep it as a card, and review your cards while you watch.
For Android TV / Google TV, Android phones and tablets, and Windows.

kumapie is built around **Japanese** and **your [AniList](https://anilist.co) account**: your AniList lists are
what it shows, and what you watch goes back to AniList. Without an AniList login Home, the Library and Discover's
picks stay empty.

> Status: public test. Japanese only. The UI is in English or Spanish.

| | |
|---|---|
| ![Home: Continue watching](docs/screenshots/home.jpg) | ![Home: your AniList rows](docs/screenshots/home-anilist.jpg) |
| **Home**: Continue watching, then your Watching and Planning lists from AniList. | Each title with its Japanese difficulty. |
| ![Title page](docs/screenshots/title.jpg) | ![Player with Japanese subtitles](docs/screenshots/player.jpg) |
| **Title page**: episodes, next up, and your AniList status and score. | **Player**: Japanese lines, every word coloured by what you know (the video itself can't be captured). |
| ![Library](docs/screenshots/library.jpg) | ![Library filters](docs/screenshots/library-filters.jpg) |
| **Library**: all your AniList lists, sorted by difficulty, score, title or year. | **Filters** like AniList's: genres, tags, format, episodes, year, airing, difficulty. |
| ![Discover: Pick for me](docs/screenshots/discover-pick.jpg) | ![Discover: This or that](docs/screenshots/discover-duel.jpg) |
| **Pick for me**: the next show from your Planning list, and why. | **This or that**: pick between two until one is left. |
| ![Discover: Browse](docs/screenshots/discover-browse.jpg) | ![A word's meaning in the player](docs/screenshots/player-word.jpg) |
| **Browse** all of AniList's anime with the same filters. | **Pick a word**: its reading and meaning from your dictionaries; hold ↑ to add it to your reviews. |

## What it does

- **Your AniList, kept in step** (after you log in): starting a show moves it to Watching, finishing an episode
  updates your progress, the last one marks it Completed. Your score is set on the title page. "+ AniList" adds a
  title to Planning. kumapie never removes a title from your lists.
- **Difficulty** for every title, from [Jiten](https://jiten.moe) (Beginner to Insane), so you can pick shows at
  your level. Titles Jiten has not rated yet still show.
- **Watching**: Japanese subtitles (the file's own or [Jimaku](https://jimaku.cc)'s), fitted to the video. Hold OK
  on a line to pick a word: its meaning, its reading, and **Mine** keeps it as a card. Due cards are rated right
  there, and in Review.
- **Discover**: Pick for me, This or that, and Browse, all from AniList.

## Get it

The apps are on the [Releases page](https://github.com/Pedrubik2000/kumapie-tv/releases) (no Play Store):

- **Phone or tablet**: `kumapie-vX.Y.Z-mobile.apk`. [Obtainium](https://github.com/ImranR98/Obtainium) keeps it
  up to date: add `https://github.com/Pedrubik2000/kumapie-tv`.
- **Android TV / Google TV**: `kumapie-tv-vX.Y.Z.apk`, for example with the Downloader app and the release's link.
- **Windows**: `kumapie-X.Y.Z.msi` on the newest `desktop-X.Y.Z` release. Its notes cover the setup, the Windows
  boxes and the free Jimaku key it needs for Japanese lines.

The Android apps look for a newer release when they start and offer to update. The Windows app doesn't update
itself yet: install a newer `.msi` over it.

## What you need

- A **[Real-Debrid](https://real-debrid.com)** account (paid). Videos are streamed through it, found by Torrentio.
- A free **[Jimaku](https://jimaku.cc)** account. Japanese subtitles come from it when a file has none of its own.
- An **[AniList](https://anilist.co)** account (free), with your anime on its lists. kumapie reads your lists from
  it and writes your progress back.
- About 110 MB for two downloads on the first run: the Japanese dictionaries (27 MB) and the word splitter (80 MB).

## First steps

1. Open kumapie and choose **Use without a server**.
2. The setup asks for your Jimaku key, your Real-Debrid token and your AniList username, and starts the downloads.
   kumapie builds your own Torrentio link from your token and adds Kitsu for anime titles. **On a TV**, scan the QR
   code with your phone and fill in the page it opens (same Wi-Fi), so nothing is typed with the remote.
3. **Log in with AniList** (Settings, or the "Log in" button on Home): log in on AniList's page, copy the token it
   shows and paste it in. From then on your lists fill Home and the Library, and your progress goes back to AniList.
4. Pick a show on Home, in the Library or in Discover, then an episode. Files your device probably can't play (HEVC
   10-bit, AV1, 4K, by their names) are at the bottom of the list.
5. It plays with Japanese lines, the file's own or Jimaku's. If the lines are early or late: the ±0.5 s buttons on
   the phone, ↑ / ↓ on the TV (kumapie also tries to fit them by itself). Once the lines are in, the episode becomes
   kumapie's word player: tap a word on the phone, hold OK on the TV. **Mine** keeps it as a card; due cards are
   rated right there.
6. At the end of an episode the next one starts, from the same release when there is one.

Settings has all of this later (addons, keys), plus **Report a bug or share an idea**.

## Ideas and bugs

[GitHub issues](https://github.com/Pedrubik2000/kumapie-tv/issues). Say which app (phone or TV), its version
(at the bottom of Settings), the device, and what you did.

## Credits

kumapie is built on other people's work. Each project keeps its own licence.

Code:

- [KumaHub](https://github.com/Pedrubik2000/KumaHub) (GPL-3.0), the cards, sync and word splitter kumapie shares with
  kumahon.
- [Hachidori](https://github.com/Pedrubik2000/hachidori) (GPL-3.0), the dictionary popup on the tablet and the PC. It
  is a fork of [Yomitan](https://github.com/yomidevs/yomitan) (GPL-3.0).
- [hoshidicts](https://github.com/bee-san/hoshidicts) (GPL-3.0), the native dictionary engine.
- [Sudachi](https://github.com/WorksApplications/Sudachi) and SudachiDict (Apache-2.0) split Japanese into words, with
  a port of [Jiten](https://github.com/Sirush/Jiten)'s parser and deconjugator (Apache-2.0).
- [Japanese Character Name Dictionary](https://github.com/bee-san/Japanese_Character_Name_Dictionary) by Autumn (Bee)
  (MIT), ported to Kotlin in KumaHub for the character faces in word cards.
- [VOICEVOX core](https://github.com/VOICEVOX/voicevox_core) (MIT) with ONNX Runtime (MIT) and the
  [Open JTalk](https://open-jtalk.sourceforge.net) dictionary (Modified BSD) speak words on the phone and tablet.
  Voice: VOICEVOX:ずんだもん, used under its [terms](https://zunko.jp/con_ongen_kiyaku.html).
- Android: [Jetpack Compose](https://developer.android.com/jetpack/compose), Compose for TV,
  [Media3 ExoPlayer](https://github.com/androidx/media), WorkManager and other AndroidX libraries (Apache-2.0);
  [Coil](https://github.com/coil-kt/coil), [Haze](https://github.com/chrisbanes/haze),
  [ZXing](https://github.com/zxing/zxing) and [Gson](https://github.com/google/gson) (Apache-2.0).
- Fonts: Inter, Noto Serif JP, Oswald and IBM Plex Mono (SIL Open Font License 1.1).
- The Windows app also ships a Java runtime, JCEF and Chromium, vlcj and libVLC, a torrent engine and other
  libraries. The full list with licences is in [THIRD-PARTY.md](desktop/appResources/common/THIRD-PARTY.md).

Data and services:

- [JMdict and JMnedict](https://www.edrdg.org/), © the Electronic Dictionary Research and Development Group, used
  under [CC BY-SA 4.0](https://www.edrdg.org/edrdg/licence.html), in the Yomitan builds of
  [yomidevs/jmdict-yomitan](https://github.com/yomidevs/jmdict-yomitan), downloaded on the first run.
- The JPDB frequency list from [Kuuuube/yomitan-dictionaries](https://github.com/Kuuuube/yomitan-dictionaries),
  downloaded on the first run.
- Subtitles from [Jimaku](https://jimaku.cc); titles, lists and characters from [AniList](https://anilist.co) and
  [Kitsu](https://kitsu.app); title difficulty from [Jiten](https://jiten.moe) (CC BY-SA 4.0); online word audio from
  JapanesePod101.
- Videos come from your own Real-Debrid account through [Torrentio](https://torrentio.strem.fun). kumapie hosts no
  video and is not affiliated with any of these services.

## With a PC server

The apps were first built for one family, with an optional server on a PC (`kumapie-server`, not needed above): it
syncs episodes and progress between devices, and feeds the TV app. Its German
and English support is on its way out: kumapie is Japanese only from here on. kumapie is part of **kuma3**, a personal language-learning setup (see
[kuma3-anki](https://github.com/Pedrubik2000/kuma3-anki-app), the AnkiDroid build it can read cards from). The
sections below describe the apps with all of that.

### Phone and tablet (`:mobile`)

- **Home**: anime as AniList lists it (TV, movies, OVAs, ONAs, specials), Continue watching. Posters and
  descriptions come from AniList / Jikan / Kitsu (TMDB logos with your own key); "Fix match" corrects a wrong one.
- **Player**: plays scene by scene in landscape or upright. Swipe left/right to change scenes; tap the video to
  play or pause. The ⋮ menu holds the subtitle mode (none, blurred while playing, transcript, transcript +
  translation), the subtitle timing, 0.75x and "pause at the end of each scene".
- **Word colours** (from your Anki cards, Mined decks only):

  | colour | means |
  |---|---|
  | white | studied and not due, or marked known |
  | green | its card is due today |
  | blue | it has a Mined card that was never reviewed |
  | red | no card yet, or the card is still learning |

  Each scene shows how many unknown words it has, so you can pick i+0 / i+1 scenes.
- **Popup** (tap a word): Yomitan dictionaries (through [hoshidicts](https://github.com/bee-san/hoshidicts)), word
  audio, and rating rows. One rating answers every due card of the word, with Undo. A word with no card is mined
  first: a 🐻 note in "<Language> Mined" with the sentence, translation, audio and the scene's clip (VP9/Opus WebM).
- **No spoilers**: episode pictures stay blurred until you've watched the episode; the feed only shows scenes
  you've already seen. Long-press an episode for "Mark as (not) watched".
- **Also**: a feed of seen scenes, condensed audio, novels (pictures, voices and music, one line per scene), a
  dictionary/search screen, stats, Improve (fix a card that doesn't stick), and sharing episodes and dictionaries between
  devices.
- **Offline**: everything a device does (progress, lookups, marks) waits on it and syncs when the PC answers.
  Progress lives in the Anki collection, so it follows the collection.

### TV (`:app`)

The same scenes and colours on Android TV, driven by the remote or a Bluetooth gamepad (on its own, as in First steps, or with the PC server).
Home, the Library, Discover and the title pages are built for the remote: a rail on the left (Left opens it), and a
hint line that says what the buttons do. In the player, a help screen lists the buttons (Settings > Change buttons
remaps them).

| | remote | gamepad |
|---|---|---|
| play / pause (at the end of a scene: next scene) | OK | A |
| next / previous scene | → / ← | D-pad → / ← |
| replay the line / the scene | ↑ / hold ← | X / Y |
| subtitle mode | ↓ | L / R |
| pick a word (the card shows its meaning; hold ↓ / Select marks it known) | hold OK | hold A, or Select |
| add the picked word to Anki (again: see its card) | hold ↑ | Y |
| rate the picked word's card (any word with a mined card), its meaning shown | OK, then ← Again, ↓ Hard, → Good, ↑ Easy | A, then the D-pad the same way |
| undo that rating, until the next word card | hold ↑ | Y, or Start |
| hear a word that has a card (A rates it) | after rating it | R2 |
| options | hold ↓ | Start |
| back | Back | B |

A bar along the bottom says what the buttons do now, with PS5 glyphs after a gamepad press and the remote's names
after a remote press (Settings turns it off). Ratings go to kuma3 on the TV, which is never opened: kumapie asks it to sync with AnkiWeb when an episode opens
(the phone's reviews come in) and when you leave the player (the TV's go out). That needs a kuma3 with `kuma3/sync`.

## Build

JDK 17 and the Android SDK (`local.properties`: `sdk.dir=...`), or Android Studio:

```
./gradlew :mobile:assembleDebug :app:assembleDebug
```

Debug builds install next to the release apps (`…kumapie.mobile.debug`, `…kumapie.debug`) and don't update
themselves. The `dev` build type is a quick test build that is signed with the release key and installs over the
real app. On Windows, Gradle needs a short `TEMP` path.

`tools/` holds the native parts and their build scripts: hoshidicts, audio and the
dictionary data.

## Releases

Pushing an annotated tag `vX.Y.Z` makes GitHub Actions (`.github/workflows/release.yml`) build and publish both
signed APKs (`kumapie-vX.Y.Z-mobile.apk`, `kumapie-tv-vX.Y.Z.apk`). The version comes from the tag (`v1.2.3` →
versionCode `10203`). The release key is never in the repo: CI reads `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`,
`KEY_ALIAS` and `KEY_PASSWORD`, and a local release build reads `KUMAPIE_KEYSTORE`, `KUMAPIE_KEYSTORE_PASSWORD`,
`KUMAPIE_KEY_ALIAS` and `KUMAPIE_KEY_PASSWORD`. Without them the release build is unsigned.

## Code

Four modules. Paths are under `src/main/java/io/github/pedrubik2000/kumapie/`.

| module | what |
|---|---|
| `core` | shared by both apps: episode model (`data/Episodes.kt`, `data/Backend.kt`), settings, scene controller and word picker, subtitles, meaning card, colours, Spanish strings (`i18n/`), self-update |
| `lang` | the language layer: `Language.kt` (`Languages` registry; `Spaced` for German/English, `Japanese`), `KnownWords.kt`, `CardIndex.kt` and `AnkiCards.kt` (reading kuma3), `Miner.kt` and `WebmMuxer.kt` (mining), `MinedCard.kt` (the fields of a mined card) and `OwnCards.kt` (own cards: due, rate, undo, counts; the PC uses both), `Dictionary.kt` / `Hoshidicts.kt` (Yomitan), `JitenSplitter.kt` + `jiten/` (Japanese splitting). `src/main/java` is plain JVM (the desktop compiles it whole); what needs Android lives in `src/main/android`, and each platform gives the few functions a JVM file calls there (`DictZips.kt` / `desktop/.../lang/PcDictFiles.kt`) |
| `mobile` | the phone/tablet app: `ui/` screens, `local/` (episodes on the device, device share, word voices), `offline/` (`Library`). Python (anime metadata) runs through Chaquopy from `src/main/python` |
| `app` | the TV app: screens, player, button mapping, help, stats, profiles; `ui/Arcade.kt` = its look (slabs, hint bar, PS5 glyphs), `ui/TvMining.kt` = mining and ratings |

Compose (Material 3 on mobile, Compose for TV), Media3 ExoPlayer, Coil, WorkManager. JSON is parsed with
`org.json`.

- Lint: `./gradlew detekt slopCheck` (CI too). detekt's few rules are in `detekt.yml`; old findings in `<module>/detekt-baseline.xml` and `slop.baseline`, which only shrink.
- No comments in `:app` and `:core` `src/main`: the why goes in the commit message. `:lang` and `:mobile` may not gain comments.
- A file is 400 lines at most (`lang/jiten/` exempt); one already over may not grow; no file name ending in a digit.

## License

GPL-3.0 (since v0.23.0; earlier releases were MIT). Includes [hoshidicts](https://github.com/bee-san/hoshidicts)
(GPL-3.0) and a port of Jiten's parser (Apache-2.0).
