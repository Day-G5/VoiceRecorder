# Design Briefs

Visual identity: original. Keep the look simple, flat, and recognizable at small sizes. The record control is the hero. Do not imitate the logos, icons, color schemes, or layouts of any other recorder or audio app. Use only original shapes and the Voice Recorder name.

Suggested palette (draft, to confirm with the brand):
- Primary: #B3261E (record red)
- Dark red for contrast: #7A1914
- Light surface: #F6F3F2
- Accent (use sparingly): #2A7F8E (teal, for waveform and progress)
- Text on light: #1C1514

## 1. Adaptive app icon

Deliverables:
- Store icon: 512 x 512 px PNG, 32-bit, no transparency, no rounded corners (Play applies its own mask).
- Adaptive icon layers for Android: foreground and background, each 432 x 432 px canvas, with the artwork inside the 288 x 288 px safe zone at the center.
- Monochrome layer for themed icons (Android 13+): single-color silhouette of the foreground, 432 x 432 px.

Concept:
- Background layer: solid light surface #F6F3F2, or solid record red #B3261E.
- Foreground layer: a simple original mark, such as a filled circle (the record dot) beside three or four rounded vertical bars of different heights (a waveform). Keep it to 2 to 3 shapes.
- Avoid: generic microphone silhouettes, the common play or record triangle as the only mark, and any shape close to a well-known recorder icon.

Checks:
- Readable at 48 px.
- Works as a single-color monochrome silhouette.
- Passes a test in circle, squircle, and square masks.

## 2. Feature graphic

- Size: 1024 x 500 px, PNG or JPG, no transparency.
- Text: "Voice Recorder" and a short line: "Record voice memos in M4A or lossless WAV."
- Layout: light surface background, the icon mark at left, a stylized waveform across the right side with a red record dot.
- Keep important content away from the edges (at least 40 px margin).
- Do not include Play badges, price text, or claims like "studio quality", "unlimited" or "best recorder."

## 3. Phone screenshots (4 to 6 required, 1080 x 1920 px or 1080 x 2400 px)

Each screenshot should use the real app UI with a caption bar at the top. Captions are short, plain, and accurate.

1. Caption: "Record in M4A or lossless WAV." Screen: the recording screen with the live waveform, timer and format shown.
2. Caption: "Pause and keep going with the screen off." Screen: a paused recording with the notification controls visible at the top.
3. Caption: "Find recordings by name, date or favourite." Screen: the recordings list with search, sort and a few favourites marked.
4. Caption: "Play at 0.5x to 2x. Skip 10 seconds." Screen: the player with the seek bar, speed control and skip buttons.
5. Caption: "Trim, rename and share." Screen: the trim view or the share sheet for a recording.
6. Caption: "Start from the quick settings." Screen: the quick-settings panel with the recording tile, over a plain wallpaper.

Style rules:
- Caption text: dark text on a light surface (#F6F3F2) or white text on record red (#B3261E). Minimum 48 px font on the 1080 px wide canvas.
- Use the same caption position and device frame on all screenshots.
- Use sample recordings only, with neutral names such as "Meeting notes" or "Lecture 1". Do not show real people's voices, names, phone numbers or personal recordings.
- Do not show ads in screenshots.
- Do not show third-party app names, logos, product brands, or competitor comparisons.

## Accessibility notes for all assets

- Text contrast must meet WCAG AA (4.5:1 for body text, 3:1 for large text). Check white on #B3261E and dark red on the light surface.
- Do not rely on color alone to communicate state. For example, a recording or paused state must use an icon or words (for example "Recording" or "Paused"), not only the red dot.
