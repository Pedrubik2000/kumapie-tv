---
name: kumapie
description: Immersion player for Japanese; every subtitle word coloured by what you know. One look on phone, tablet and TV - "Full signal" on OLED black, light blocks, no outlines.
colors:
  ground-black: "#000000"
  text: "#F2F2EF"
  muted: "#8D8D88"
  accent-signal-orange: "#FF7A1A"
  accent-paper: "#EDE5D3"
  accent-signal-pink: "#FF4FA0"
  accent-amber: "#FFB020"
  on-accent: "#000000"
  word-unknown-red: "#FF6B6B"
  word-due-green: "#7CC47F"
  word-mined-blue: "#6FA8FF"
  word-known: "#F2F2EF"
  level-zero-green: "#7CC47F"
  level-one-yellow: "#E8C547"
  level-two-red: "#FF6B6B"
  rating-again: "#FF6B6B"
  rating-hard: "#B9B5C6"
  rating-good: "#7CC47F"
  rating-easy: "#6FA8FF"
  block-5: "rgba(242,242,239,0.05)"
  block-6: "rgba(242,242,239,0.06)"
  block-8: "rgba(242,242,239,0.08)"
  block-10: "rgba(242,242,239,0.10)"
  block-12: "rgba(242,242,239,0.12)"
  block-14: "rgba(242,242,239,0.14)"
  block-16: "rgba(242,242,239,0.16)"
typography:
  ui:
    fontFamily: "Inter"
  numbers:
    fontFamily: "IBM Plex Mono"
  japanese:
    fontFamily: "IBM Plex Sans JP"
  japanese-display:
    fontFamily: "Noto Serif JP"
  label-caps:
    fontFamily: "Oswald"
    fontWeight: 400
    letterSpacing: "0.14em"
    textTransform: "uppercase"
  button-caps:
    fontFamily: "Oswald"
    fontWeight: 500
    letterSpacing: "0.08em"
    textTransform: "uppercase"
rounded:
  all: "0dp"
components:
  button-primary:
    backgroundColor: "{colors.accent-signal-orange}"
    textColor: "{colors.on-accent}"
    typography: "{typography.button-caps}"
  button-secondary:
    backgroundColor: "{colors.block-14}"
    textColor: "{colors.text}"
    typography: "{typography.button-caps}"
  button-text:
    textColor: "{colors.text}"
    typography: "{typography.button-caps}"
  button-disabled:
    backgroundColor: "{colors.block-5}"
    textColor: "{colors.muted}"
  field:
    backgroundColor: "{colors.block-8}"
    textColor: "{colors.text}"
  field-focused:
    backgroundColor: "{colors.block-14}"
  chip:
    backgroundColor: "{colors.block-10}"
    textColor: "{colors.text}"
  chip-selected:
    backgroundColor: "{colors.accent-signal-orange}"
    textColor: "{colors.on-accent}"
  row:
    backgroundColor: "{colors.block-6}"
  switch-track-off:
    backgroundColor: "{colors.block-16}"
  switch-track-on:
    backgroundColor: "{colors.text}"
  progress-track:
    backgroundColor: "{colors.block-12}"
  tv-focus:
    backgroundColor: "{colors.accent-signal-orange}"
    textColor: "{colors.on-accent}"
---

# Design System: kumapie

**The look Pedro picked on 2026-11-30**, option by option, over eleven rounds of mockups. Every kumapie screen on
phone, tablet and TV follows it. Later mockups vary layout and behaviour only, never colours, fonts or component
style (one look per app). The look before it (violet night, bear brown, rounded cards) is retired: `git log -- DESIGN.md`.

**Status: being built on the branch `look`**, TV first (plan 6a in `C:\dojo\code\plans\kumapie_plan.md`): the
foundation, Home + rail and Settings are in; nothing is released.

