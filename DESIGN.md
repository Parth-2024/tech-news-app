---
name: TechDawn
description: The usual news app done properly, on a cool pale ground with one clear blue.
colors:
  primary: "#1A5FD0"
  ground: "#F6F8FC"
  card: "#FFFFFF"
  bar: "#E9EEF8"
  selected: "#C5D8FB"
  ink: "#1B1C1F"
  ink-quiet: "#4A4E57"
  dark-ground: "#101318"
  dark-card: "#1B2028"
  dark-primary: "#ABC7FF"
rounded:
  card: 16dp
---

## Overview
Look C, "The usual", chosen by Parth on 2026-12-29. Standard Material 3 parts and an edition that has an end.

## Colors
Blue marks what is selected, saved or can be pressed. Nothing else is coloured, apart from the one-time welcome card. Light and dark schemes live in `ui/Theme.kt`. Every role is set there, because Material's defaults are purple.

## Typography
Roboto on the Material scale. Headlines are titleLarge at 20 sp, medium weight. The story page uses headlineSmall for the headline and bodyLarge for text.

## Layout
16 dp page margins and 12 dp between cards. Content is at most 640 dp wide. From 600 dp the bottom bar becomes a rail.

## Components
Opening screen: the app icon on the ground colour, light or dark like the app. The sun rises from behind the first headline in 0.6 seconds. It covers only the wait for news already on the phone, at most one second, and leaves at once when that is read. Before Android 12 the icon stands still.

News tab: a row of filter chips stays above the list: All, then the topics in that edition. Each edition starts on All, and the chips are hidden when there is only one topic. A star at the end of the row opens Follow. The star is filled and blue when anything is followed.

Follow: a sheet with a field to add a company or product, chips for the names, then topics as tick boxes. Followed names are filled chips with a cross, suggestions are outlined. Stories come in groups: "Names you follow", "Your topics", "More news", with headings only when there is more than one group. A card in the first group says which name it is about, next to its topic.

Evening update: on days when something big happened after the morning, its stories come first under "Evening update", and the morning's stories follow under their usual headings, or "Morning edition" when there are none. On other days nothing shows, not even a note. The widget, search, Past days and "Play all" include it. The headlines button still reads the morning's headlines only.

Past days: a text button beside the date opens a sheet of editions. A past day looks like the latest edition, but the title says "Past day" and Back returns to the latest. Notices never show on a past day.

AI Models tab: for each use, a Paid tab and a Free tab. Each lists up to five models with the cost and overall rank. The choice of tab stays when the use changes. Top three models with no confirmed cost get their own card at the end of Paid. The best open model is at the end of Free. Tapping a model opens a sheet with the cost, who it is for, and the date it was checked.

What changed: under the rank, "Up 2", "Down 1" or "New" in plain ink. No mark means no move. The footer names the older ranking it is compared with. No arrows or colours, because blue only marks what can be pressed.

Prices: after a change, the cost line ends with "Was ₹1,999." for a month. When a page shows something the check can't trust, it ends with "This price may have changed." The model sheet says when the price and the plan's contents were each checked.

Compare models: an outlined "Compare two models" under the list, and "Compare with another model" in a model's sheet, open a page with two columns. Each column starts with a card that names its model; tapping it picks another, listed by maker. Below are cost, what each is best at, and the rank for every use. The better rank is bold, not coloured. A use where neither is ranked is left out, and "Not ranked" is explained.

Playing everything: an outlined "Play all 14 stories, 13 minutes" under the date plays what the list shows, in its order. While it plays, a bar floats above the tabs in place of the headlines button: which story is on (tap to open it), speed, back, pause, next, and a cross to stop. Speed is remembered, and applies only here.

Weekly recap: "Your week in tech" is a page of its own, numbered because the order means importance, without photos. A card on News offers it until it is opened or put away. After that it is the first row in Past days.

Settings: a gear in the top bar of both tabs opens a full page of plain list rows under headings, with no cards or row icons. A row shows its present value below its name. On or off is a switch, one of a few is a dialog with radio buttons, and only the sign-in is a filled button. Without permission to notify, the switches are greyed out under a row with Allow. Delete account is the only red text.

Search: a magnifier in the News top bar opens a page with the field in the bar. Results are text rows grouped by day, with the matching sentence when the headline lacks the word. Older saved stories come last.

Home screen widget: text only, on the app's ground colour. The app name and date stay at the top, and every headline in the edition scrolls below with its topic. It shows the same edition as the News tab, in the same order, and never before the reader's time. A headline opens its story. Anywhere else opens the app.

Listen now: a tonal button with a play icon, on the card's bottom row and under the date on the story page. While its story is on, it becomes play or pause, and restart. One story plays at a time. The topic moves above the headline to make room. Without a recording there is no button and the topic stays on the bottom row. The story page gives the length and says it is read by an AI voice.

Explain simply: an outlined button above the story's text opens a panel with up to five technical words and their plain meanings, in the order they appear. It says AI wrote them. A story without technical words has no button.

Story timeline: "The story so far", on the story page after "Why it matters", only when the story continues an earlier one or was continued later. A thin line with a dot for each story, oldest first, with its day and headline. The present story has the larger dot, a bold headline and "this story". The others are blue, open when tapped, and Back returns.

Ask about this story: on the story page after "Why it matters", a text field with Ask inside it, and two ready questions as outlined chips until something has been asked. Answers stay in one panel below, newest first, each under its question in bold, and the panel says AI wrote them and can be wrong. A failed question stays with its reason and, when it helps, Try again.

Feedback: "Report a problem with this story" is a text button at the end of a story, and "Send feedback" is a row in Settings under About. Both open the same sheet with one field and one filled Send button. What was typed stays if sending fails. Only the owner has "Feedback from readers", a plain list with Remove on each.

Headlines button: a floating "Listen now" in the middle, just above the two tabs, on both of them. It reads only the headlines of the edition on screen, or of the latest one on AI Models. While they are on, it holds play or pause, and restart. It is hidden on Saved, search and the story page, and when there is no recording. Lists end with 96 dp of space so it never hides the last item.

Update notice: the same coloured card as the welcome, at the top of the News list. "Not now" hides it until the next day.

Story card: the publisher's photo, the headline, then a row with the topic, share and the bookmark. Without a photo, the rest stays the same. Tapping it opens the story page: photo with credit, headline, topic and date, full summary, why it matters, a button for every source, and share and the bookmark at the top. The photo grows from the card into the page. Model details and settings open in bottom sheets.

## Do's and Don'ts
- Say when something is old, missing or not checked.
- Never show an unknown price as paid or free.
- Don't add an endless feed or a second accent colour.
