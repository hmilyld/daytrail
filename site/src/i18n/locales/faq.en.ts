import type { FaqCopy } from "../types";

export const faqEn: FaqCopy = {
  metaTitle: "FAQ — DayTrail",
  metaDescription:
    "Common questions about DayTrail: privacy, battery use, building it yourself, and the web viewer.",
  kicker: "Frequently asked questions",
  title: "A few things you may want to ask first.",
  lead: "Privacy, battery, building and the web viewer, grouped by topic. The Android app interface is currently Chinese-only, so menu labels below are quoted in Chinese with an English gloss.",
  tocLabel: "On this page",
  groups: [
    {
      title: "Privacy & data",
      items: [
        {
          id: "data-leaves",
          question: "Does my location data ever leave the phone?",
          answer: [
            "No. DayTrail has no account and no self-hosted server. The app never uploads your routes, stays or places.",
            "The network is used in just a few places: the AMap SDK fetching map tiles; AMap's web service receiving coordinates when you tap 补全路线 (Snap to roads) or 补全名称 (Fill in names); reading the release manifest on GitHub for update checks; and quick push messages you send yourself. There is no telemetry or analytics reporting.",
            "Backup files go into whichever folder you choose through the system file picker. If that folder syncs to cloud storage, the backup syncs there too.",
          ],
        },
        {
          id: "new-phone",
          question: "How do I move my data to a new phone or after reinstalling?",
          answer: [
            "Make a full backup on the old phone, copy the backup zip to the new phone, then choose 从备份恢复 (Restore from backup) in 我的 → 数据与隐私 (Me → Data & privacy). Reopen the app after restoring for it to take effect.",
            "With automatic backup enabled, copies are written to a folder you choose (for example Downloads/DayTrail). The files survive uninstalling or switching phones — install again, grant the folder permission again, and they are there. Push endpoints, theme and other device preferences are not part of a backup and need to be set again.",
          ],
        },
        {
          id: "delete-data",
          question: "How do I permanently delete my data?",
          answer: [
            "Choose 清除全部数据 (Clear all data) in 我的 → 数据与隐私 (Me → Data & privacy). The app wipes the on-device database; this cannot be undone.",
            "GeoJSON, GPX or backup zip files you already exported elsewhere are outside the app's reach and need to be deleted by you. The same goes for location messages you have already sent.",
            "Withdrawing consent in 我的 → 数据与隐私 → 隐私与合规 (Me → Data & privacy → Privacy & compliance) stops recording immediately and returns to onboarding, but it does not delete data that was already recorded.",
          ],
        },
        {
          id: "export-format",
          question: "What formats can I export, and can other tools read them?",
          answer: [
            "GeoJSON and GPX, for everything, the last 7 days, this month or a custom date range. Routes and stays are included with timestamps and location accuracy.",
            "Coordinates convert to the international WGS-84 standard on export. Files of the same format can be imported back into DayTrail and merge into their matching days.",
          ],
        },
      ],
    },
    {
      title: "Recording & battery",
      items: [
        {
          id: "battery-wifi",
          question: "Does background recording drain the battery? Why does it stop on Wi-Fi?",
          answer: [
            "The sampling interval follows your average speed: on the default saver preset that is roughly 1 minute driving, 2 minutes walking and 10 minutes still. The intervals of all three presets can be edited, and you can add your own modes. After long enough still, it sleeps at one point per hour and wakes on the significant-motion sensor to grab a point right away.",
            "Connected to Wi-Fi, sampling parks completely: no location registration and no motion sensor — indoors at home or work, positioning would mostly be drift. After Wi-Fi disconnects and stays stable for 60 seconds, one probe checks whether you really went out before sampling resumes.",
          ],
        },
        {
          id: "no-map",
          question: "Why is the map not showing on my device?",
          answer: [
            "The AMap SDK ships ARM native libraries only. On x86_64 emulators the map cannot render, so the app shows an explanation instead of a black screen.",
            "Recording, stay detection, statistics, export and backup do not depend on map rendering and keep working on an emulator. Install on an ARM phone and the map works normally.",
          ],
        },
        {
          id: "gaps",
          question: "Why does my route have gaps, straight lines or spikes?",
          answer: [
            "On the default saver preset samples are minutes apart, so a straight line between neighbours is expected. In a train tunnel, underground car park or weak indoor signal there may be no usable fix for a long stretch.",
            "Points with accuracy worse than 200 m are dropped, and real gaps are split where the time gap exceeds 10 minutes and the displacement exceeds 2 km. Stays snap to a single anchor instead of drawing a drifting zig-zag.",
            "If the line still does not follow the road, tap 补全路线 (Snap to roads) on driving stretches, or drag, add and delete points in the day detail view. Manual edits only change what is drawn — raw points, distance and exports stay untouched.",
          ],
        },
      ],
    },
    {
      title: "Building & updates",
      items: [
        {
          id: "why-build",
          question: "Why do you recommend building your own? Can't I just install a release?",
          answer: [
            "You can, but every install would share one AMap key. As usage adds up it gets rate-limited or starts costing money — and then maps stop working well for everyone.",
            "Building your own lets you use your own package name, app name, icon colours and AMap key, made for your phone alone. The project is open source under the MIT licence on GitHub.",
          ],
        },
        {
          id: "build-skill",
          question: "Can I build it without knowing how to code? Does it cost anything?",
          answer: [
            "No coding needed. On Windows and macOS a one-click wizard asks for a name, generates the package id and signing key, prints the card to paste into the AMap console, then builds the APK (it skips the build when the key is missing and picks up again once you add it).",
            "You can also paste a short prompt from the project into an AI that can operate your computer. No GitHub account and no commands to understand. The app itself is free; the free quota for individual AMap developers follows AMap's open platform terms.",
          ],
        },
      ],
    },
    {
      title: "Web viewer",
      items: [
        {
          id: "web-upload",
          question: "Does the web viewer upload my backup?",
          answer: [
            "No. The web viewer is a static site with no account, no login and no upload button. Your backup zip is read inside your browser; the server only delivers the page.",
            "The only outbound request is an optional basemap: off by default, and tiles are fetched only if you enter your own AMap key. For an even stricter setup, save the page locally or host it yourself.",
            "The web viewer lives at web.daytrail.hmilyld.com.",
          ],
        },
      ],
    },
  ],
  help: {
    title: "Still have a question?",
    body: "Open an issue on GitHub with the version number and steps to reproduce. For anything sensitive, use the private security advisory channel — do not post tracks or backup files publicly.",
    cta: "Open an issue on GitHub",
    securityCta: "Report a security issue",
  },
};
