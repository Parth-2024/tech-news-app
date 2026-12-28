---
name: Tech News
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
Look C, "The usual", chosen by Parth on 2026-12-29. Standard Material 3 parts, no photos, and an edition that has an end.

## Colors
Blue marks what is selected, saved or can be pressed. Nothing else is coloured, apart from the one-time welcome card. Light and dark schemes live in `ui/Theme.kt`. Every role is set there, because Material's defaults are purple.

## Typography
Roboto on the Material scale. Headlines are titleLarge at 20 sp, medium weight. Summaries are bodyLarge. "Why it matters" is bodyMedium in the quiet ink.

## Layout
16 dp page margins and 12 dp between cards. Content is at most 640 dp wide. From 600 dp the bottom bar becomes a rail.

## Components
Story card: headline, summary, why it matters, then "Read at <source>", the topic and the bookmark. Details and settings open in bottom sheets.

## Do's and Don'ts
- Say when something is old, missing or not checked.
- Never show an unknown price as paid or free.
- Don't add an endless feed, a photo or a second accent colour.