Every screen drawn in this look (open the HTML, or the PNG in `C:\dojo\state\oficina\files\pia\`):
`C:\dojo\code\plans\mockups\kumapie-whole-app-look\all-phone-1..9.html` (+ `1b`), `all-tablet-1..5.html` (+ `2b`),
`all-tv-1..11.html`; PNGs `kumapie-all-<device>-<n>.png`. Generators: `gen-phone\`, `gen-tablet\`, `gen-tv\` in the
same folder (their CSS is the reference implementation). The brief that led here: `FINAL-LOOK-BRIEF.md`.

## What he decided, in his order

1. **"Full signal" on true black.** His TVs are OLED: the ground is `#000000`, never a dark grey.
2. **One accent, chosen by the user in Settings** (and in setup, step On this device): Signal orange `#FF7A1A` (default), Paper
   `#EDE5D3`, Signal pink `#FF4FA0`, Amber `#FFB020`.
3. **Fonts (picked 2026-12-01, round kumapie-fonts2 B):** Inter (UI), Oswald (caps labels and buttons), IBM Plex Mono
   (numbers and meta lines), Noto Serif JP (big Japanese: Mincho), IBM Plex Sans JP (small Japanese).
4. **Square corners.** Radius 0 everywhere.
5. **Buttons: accent fill.** Primary = solid accent, black text. No white buttons.
6. **Dialogs: no panel.** A true-black band cut off from the dimmed screen by one accent line.
7. **Stats in the accent**, not white.
8. **No outlines: light blocks.** Nothing has a line around it and rows have no dividers.
9. **TV focus = accent fill**, also for a whole focused row (asked 2026-11-30: "right as it is").
10. **One title page.** Opened from Home, Library or Discover it is the same page with the same parts
    ("there should be no difference between both"); on the phone it is the one with episode pictures.
11. **"Main kumapie", never "the PC".**
12. **TV word card: compact and solid**, not a see-through sheet.

He dislikes: white buttons, grey panels, outlines, boxed list rows, stat chips, see-through panels over the video.

## Colors

- **Ground** `#000000`. **Text** `#F2F2EF`. **Muted** `#8D8D88`. No hue in the darks, no large grey areas.
- **Neutral things are the text colour at low opacity on black ("light blocks")**, like printed labels:
  5 % disabled, 6 % rows / tiles / definition blocks, 8 % fields, 10 % chips and segments, 12 % tags / keys /
  progress tracks, 14 % secondary buttons and focused fields, 16 % switch tracks and empty checkboxes.
- **Accent** (default `#FF7A1A`): only on chrome. Primary buttons, the selected segment or chip, the current tab's
  bar + icon + label, progress lines, index numbers (01, 02), small caps labels, count badges, the caret, the one
  edge line of a dialog band, TV focus. Text on the accent is black.
- **Semantic colours are fixed and never used as chrome:** unknown word red `#FF6B6B`, due green `#7CC47F`, mined
  blue `#6FA8FF`, known = text colour; level badges i+0 green, i+1 yellow `#E8C547`, i+2+ red; ratings Again
  `#FF6B6B`, Hard `#B9B5C6`, Good `#7CC47F`, Easy `#6FA8FF`, black text. (Hard is `#8A8696` in the phone code and
  `#B9B5C6` in the TV code today: one value from now on, the lighter one. Pía's call, not asked.) Red is
  otherwise only a real error.

### Named rules

- **The accent never comes near subtitle words.** Word colours carry meaning; the accent is furniture.
- **Changing the accent changes nothing else.** Word, level and rating colours do not move.
- "0 min today" and other big numbers are the text colour. Stats graphics (heatmap in five strengths, 30-day
  bars) are the accent; today's bar is the text colour.

## Typography

Picked 2026-12-01 from four pairings built with learnui.design's font-pairing guide (plain body font first, a
second face only where it adds contrast, one job per face): his C, then "Mincho big, gothic small"
(plans\mockups\kumapie-fonts, kumapie-fonts2).

- **Inter**: all UI words in sentence case: body text, descriptions, long settings lines, English meanings.
- **Oswald**: CAPS only, with letter-spacing: labels and section headings (400, 0.14em), buttons and tab labels
  (500, 0.08em). Never sentence case.
- **IBM Plex Mono**: numbers, counters and meta lines ("Episode 1 · 6 min left", "Line 37 / 323", "12 left · 3 done").
- **Noto Serif JP (Mincho)**: big Japanese: the looked-up headword, titles, and the subtitle line's default. On the
  TV all Japanese is big, so the TV uses it for every Japanese line, meanings included.
- **IBM Plex Sans JP (gothic)**: small Japanese on the phone and tablet (meanings, lists, chips, readings), where a
  Mincho's thin strokes get lost.
- The subtitle line keeps the font the user chose and its own black outline; Noto Serif JP is the default.

## Shapes, depth

Radius 0. No shadows, no glow, no decorative gradients. Art fades into true black with long smooth gradients,
no visible edge or step. Pictures (posters, stills, thumbnails) have no frame.

## Components

- **Buttons.** Primary: accent fill, black caps. Secondary: 14 % block, text-colour caps. Text button: caps, no
  fill. Disabled: 5 % block, muted text, the reason beside it when there is one. One primary per screen or band.
- **Text field.** 8 % block, caps label ABOVE it (never inside, never touching the block or the text above:
  about 5 dp under the label, 28 dp above it). Focused: 14 % block, accent label, accent caret.
- **Segments and chips.** 10 % blocks side by side with a 3 dp gap; selected = accent fill, black text.
  TV genre chips: included = 22 % + accent check, excluded = 5 % struck through, focused = accent.
- **Sort words** (Home rows Watching and Planning on AniList, all devices). One line of caps words (Oswald) between a
  row's heading and its posters, no blocks, no accent: the chosen word in the text colour, the others muted. Phone:
  the line slides sideways. TV: the line is one focus stop above the row; Left / Right moves between words, OK
  chooses; a focused word gets the usual accent fill. The mono line under each poster follows the sort (★ 88, the
  year, "3 left", "12 ep", else "Ep 23 / 49").
- **Switch.** Square. Off: 16 % track, muted knob left. On: full light track, black knob right. The word ON / OFF
  in mono beside it. Never accent.
- **Checkbox / radio.** 16 % square / circle; ticked or selected = full light with a black check / dot.
- **Lists** (settings rows, numbered lists, episode and file lists, menus). No dividers. Many rows: zebra, odd
  rows 6 %. Few rows: 6 % blocks with a small black gap (6 dp on the TV). An ordered list has an accent mono
  index (01, 02, 03). Side menus and the rail are navigation: no tint, the current item keeps an accent bar on
  its edge.
- **Tiles and tags.** Stat tiles 6 % blocks; parts of speech, dictionary names, key hints 10-12 % blocks. Word
  state tags ("new word", "due", "mined") are the word colour as a fill with black text over the picked word,
  coloured text on a 10 % block inside lists.
- **Count badge.** Small accent square, black mono digits.
- **Progress.** Thin accent line on a 12 % track. A slider is the same line with a small light thumb.
- **Current tab** (phone bottom bar, tablet rail, TV rail). Accent bar on its edge, accent icon and label; the
  others muted. No line above or beside the bar.
- **Fade behind a rail.** Where pictures pass under a side rail (tablet Home, TV), one even column of black sits
  behind it from the top of the screen to the bottom: about 97 % behind the icons and labels, the same at every
  height, so no poster under it can be read; past the rail's right edge it thins smoothly to nothing over about
  half a rail width. No line, no step, no box. The hero still reaches the left edge, dimmed by the column.
- **Dialogs, sheets, prompts, snackbars: no box.** Phone and tablet: the lower part of the screen in true black,
  full width, cut off from the screen above (dimmed with a ~80 % black scrim) by ONE accent line; content left
  aligned: title, body, then buttons in a row (text buttons, then the primary). A sheet is the same band with a
  short square grab bar. Snackbar: a black band above the tab bar under one accent line. TV: a dialog is a
  full-width band at the bottom, a prompt or note a band at the top; the Options panel is a black panel on the
  right with the accent line on its left edge. That accent line is the edge of the band, not an outline.
- **Empty state.** A caps line, one sentence, at most one primary button. The only empty Home is "not logged in
  to AniList". There is no "main kumapie offline" state and no Japanese dictionary screen on phone or tablet.
- **New-user Home (desktop, his pick B · Watch first, 2026-12-13; plans/mockups/kumapie-desktop-new-home).** Nothing
  watched and no AniList lists: a hero with one easy show (label EASY TO START · NEW TO JAPANESE, PLAY EPISODE 1,
  ABOUT THIS SHOW), a muted line "Words in the subtitles need a free Jimaku key." with ADD IT, which opens the
  Settings key block in place (its button secondary there), then POPULAR NOW. With AniList and nothing played on
  this PC, the hero is CONTINUE WATCHING with the next aired episode of the first Watching show.
- **Accent picker.** A row of square swatches in setup (On this device step) and in Settings; the chosen one carries a
  black check and its name is marked (phone: light underline; TV: accent caption block).

## Screens that are decided

- **Home (phone).** Hero art from the very top fading into black, small accent label CONTINUE WATCHING, big
  title, mono meta line, progress line, RESUME + EPISODES, one-line stats, then the numbered list.
- **Home (tablet, TV).** Full-width hero art fading left and down, the same hero block, then the row of wide
  cards with index tags; left rail (the tablet's rail has no "+": Add an episode is in More).
- **Home (TV, Netflix style, Pedro 2026-12-08/09).** Top = one full-width picture card (380 dp, no frame, NO shade:
  a full shade cost ~10 ms a frame on the Chromecast). Inside it at the bottom-left: the show's logo (up to 2x,
  soft dark glow) or its title, the facts line on a solid black strip, then the buttons (primary accent; secondary
  solid black, because a 14 % block vanishes on bright art). No eyebrow label. It rotates every 8 s until the first
  key press. Rows (Netflix sizes from his video, 2026-12-09): 150x225 dp posters and a fixed 400x225 wide box at the row's left (picture, logo bottom-left, info under it), 6 dp between cards; hero buttons do not grow on focus; the progress bar sits inside the black facts strip. Motion (2026-12-09): the box and the billboard change picture, logo and info together, never a new logo on an old picture; a 125 ms linear dissolve (Settings › Shows › Fade pictures on Home, on by default, off for slow TVs). Rows never glide: Right moves the row in one frame (D-pad navigation is too frequent to animate; a glide showed as ~4 jerky frames on the Chromecast). Down/Up between the billboard and the rows also land in one frame; each row keeps its box card so the box is there in the first frame, and Up returns to the billboard you left, its picture kept loaded.
- **Title page: ONE page** for a show, whether opened from Home, Library or Discover: art, title, facts line
  (year · score · minutes · genres · difficulty), the play button for the next episode, the AniList entry,
  Fix match, the description, then the episodes as a row of pictures (watched = check tab, next = accent play
  tab, unwatched blurred when "no spoilers" is on), each with where it comes from ("On this device", "Torrentio").
  Per-episode actions (mark watched, delete, other files) are on a long press. Boards: phone 2, tablet 1 and 2b.
  (The TV title page, board 4, already is one page; its "All episodes" list is a second screen.)
- **Discover (phone, tablet).** Pick for me / This or that / Search.
- **Player.** White outlined subtitle text, NO underlines; the picked word sits on a light box with its small
  state tag above it. Phone and tablet word card: a true-black panel, definitions on 6 % blocks, the current
  dictionary tab accent, rating cells in the rating colours.
- **Review** (his pick 2026-12-07, D · Word panel, plans/mockups/kumapie-review-card): picture and sentence on the
  left never move; a 3 dp accent line; a true-black word panel on the right (word big; on the back the kana reading
  with its pitch line, up to 2 patterns, the sentence's meaning, then the numbered senses dim). The target word in
  the sentence is bold in the accent colour, the rest normal weight: the one place the accent touches a subtitle
  word (his words). Ratings stacked in the rating colours, on the TV too. Narrow phones stack it in one column.
- **Episode wait (tablet landscape, his pick C · Side panel, 2026-12-16; target picture
  C:\dojo\work\oficina\bench\gpt\C-design.png).** The real art fills the screen, a little darkened, cropped so the
  faces land in the left two-thirds (`ArtFocus`); WHILE YOU WAIT, title, episode and the current step bottom-left.
  The right third darkens into a see-through shade over the art (no panel edge, never solid black): every step as an
  18 sp label over a thick 10 dp accent bar on a light track, a white check right of a done bar, the real % (download)
  or "~12 s" (the step's usual time) right of the running bar; waiting steps muted with an empty track. Then the
  If you like… pick (96 x 144 poster), no divider. His one see-through panel: over art, not video.

## TV

- **Focus is the accent fill with black text**: the focused button, key, chip, tile, and the WHOLE focused row
  of a list or of Settings (its texts black; a button inside it becomes a 16 % black block; its switch a black
  track). The current-but-not-focused item of a column keeps the accent bar with light text.
- **A focused picture has no outline.** A poster grows about 6 % (downward, so it does not hit the line above),
  its caption becomes an accent block and the other posters dim to 50 %. A wide card grows 5 % and its index tab
  turns accent. A colour swatch grows 15 % and the others dim.
- **Focus never relies on colour alone where "selected" is the light fill.** The Paper accent is almost the
  light colour, so a focused chip or checkbox also carries a 3 dp black bar on its bottom edge, and a focused
  selected chip a black tick before its label. Chips: unselected 10 % block, selected full light with black
  text, focused accent.
- **The accent colour row** (Settings > On this device) is the one row that is not filled when focused:
  it keeps its 6 % block with an accent bar on its left edge so the swatches stay readable; Left / Right
  changes the accent and the whole app recolours at once.
- **Rail.** The current page is an 8 % block with the accent bar and an accent icon; the focused item is the
  accent fill with a black icon. Group menus inside a screen have no tint: accent bar + light text.
- **Keyboard.** No frame; keys 10 % blocks, the OK key 16 %, the focused key accent.
- **Key hints** sit directly on the bottom shade: the key as a 12 % block (16 % black on an accent fill), the
  action beside it.
- **Settings: the same seven sections on phone, tablet, TV and PC** (his picks 2026-12-19: grouping A by activity,
  layout A · Two panes; board plans/mockups/kumapie-settings-layout, picture kumapie-settings-A-real.jpg):
  Watching (Subtitles, Subtitle style, Player, Word colouring) / Looking up words (Dictionaries, Popup, Word audio,
  Hachidori) / Review (Cards, Known words) / Shows (AniList, Home, Library and Discover, Titles) / Video sources
  (Accounts and addons, Subtitle sources, Files) / Sync / On this device (Language and look, Storage, then the
  device's own parts). TV, tablet, PC: the section column on the left (current = accent bar), the whole section
  on the right as one scroll, its parts as accent caps headings. Phone: the list of seven (name + mono summary),
  then one page per section with the same headings. A part with no rows on a device is not shown.
- **Sync is one thing: the main hub** (his words, 2026-11-30: "I only want to sync with the main hub"). The Sync
  category is a status sentence ("Syncing with …", "This TV is the main hub", "Not syncing") and at most "Sync
  now" and "Set up sync (again)"; every choice (find the hub, make this TV the hub, stop syncing) lives behind
  "Set up sync". Words to avoid on screen: peer, pair by address, server.
  "Set up sync" is ONE list (his pick A of four, 2026-11-30): it looks on the Wi-Fi as it opens; hubs and the
  kumapie PC first ("Look again" while there are none), then "Or": "Make this TV the main hub", "Type its
  address"; "Stop syncing" last. The pair code replaces the list, Cancel focused; Cancel keeps the old pairing.
- **Review ratings are the exception to "one accent"** (his words, 2026-11-30: "Exception for the reviewer buttons"):
  after Show, four cells in the rating colours, each with its arrow, and the arrows rate (← Again, ↓ Hard, → Good,
  ↑ Easy) as in the player's rating row; OK replays the audio. The sentence is in his Japanese subtitle font.
- **Word card (player): compact and solid** (his pick D of four, 2026-11-30; board 6). A small true-black card
  anchored just above the picked word, with one accent line on its bottom edge. It never covers the subtitle
  line or its tag, and the video stays visible around it. In the app it must follow the picked word and stay on
  screen at the edges.
  - Closed (about 17 % of the screen, 660 px of 1920 wide): word + reading + state in the word colour, the
    first dictionary's tag and meanings (about 2 lines), then "<next dictionary> · N more meanings · ↓ opens".
  - Open: the card grows upward (900 px wide, bottom edge fixed) and shows every dictionary in full.
  - Keys (his word, 2026-11-30): a short ↓ opens the rest when there is more, a short ↑ at the top closes it;
    hold ↓ stays "Known", hold ↑ "Add to reviews". With nothing more to open, and at the end of the open list,
    ↑ / ↓ change line as before. The state ("new in Anki · looked up 3×") has its own line under the word.
  - Due word: "Did you know it before looking?" and Again ← / Hard ↓ / Good → / Easy ↑ in the rating colours
    inside the card; the bottom bar shows only Back = Cancel.
  - Pictures: `kumapie-all-tv-6.png`; the four options he chose from: `kumapie-comp-tv-wordcard.png`
    (`comp-tv-wordcard.html`; A side panel, B bottom band, C dictionary page, D compact card).

## Words

- English texts are the app's `tr("...")` strings; Spanish menus stay.
- The other kumapie a device sets up from or syncs with is **"main kumapie"** ("Asking the main kumapie…",
  "This TV and the main kumapie", "Use without a main kumapie"), never "the PC".
- Phone setup never offers typing a server address (the QR code or pairing sets everything); the TV may.
- **First setup (his decision 2026-12-20):** the same seven steps on every device, named and ordered like the
  Settings sections: Sync, Watching, Looking up words, Review, Shows, Video sources, On this device, in the side
  list of steps. "Which device is the main one?" is asked once, in Sync. After a copy every step is still shown,
  filled in. Looking up words (dictionaries), Shows (AniList login) and Video sources (one source, plus the Jimaku
  key when streaming) cannot be skipped; every other step has Later. No menu-language step: the device language,
  then the synced one. A permission is asked inside the step that needs it, with one line why.

## Do / Don't

Do: true black; light blocks for everything neutral; one accent line per band; mono for every number; a caps
label above each field; one primary button per screen.

Don't: outlines, borders or hairline dividers; grey panels or cards; rounded corners; white buttons; shadows;
see-through panels over the video; the accent on or near subtitle words; a second accent; stat chips.

## Not settled yet

- Contrast of the 5-16 % blocks was never seen on a real OLED or on the bedroom TV's LCD.
- "Fix match" as a third button on every title page (also for a Discover title) is Pía's reading of "no
  difference"; so is dropping the phone's season chips and "Listen condensed" button from the page itself.
