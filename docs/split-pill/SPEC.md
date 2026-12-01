# Aftercast UI: Split Nav Pill and Now Playing Button (Option 2)

For: Grok Build (local coding agent on Daniel's laptop)
App: Aftercast, an AntennaPod fork. Package `app.aftercast`. Repo `mohuddle/aftercast`.
Java package in the tree is still `de.danoeh.antennapod`. Do not rename it.
Target device: Daniel's OnePlus 8T (about 360dp wide, gesture navigation).
Mockup: `mockup.jpg` (same folder as this spec).

How to start: read this spec and the mockup, then work through milestone M0. Do not skip M0.

This is a UI change on the existing Android Views codebase. Stay on Java, XML layouts, Material components, and view binding. Do not rewrite screens in Compose. Do not change signing, flavors, or transcription.

## Shipped in 0.1.14

Daniel approved this layout and asked for it to be published. Where this note and the sections below disagree, this note wins.

- There is no "Now Playing" caption under the circle.
- The nav pill has a 1dp `colorOutlineVariant` stroke, the same border as an idle Up Next card.
- Settings, User interface, Now Playing position (`prefNowPlayingSide`, default `right`) places the circle on the right or the left. The pill takes the other side and stays there when the circle hides.
- List clearance is `now_playing_size + split_chrome_bottom_extra + systemBarInsets.bottom + split_chrome_list_slack`.
- versionName `0.1.14`, versionCode `3120305`.

## 1. Goal

Replace the current cramped bottom chrome with two separate floating controls that never stack and never share one pill:

1. A floating navigation pill on the left, icon-only, with the selected destination in a cyan filled circle.
2. A circular Now Playing button on the right, with episode art and a cyan circular progress ring, and a clear gap between it and the nav pill.

The full-screen audio player stays `AudioPlayerFragment` inside the existing `LockableBottomSheetBehavior`. The open and close transition should still be the bottom sheet sliding up and down. Content scrolls under both floating controls, edge to edge, with enough bottom padding that the last list items are not hidden.

## 2. Non-goals

- Do not restack Now Playing on top of the nav pill.
- Do not collapse the two controls into one row, or shrink them, when the user scrolls. They are already one compact row. Hide-on-scroll is out of scope.
- Do not change the Home carousels (Up Next, Continue listening, Check your classics, Get surprised), the tagline "Download once. Read later.", or the top app bar.
- Do not change the full player's pages (cover, chapters, shownotes, transcript), playback, queue logic, or notification controls, except where the sheet's peek height and chrome visibility have to adapt.
- Do not remove drawer mode. `UserPreferences.isBottomNavigationEnabled()` stays respected.
- Do not introduce Jetpack Compose for this work.
- Do not treat `BottomSheetBehavior.STATE_HIDDEN` as "the mini player is showing." In the current code, `STATE_HIDDEN` stops playback. See section 7.

## 3. Current implementation (what is actually in the repo)

Inspected against GitHub `mohuddle/aftercast` `origin/main` at `1d8d703` (2026-11-04, versionName `0.1.13`, versionCode `3120304`). The UI files below did not change in the two commits after `d1108b6`.

If your local tree already has a later floating "stacked pill" (Now Playing row on top of the nav, collapsing on scroll into one shared pill), do not revert it back to the stock bar just to rebuild. Start from those local files and split them into the two controls this spec describes. If your local tree still matches GitHub, implement the split layout directly. Do not first recreate the stacked pill.

### 3.1 Layout and activity

Phone layout: `app/src/main/res/layout/main.xml`

The root is a vertical `LinearLayout` (`@+id/main_view`) with three children:

1. `DrawerLayout` (`@+id/drawer_layout`) wrapping a `CoordinatorLayout` (`@+id/overview_coordinator_layout`). Inside the coordinator: `main_content_view` (the page) and `audioplayerFragment` (the player sheet, `app:layout_behavior="de.danoeh.antennapod.ui.view.LockableBottomSheetBehavior"`, elevation 8dp, starts `gone`).
2. A full-width `BottomNavigationView` (`@+id/bottomNavigationView`), height 64dp, `labelVisibilityMode="labeled"`, item text style `TextBottomNav` (11sp).
3. `@+id/bottom_padding`, a solid `colorSurfaceContainer` strip whose height is set at runtime to the system bar inset.

Tablet layout: `app/src/main/res/layout-sw720dp/main.xml`. Same bottom nav and padding under a permanent 300dp drawer plus the coordinator. When bottom navigation is enabled, `MainActivity` hides that drawer.

Activity: `app/src/main/java/de/danoeh/antennapod/activity/MainActivity.java`

- `WindowCompat.setDecorFitsSystemWindows(getWindow(), false)` is already on.
- Insets are consumed on `main_view` and applied in `setPlayerVisible()`.
- `MainActivity` constructs `BottomNavigation` around `R.id.bottomNavigationView`. A nav tap collapses the sheet (`STATE_COLLAPSED`) and calls `loadFragment(...)`. Settings from the More popup starts `PreferenceActivity`.
- If `UserPreferences.isBottomNavigationEnabled()` is true (the default), the menu is built and the drawer is locked closed. If false, the view is hidden and the side drawer is used instead.

### 3.2 Bottom navigation

`app/src/main/java/de/danoeh/antennapod/ui/screen/drawer/BottomNavigation.java`

- `buildMenu()` fills the view from `UserPreferences.getVisibleDrawerItemOrder()`, skipping `NavListAdapter.SUBSCRIPTION_LIST_TAG`, then appends a More item (`R.id.bottom_navigation_more`, `R.drawable.dots_vertical`).
- At most 5 items are shown: the first four visible destinations plus More. Default destination order is in `storage/preferences/src/main/res/values/arrays.xml` (`nav_drawer_section_tags`): Home, Queue, Inbox (`NewEpisodesFragment`), Subscriptions, then Episodes, Downloads, History, Favorites, Statistics, Add podcast.
- IDs, icons, and labels live in `app/src/main/java/de/danoeh/antennapod/ui/screen/drawer/NavigationNames.java` and `app/src/main/res/values/ids.xml`.
- Inbox gets a `BadgeDrawable` of the unplayed/new count (`DBReader.getTotalEpisodeCount(new FeedItemFilter(FeedItemFilter.NEW))`), updated on `FeedItemEvent` and `FeedListUpdateEvent`.
- More opens a `ListPopupWindow` via `BottomNavigationMoreAdapter` (`bottom_navigation_more_listitem.xml`) with leftover destinations, "Customize" (`DrawerPreferencesDialog`), and Settings.
- `updateSelectedItem(String tag)` keeps the highlight in sync when a page is opened some other way.

Preference: `UserPreferences.PREF_BOTTOM_NAVIGATION`, default true (`isBottomNavigationEnabled()` / `setBottomNavigationEnabled()`).

### 3.3 Mini player and full player

The full player is `AudioPlayerFragment` (`app/src/main/java/de/danoeh/antennapod/ui/screen/playback/audio/AudioPlayerFragment.java`), inflated from `app/src/main/res/layout/audioplayer_fragment.xml`.

That layout has two layers:

- `@+id/playerFragment` at the top: a `FragmentContainerView` whose height is `@dimen/external_player_height` (64dp, defined in `ui/common/src/main/res/values/dimens.xml`). `AudioPlayerFragment` puts `ExternalPlayerFragment` here. This is the visible mini player when the sheet is collapsed.
- `@+id/playerContent`: the full player (toolbar, `ViewPager2`, seek bubble, controls).

`ExternalPlayerFragment` (`.../playback/audio/ExternalPlayerFragment.java`) and `external_player_fragment.xml` show square-ish cover art, episode title, author, a `PlayButton`, and a 4dp `LinearProgressIndicator`. Wiring:

- Tap on the row expands the sheet (`STATE_EXPANDED`) for audio, or starts the video player activity for video.
- Tap on `PlayButton` pauses or starts playback through `PlaybackService` / `MediaButtonStarter` / Media3, the same way as today.
- `PlaybackPositionEvent` updates the linear progress.
- `PlaybackServiceEvent.SERVICE_SHUT_DOWN`, or no current media from `DBReader.getFeedMedia(...)`, calls `MainActivity.setPlayerVisible(false)`.
- `updateUi()` calls `setPlayerVisible(true)`, loads art with Glide, and for video locks the sheet in `STATE_COLLAPSED` and hides the play button.

Sheet behavior: `app/src/main/java/de/danoeh/antennapod/ui/view/LockableBottomSheetBehavior.java` (extends `ViewPagerBottomSheetBehavior`). Back press: `BottomSheetBackPressedCallback.java`, which collapses the sheet.

`MainActivity.setPlayerVisible(boolean)` is the coupling point:

- Shows or hides `audioplayerFragment`.
- Sets `main_content_view`'s bottom margin to `external_player_height` when visible, otherwise 0. That is why list content does not currently scroll under the mini player.
- Sets peek height to `external_player_height`.
- Sets `setHideable(true)` and `setGestureInsetBottomIgnored(true)`.
- Sizes `bottom_padding` to `systemBarInsets.bottom`.
- When `visible` is false, it sets the sheet to `STATE_COLLAPSED`.

`MainActivity.AntennaPodBottomSheetCallback` is important:

- `STATE_COLLAPSED`: treat as slideOffset 0, disable the back callback.
- `STATE_EXPANDED`: slideOffset 1, enable the back callback.
- `STATE_HIDDEN`: **stops playback**, writes "no media playing", and calls `setPlayerVisible(false)`.
- `onSlide` calls `AudioPlayerFragment.fadePlayerToToolbar(slideOffset)`, which fades the mini-player view out and the full-player toolbar in.

Other `STATE_COLLAPSED` call sites (all mean "close the full player, leave the mini player"): nav item selected, `setPlayerVisible(false)`, `handleNavIntent()` when opening an episode/feed/fragment, `NavDrawerFragment`, `AudioPlayerFragment` toolbar down-arrow and one other close, `MediaPlayerErrorDialog`, and video lock in `ExternalPlayerFragment`. Leave this meaning in place. Do not retarget those calls to `STATE_HIDDEN`.

### 3.4 Other couplings you must update

- Snackbars in `MainActivity.onEventMainThread`: when the sheet is not expanded, the snackbar is anchored to `audioplayerFragment`; when expanded, it may be anchored to `bottomNavigationView`. After this change, anchor to the new chrome container (or the nav pill) so toasts sit above the floating controls.
- `UpNextSection` (`ui/screen/home/sections/UpNextSection.java`) computes a `bottomLimit` from `bottomNavigationView`'s screen Y and then subtracts `external_player_height` if the sheet is visible. Point this at the new chrome so the Home "Up Next" carousel still sizes correctly.
- `FloatingSelectMenu` (`ui/view/FloatingSelectMenu.java`) and the 112dp `floating_select_menu_height` dimen in `app/src/main/res/values/dimens.xml`. Multi-select action bars on Queue, Inbox, Downloads, and Subscriptions need to sit above the new chrome, not under it.
- Instrumented tests: `app/src/androidTest/java/de/test/antennapod/ui/BottomNavigationTest.java` and helpers `EspressoTestUtils.clickBottomNavItem` / `clickBottomNavOverflow`, which click by visible label text inside `R.id.bottomNavigationView`. Icon-only nav will break those clicks until they use ids or content descriptions. Keep the test passing.

### 3.5 Theme tokens to reuse

From `ui/common/src/main/res/values/colors.xml` and `styles.xml`. Teal is the app color.

| Role | Dark | Light |
|---|---|---|
| Page background (`colorSurface`) | `#12141B` `background_darktheme` | `#F4F2ED` `background_light` |
| Pill / elevated surface (`colorSurfaceContainer`) | `#1D2029` `background_elevated_darktheme` | `#E6E1D7` `background_elevated_light` |
| Accent / selected circle / progress ring | `#22B4D8` `accent_dark` (`colorPrimary` in the dark theme) | `#007FA2` `accent_light` |
| Selected-circle icon | white | white |
| Unselected icons and the "Now Playing" caption | `textColorSecondary` | `textColorSecondary` |
| Inbox badge | keep the current `BadgeDrawable` (red, number) | same |

Also honor True Black (`Theme.AntennaPod.TrueBlack`): the page is `#000000`. Give the pill and the circle a slightly lifted surface (the elevated dark color is fine) plus a 1dp outline at 12% white so they do not vanish into the background.

Home already uses `@string/app_name` (debug builds resolve to "Aftercast Debug") and `@string/tagline` ("Download once. Read later.") in `home_fragment.xml`. Leave that alone.

## 4. Target layout

Visual target: `mockup.jpg`. Two floating controls, a visible gap, content scrolling behind them, gesture nav, dark navy page, cyan accent.

### 4.1 Where the chrome lives

Move the bottom chrome out of the vertical `LinearLayout` stack and into `overview_coordinator_layout`, as siblings of `main_content_view` and `audioplayerFragment`.

Suggested structure (phone and `layout-sw720dp`):

- Keep `DrawerLayout` as today (phone). On tablets, keep the existing horizontal split.
- `CoordinatorLayout` fills the window, edge to edge.
- `main_content_view` is `match_parent` with **no** bottom margin reserved for the mini player. Pages add their own bottom padding (section 5).
- `audioplayerFragment` stays the bottom sheet, still `match_parent`, still `LockableBottomSheetBehavior`.
- A new chrome container (a `ConstraintLayout` or horizontal `LinearLayout`), id `@+id/split_chrome`, aligned to the bottom, with padding for the system gesture inset. Elevation 12dp so it draws above the collapsed sheet. It contains:
  - the existing `BottomNavigationView` (`@+id/bottomNavigationView`) on the left, restyled as the pill
  - a new Now Playing control (`@+id/nowPlayingButton`) on the right
- You can drop `@+id/bottom_padding` as a layout-blocking sibling. The gesture inset becomes padding on `split_chrome` instead. If you keep the view, it must be transparent and must not reserve a solid bar across the width.

Z-order: when the sheet is collapsed or hidden, the chrome is tappable. When the sheet is expanding or expanded, the chrome fades out and is not clickable (section 6). Do not let a zero-height peek steal touches from the chrome.

### 4.2 Measurements (dp)

These are for a typical 360dp-wide phone such as the OnePlus 8T. Use dimens resources, not hardcoded pixels.

| Token | Value | Notes |
|---|---|---|
| `split_chrome_side_margin` | 12dp | Left of the pill, right of the circle |
| `split_chrome_gap` | 12dp | Clear gap between pill and circle. Must stay visible. |
| `split_chrome_bottom_extra` | 8dp | Added on top of `systemBarInsets.bottom` |
| `nav_pill_height` | 64dp | Same as today's `BottomNavigationView` |
| `nav_pill_corner_radius` | 32dp | Capsule |
| `nav_pill_horizontal_padding` | 8dp | Inside the pill, around the items |
| `nav_pill_item_min_size` | 48dp | Touch target per item |
| `now_playing_size` | 64dp | Circle diameter, including the ring |
| `now_playing_art_size` | 56dp | Circularly cropped art inside the ring |
| `now_playing_ring_stroke` | 3dp | Cyan progress arc |
| `now_playing_ring_inset` | 2dp | Gap between art and ring |
| `now_playing_label_margin` | 4dp | Caption below the circle |
| `selected_indicator_size` | 40dp | Cyan filled circle behind the selected icon |
| `nav_icon_size` | 24dp | |

Pill width is wrap-content, wide enough for the visible items at 48dp each, plus horizontal padding. With the default five items (Home, Queue, Inbox, Subscriptions, More) that is about 256dp, or about 70% of a 360dp screen, not a rigid 65%. A four-item pill in the mockup is the visual mood. Fitting the 48dp targets and keeping More reachable matters more than hitting 65% exactly.

Arithmetic check on 360dp: 12 + 256 + 12 + 64 + 12 = 356dp. That fits. If a future customize-nav setup has fewer than five icons, the pill shrinks; it does not grow to fill the space, and it does not re-center (section 6.3).

On screens narrower than 340dp, shrink in this order: side margins to 8dp, gap to 8dp, then circle to 56dp with 48dp art. Never shrink a touch target below 48dp.

### 4.3 Nav pill look

- Background: `colorSurfaceContainer` capsule, 8dp elevation, no hairline in dark or light (True Black gets the 1dp 12% outline mentioned above).
- `app:labelVisibilityMode="unlabeled"`. No text under the icons.
- `app:itemRippleColor` and item padding should keep the ripple inside the 48dp target, clipped to the capsule.
- Selected item: cyan filled circle (`colorPrimary`) at 40dp, with a white or `onPrimary` icon. Do not use a filled "pill + label" style, because there is no label.
- Unselected icons: `textColorSecondary`, no background.
- Inbox badge stays, slightly overlapping the inbox icon in the usual Material badge position. Still hidden when the count is 0.
- The pill does not include a Now Playing icon or any playback control.

### 4.4 Now Playing button look

A 64dp circular control, not attached to the pill:

- Circular episode art, loaded the same way `ExternalPlayerFragment` already loads it (Glide, `ImageResourceUtils.getEpisodeListImageLocation`, fallback to the feed image, placeholder `R.color.light_gray`).
- A cyan circular progress ring around the art for playback position (0 to 100), using `colorPrimary`. The unused track is 20% white in dark themes and 20% `ink` in light. The cap is round. Do not put a linear bar anywhere under or on this control.
- A short "Now Playing" caption under the circle, 11sp, `textColorSecondary`, as in the mockup. Mark it `importantForAccessibility="no"` (the button has its own content description). Vertically center the nav pill with the circle, not with the circle-plus-caption. If the caption collides with the OnePlus 8T gesture handle, drop the caption rather than overlapping the inset.
- Playing: art and ring only. No play glyph.
- Paused or prepared: a small play triangle in the center of the art, on a 40% black scrim, so the paused state is obvious. The glyph is a visual indicator, not a separate hit target.
- Buffering, preparing, initializing, or seeking: keep the last art frame and run a small indeterminate spinner on the ring or in the center. Do not hide the control.
- Video: show art, hide the play glyph, and do not toggle playback on tap (section 6.2).

### 4.5 Decision: where More goes

**More stays as the fifth icon in the nav pill.** It is not moved to the top-bar overflow.

Why: Settings, Customize nav, Downloads, History, Favorites, Statistics, and Add podcast are reached from the existing More popup (`showBottomNavigationMorePopup()`). Putting those behind a top-right toolbar overflow would make them worse to reach one-handed on a tall phone. The mockup shows four icons, but the current `BottomNavigation.buildMenu()` already uses the fifth slot for More, and one-handed access wins over matching the mockup's icon count.

Keep the existing More popup, still anchored to the nav pill (anchor gravity end/bottom, as today). The popup contents do not change: leftover destinations, Customize, Settings.

If a user hides destinations in `DrawerPreferencesDialog` so fewer than four remain, still show More as the last icon.

## 5. Content insets and edge-to-edge

The page must visually scroll under and around the floating chrome. That means:

- Do not keep `setPlayerVisible()`'s bottom margin on `main_content_view` equal to `external_player_height`. That margin is what currently prevents scrolling under the mini player.
- Each scrolling surface (Home's `NestedScrollView` in `home_fragment.xml`, the RecyclerViews on Queue, Inbox, Subscriptions, episode lists, and so on) needs bottom padding of:

  `now_playing_size + now_playing_label_margin + caption height + split_chrome_bottom_extra + systemBarInsets.bottom + 12dp`

  When the circle is hidden, keep the same padding. A stable padding avoids content jumping when playback starts or stops.
- Apply the same clearance to `FloatingSelectMenu` so multi-select actions sit above the chrome.
- Update `UpNextSection`'s `bottomLimit` to use `R.id.split_chrome` (or the circle, whichever is lower on screen) instead of `bottomNavigationView` height minus `external_player_height`.
- Left and right system bar insets still apply, as they do today in `setPlayerVisible()`.
- Status bar: keep the current drawing-behind-status-bar behavior. Do not add a new top spacer.

A single helper, for example `MainActivity.getSplitChromeClearance()`, should return that padding so fragments do not each invent a number.

## 6. Behavior and states

### 6.1 Decision: gesture model for the circle

**Tap toggles play/pause. Swipe up or long-press opens the full player.**

Why:

- The control is only 64dp, so it should have one primary tap. A separate play/pause badge on that same circle would recreate the cramped hit targets this change is trying to leave behind.
- Play/pause is the frequent one-handed action while browsing Home or the queue.
- Opening the full player is less frequent and already has a language in this app: the bottom sheet swipes up. Long-press is the backup people (and TalkBack users) can discover.
- The play glyph is visual state only, not its own target.

Details:

- A short tap (audio): the same pause/play path `ExternalPlayerFragment` already uses (`PlaybackService` running and status playing then pause, otherwise `PlaybackServiceStarter`).
- A swipe up that starts on the circle: `sheetBehavior.setState(STATE_EXPANDED)`. Do not also toggle play/pause.
- A long-press: expand the player. Offer a context menu only if you need a "Stop" action (see section 7). Do not expand and also show a menu on the same long-press.
- Video: a tap opens the video player activity, matching `ExternalPlayerFragment`. The sheet stays locked collapsed. Swipe up does nothing while it is locked.
- Clicks must not fall through to the page behind the circle.

### 6.2 Playback states

| Situation | Circle | Nav pill | Sheet |
|---|---|---|---|
| Nothing queued, or player marked not visible | Hidden (section 6.3) | Visible, left-aligned, same width | `audioplayerFragment` gone, locked |
| Queued, paused or prepared | Visible, play glyph on art, ring at current position | Visible, left-aligned | `STATE_COLLAPSED`, peek height 0, not locked |
| Playing | Visible, art + ring, no glyph | Visible, left-aligned | Same |
| Buffering / preparing / initializing / seeking | Visible, spinner, last known ring position | Visible | Same |
| Full player expanded | Hidden (faded out with the slide) | Hidden (faded out with the slide) | `STATE_EXPANDED` |
| Video queued | Visible, art, no play glyph | Visible | Locked in `STATE_COLLAPSED` |
| Landscape | Same layout, tighter margins if needed per section 4.2 | Same | Same |
| IME / keyboard visible | Hide `split_chrome` while the IME is up, show it again when the IME is gone | Same | Do not expand or collapse as a side effect |
| Drawer mode (bottom nav disabled) | Still shown, right-aligned with the usual side margin | Hidden | Same sheet rules |
| Tablet, bottom nav enabled | Same split chrome as the phone | Same | Same |
| Tablet, bottom nav disabled | Circle only, right-aligned | Hidden, permanent drawer stays | Same |

Ring updates come from `PlaybackPositionEvent`, same as the current linear bar: `position / duration * 100`. Ignore invalid times. While dragging the full-player seek bar, the ring may lag until the next event; that is fine. Do not announce every tick (section 8).

### 6.3 Showing and hiding the circle

When nothing is queued (`setPlayerVisible(false)`):

- Animate the circle out: 200ms, fade to 0, scale to 0.8, then `View.GONE`.
- **Do not re-center the nav pill.** It stays left-aligned at the same width. The empty space on the right is acceptable. Re-centering would jump the icons under the user's thumb when playback starts or stops.

When something becomes queued (`setPlayerVisible(true)`) and the sheet is not expanded:

- `View.VISIBLE`, 200ms fade in and scale from 0.8 to 1.

`setPlayerVisible()` should also drive the circle. Keep `ExternalPlayerFragment`'s existing calls, even if its view is hidden, so media loading still flips visibility. If you move that responsibility, every current call site must still work (`SERVICE_SHUT_DOWN`, empty `Maybe` in `loadMediaInfo`, `updateUi`).

### 6.4 Scroll

No extra collapse, shrink, or hide-on-scroll. The stacked design collapsed on scroll because it was too tall. The split chrome is already a single 64dp row.

### 6.5 Full player open and close

Keep `AudioPlayerFragment` and the bottom sheet.

- Peek height becomes 0 (or 1px if a zero peek misbehaves on the installed Material library).
- The resting state while something is queued is still `STATE_COLLAPSED`, not `STATE_HIDDEN`.
- Hide the visual mini player inside the sheet: `R.id.playerFragment` should be `gone` or height 0 so the old title/author/linear bar never shows above the new chrome. You can leave `ExternalPlayerFragment` mounted so it can keep loading media and calling `setPlayerVisible`. Prefer that over a risky rewrite in the first pass. If you do extract a shared helper, keep one source of truth for "what is playing?" and do not drop the video special case.
- As the sheet slides up, fade `split_chrome` out (alpha 1 to 0 over the first 20 to 30% of `slideOffset`) and set it not clickable (`GONE` or `INVISIBLE` plus `importantForAccessibility="no"`) once it is effectively gone. Fade it back in on the way down. Hook this in `AntennaPodBottomSheetCallback.onSlide` or next to `fadePlayerToToolbar`.
- The down arrow on the full player toolbar, system back (`BottomSheetBackPressedCallback`), and a downward fling on the expanded player all return to `STATE_COLLAPSED`, with the circle and nav pill visible again.
- `fadePlayerToToolbar` can keep working on a now-empty `playerFragment`. Do not regress the toolbar fade.

## 7. Sheet risks (read this before changing peek height)

1. **`STATE_HIDDEN` stops playback.** `AntennaPodBottomSheetCallback` calls `clearMediaItems()`, `stop()`, and `PlaybackPreferences.writeNoMediaPlaying()` when the sheet is hidden. Never use `STATE_HIDDEN` to mean "the circle is showing." Leave every current `STATE_COLLAPSED` call site as collapsed.
2. **`setHideable(true)` is dangerous once peek height is 0.** A fling could move a zero-peek sheet from collapsed to hidden and stop the episode. Set `setHideable(false)` for this new chrome. Stopping an episode is done from the full player, the notification, or (optional) a long-press "Stop" on the circle. Do not silently drop the old "swipe the mini player off the screen to stop" gesture without that other path existing.
3. **Peek height and touch dispatch.** A collapsed sheet with elevation 8dp will eat taps if it still occupies the chrome's screen area. Peek height 0 (and `playerFragment` gone) is how the circle and nav stay tappable. Confirm this with a tap on the circle and on Home behind the gap.
4. **`setPlayerVisible(false)` currently forces `STATE_COLLAPSED`.** That is still correct, as long as the fragment is also `GONE` and the circle is hidden.
5. **Snackbar and `UpNextSection` still assume a 64dp peek plus a 64dp nav bar.** Update both or Home and toasts will be wrong.

## 8. Accessibility

- Each nav item keeps a content description from the existing label string (`NavigationNames.getLabel` or `getShortLabel`). TalkBack should say "Home", "Queue", "Inbox, 30 new episodes" (or the real count), "Subscriptions", "More".
- The circle's content description should be a short, stable sentence, for example "Now playing, {episode title}, {playing|paused}, {percent}%". Update it when the episode or play/pause state changes. Do not update it on every `PlaybackPositionEvent` (that would chatter). Update the percent at most every 10% or when play/pause flips, and use `TYPE_WINDOW_CONTENT_CHANGED` sparingly, or set the description without a live announcement.
- TalkBack default action on the circle: play or pause. Add a custom accessibility action "Open player" that expands the sheet. Long-press can map to the same action.
- Minimum 48dp x 48dp touch targets, including More and the circle (64dp meets this).
- Visible focus drawables for keyboard and D-pad, clipped to the capsule and the circle.
- The "Now Playing" caption is decorative (`importantForAccessibility="no"`).
- When the chrome is faded out under the expanded player, it must also leave the accessibility tree.
- Contrast: cyan on the dark pill, and the light-theme accent `#007FA2` on `#E6E1D7`, should stay at or above a reasonable icon contrast. If a badge or glyph fails, add a thin dark or light hairline, do not change the brand colors.

## 9. Animations

Keep them short and boring.

| Event | Motion |
|---|---|
| Circle show / hide | 200ms fade + scale 0.8 to 1, standard accelerate-decelerate |
| Sheet expand / collapse | Existing bottom sheet interpolation. Chrome alpha follows slideOffset as in section 6.5. |
| Selected nav change | The cyan circle moves with the existing Material nav item animation, or a 200ms cross-fade if you custom-draw the indicator |
| Ring progress | Set the arc directly from position events. No extra animation that lags behind the audio |
| Play/pause glyph | 150ms fade |

Do not add springy overshoot. Do not animate the nav pill's X position when the circle hides.

## 10. Theming

Use theme attributes (`?attr/colorSurfaceContainer`, `?attr/colorPrimary`, `?android:attr/textColorSecondary`), not hardcoded dark colors, so light and True Black work without a second layout.

Check, at least once each:

- Dark (the default Aftercast look, and the mockup).
- Light.
- True Black.
- Dynamic color on and off, if the 8T build has that toggle. Brand accents should still be the Aftercast teal, not a wallpaper color, unless the existing theme already follows dynamic primary. Match whatever `Theme.AntennaPod.Dark` / `Theme.AntennaPod.Light` already do. Do not invent a new theme path.

## 11. Suggested files to add or touch

Add:

- `app/src/main/res/layout/now_playing_button.xml`
- `app/src/main/java/de/danoeh/antennapod/ui/screen/playback/NowPlayingButton.java` (or under `ui/view/`)
- `app/src/main/res/drawable/bg_nav_pill.xml` (capsule), plus a ring drawable or a small custom `View` for the circular progress
- Dimens in `ui/common/src/main/res/values/dimens.xml` or `app/src/main/res/values/dimens.xml`

Touch:

- `app/src/main/res/layout/main.xml` and `layout-sw720dp/main.xml`
- `MainActivity.java` (`setPlayerVisible`, inset listener, snackbar anchors, sheet callback `onSlide`)
- `BottomNavigation.java` (unlabeled styling hooks if needed; More stays)
- `AudioPlayerFragment.java` / `audioplayer_fragment.xml` (hide `playerFragment` visually)
- `ExternalPlayerFragment.java` only if you extract shared media-loading; otherwise leave its logic and hide its view
- `UpNextSection.java`
- Fragments or base list layouts that need the new bottom padding (prefer a shared helper over a copy-paste in every file)
- Floating select menu clearance
- `EspressoTestUtils.java` and `BottomNavigationTest.java`

Do not add a second `MainActivity`. Do not fork `LockableBottomSheetBehavior` unless a touch-dispatch bug in the zero-peek state forces it, and if you do, keep the lock behavior for video.

## 12. Milestones

Build with JDK 21, as the README says. Use the `freeDebug` variant so you do not overwrite Daniel's Play closed-test install. Debug application id is `app.aftercast.debug`.

```
./gradlew :app:installFreeDebug
```

If a device is attached (the OnePlus 8T over adb):

```
adb devices
./gradlew :app:installFreeDebug
adb shell am start -n app.aftercast.debug/de.danoeh.antennapod.activity.MainActivity
```

The APK is also at `app/build/outputs/apk/free/debug/`. Confirm the install is `app.aftercast.debug`, not `app.aftercast`.

### M0. Baseline

1. Read this spec and `mockup.jpg`.
2. Confirm whether the local tree still has the stock full-width `BottomNavigationView` plus `ExternalPlayerFragment` peek, or a later stacked pill. Note that in your working notes and start from what is actually there.
3. Install `freeDebug` on the OnePlus 8T and capture a before screenshot of Home with something playing and with nothing playing.
4. Skim the files in section 3 so the class names are familiar.
5. Done when: the current app still builds and the before screenshots exist.

### M1. Floating nav pill only

1. Move `bottomNavigationView` into the coordinator as the left capsule. Icon-only, 64dp tall, 32dp corners, selected cyan circle, Inbox badge, More still the fifth icon and still opens the same popup.
2. Content draws behind it. Add the shared bottom clearance helper and apply it so Home, Queue, Inbox, and Subscriptions can scroll their last items above the pill.
3. Gesture inset is padding on the chrome, not a solid full-width bar.
4. Leave the existing mini player in place for this milestone so playback chrome still works.
5. Verify: `./gradlew :app:installFreeDebug`, open Home, Queue, Inbox, Subscriptions, and More, including Settings and Customize. Rotate to landscape. Toggle light theme.
6. Done when: the pill looks like the left half of the mockup, More still works, and no content is trapped under the pill.

### M2. Circular Now Playing button

1. Add `NowPlayingButton` to the right of the pill with the 12dp gap, art, ring, play-glyph-when-paused, and optional caption.
2. Hide the visual `ExternalPlayerFragment` / `playerFragment`. Set peek height to 0. Keep `STATE_COLLAPSED` as the resting state. Set `setHideable(false)`.
3. Wire show/hide, play/pause, progress, buffering, and video behavior as in section 6.
4. Do not re-center the pill when the circle hides.
5. Verify on the 8T: play, pause, skip from the notification (ring and art should follow), clear the queue or stop so the circle leaves, start a new episode so it returns, tap vs swipe up vs long-press.
6. Done when: the two controls match the mockup's structure, the old mini-player bar is gone, and playback does not stop when you close the full player.

### M3. Sheet, insets, and the remaining couplings

1. Fade and hide `split_chrome` while the full player is expanded. Restore it on collapse. Back and the toolbar down-arrow still close the player.
2. Fix snackbar anchors, `UpNextSection` height, and `FloatingSelectMenu` clearance.
3. IME hides the chrome and restores it. Drawer mode hides the pill and keeps the circle. Tablet layout uses the same chrome when bottom nav is on.
4. Verify light theme, True Black, landscape, and a multi-select on Queue.
5. Done when: no stale peek height, no controls drawn on top of the full player, and no jumps in Home's Up Next carousel.

### M4. Accessibility, tests, polish

1. Content descriptions, TalkBack actions, 48dp targets, reduced progress announcements.
2. Update `clickBottomNavItem` and `clickBottomNavOverflow` so `BottomNavigationTest` passes without visible labels. Run that test if the 8T or an emulator can run instrumented tests. If you cannot run instrumented tests, say so and still make the compile-safe edits.
3. Walk the manual checklist in section 14 on the OnePlus 8T.
4. Done when: the checklist passes and you can summarize leftovers, if any, in a short note to Daniel.

## 13. Acceptance criteria

- Home, Queue, Inbox, and Subscriptions are reached from a left floating capsule. Icons only. The selected item uses a cyan filled circle. Inbox shows a count badge when there are new episodes.
- More is the fifth icon and opens the existing popup (leftover destinations, Customize, Settings).
- Now Playing is a separate 64dp circle on the right with a visible gap. It shows circular art and a cyan progress ring. It is not stacked on the pill and not inside the pill.
- Tap on the circle toggles play/pause. Swipe up or long-press opens the full `AudioPlayerFragment`. Closing the full player returns to the circle, and the episode is still playing or still paused as it was.
- With nothing queued, the circle is gone and the nav pill is still left-aligned at the same width.
- Content scrolls under the chrome. The last item of a list can be scrolled fully above it. The page is edge to edge, including above the gesture inset.
- The old 64dp mini-player row (cover, title, author, triangular play button, linear progress) is not visible.
- Light and dark both look finished. True Black still shows the chrome.
- TalkBack can play/pause, open the player, and name each nav destination. Targets are at least 48dp.
- `app.aftercast.debug` is what you installed. The Play-store test build (`app.aftercast`) was not overwritten.
- `BottomNavigationTest` is updated for icon-only items.

## 14. Manual test checklist (OnePlus 8T, gesture nav)

Do these on `app.aftercast.debug`.

- [ ] Fresh launch, nothing queued: only the left nav pill, not centered, no empty circle outline.
- [ ] Start an episode from Home: the circle fades in on the right with art and a ring. The pill does not move.
- [ ] Tap the circle: playback pauses and the play glyph appears. Tap again: it resumes and the glyph leaves.
- [ ] Swipe up on the circle: the full player opens. The chrome is gone. Playback does not toggle as a side effect.
- [ ] Long-press the circle: the full player opens.
- [ ] Close the full player with the down arrow and with system back: chrome returns, playback state unchanged.
- [ ] Drag the full-player seek bar: after you release, the ring matches the new position.
- [ ] Let the episode play for a bit: the ring advances. TalkBack does not announce every second.
- [ ] Stop or clear playback: the circle fades out, pill stays left-aligned.
- [ ] Inbox badge shows a real count and opens Inbox.
- [ ] More opens the popup. Settings opens. Customize nav still works. After a customize, the pill still fits and still has 48dp targets.
- [ ] Scroll Home, Queue, and a long Subscriptions list: last items can sit clear of the chrome. No collapse animation on scroll.
- [ ] Multi-select an episode on Queue: the action menu is not hidden under the chrome.
- [ ] A snackbar (for example a download or a "marked as played" message) sits above the chrome, not under it.
- [ ] Open Search or any screen with a keyboard: the chrome does not cover the focused field or the IME.
- [ ] Rotate to landscape and back.
- [ ] Switch to the light theme and to True Black, then back to dark.
- [ ] If you can toggle "Bottom navigation" off in UI settings: the side drawer returns, the pill is gone, and the circle still works.
- [ ] TalkBack: each nav icon is named, Inbox includes the count, the circle announces play/pause without flooding, and "Open player" is available.
- [ ] Video episode, if you have one: tap opens the video activity, the sheet does not expand.

## 15. Open questions

These are already decided for this pass. Change them only if Daniel says so.

1. More is the fifth icon, not a top-bar overflow item. The pill may be a little wider than the 65% mockup so the targets stay 48dp.
2. Tap on the circle plays or pauses. Swipe up or long-press opens the player. If you would rather have tap-to-open and a separate play/pause badge, say so; that is a small change, but only after this version is on the phone.
3. The "Now Playing" caption can be dropped if it hits the gesture handle on the 8T.
4. Swiping the old mini player off the screen to stop playback goes away, because peek height 0 plus `STATE_HIDDEN` would make it too easy to stop an episode by accident. Stop from the full player, the notification, or an optional long-press "Stop".

If your local tree already has a stacked-pill implementation with different file names, map the sections above onto those files and still follow the decisions, measurements, and sheet rules.
