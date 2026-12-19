import type { LandingCopy } from "../types";

export const landingEn: LandingCopy = {
  share: {
    ogSummary: "A local-first track recorder for Android. No account, no server — the app never uploads your data.",
    ogTags: ["Android 12+", "MIT licensed", "Local-first", "No account"],
  },
  metaTitle: "DayTrail — The road you walk stays with you",
  metaDescription:
    "DayTrail is a local-first personal track recorder for Android. It logs where you go on a battery-aware rhythm and sorts each day into routes, stays and trips — no account, no server, and the app never uploads your data.",
  hero: {
    pill: "Records locally · Offline-first",
    titleLine1: "The road you walk,",
    titleLine2: "stays with you.",
    lede: "DayTrail is a local-first track recorder for Android. It quietly logs where you go, then sorts each day into routes, stays and trips — no account, no server, and records stay on this phone. Where exports and backups go is up to you.",
    ctaPrimary: "Get DayTrail",
    ctaSecondary: "How to build your own",
    fine: (version) => `Android 12+ · MIT licensed · Currently ${version}`,
    phoneAria:
      "DayTrail Today screen mock-up: an active route on the map, 12.4 km travelled, 1 h 26 m recorded, 3 stays, and today's trip list",
  },
  screens: {
    kicker: "A look inside",
    title: "See what it looks like on the phone first.",
    lead: "From the first permission screen to daily routes, stays and a year in rings — eight key screens, all in one strip.",
    note: "Redrawn illustrations of the current version, not device captures. The map is an illustrative basemap and all sample data is fictional.",
    items: [
      { id: "onboarding", label: "Onboarding", alt: "DayTrail interface illustration: permissions and privacy consent" },
      { id: "today", label: "Today", alt: "DayTrail interface illustration: today's map, metrics and timeline" },
      { id: "history", label: "History", alt: "DayTrail interface illustration: monthly heat calendar and daily records" },
      { id: "overview", label: "Overview", alt: "DayTrail interface illustration: summary numbers, year ring and distance trend" },
      { id: "day-detail", label: "Day detail", alt: "DayTrail interface illustration: day map, timeline and a data gap" },
      { id: "places", label: "Places", alt: "DayTrail interface illustration: place list with Home and Work roles" },
      { id: "settings", label: "Me", alt: "DayTrail interface illustration: the Me screen with four settings groups" },
      { id: "privacy", label: "Privacy", alt: "DayTrail interface illustration: privacy policy summary dialog" },
    ],
  },
  phone: {
    time: "07:52",
    net: "5G · 84%",
    title: "DayTrail",
    date: "Thu, Dec 17",
    recording: "Recording",
    mapTag: "Saver",
    mapAria: "Illustrative map: a route running from south-west to north-east, with the current position at its end",
    metrics: { distance: "km distance", duration: "duration", stays: "stays" },
    tripsTitle: "Today's trips",
    trips: [
      { time: "07:42", name: "Home → Office", km: "8.6 km" },
      { time: "12:05", name: "Office → Lunch", km: "1.2 km" },
    ],
    pause: "Pause",
    stop: "End",
  },
  facts: [
    { title: "No account", sub: "Record the moment you open it" },
    { title: "No self-hosted server", sub: "The app never uploads your data" },
    { title: "On-device only", sub: "Export and take it with you" },
    { title: "MIT licensed", sub: "Open source · build it yourself" },
  ],
  privacy: {
    kicker: "What touches the network",
    titleLine1: "It does go online,",
    titleLine2: "only where we say it does.",
    p1: "DayTrail has no cloud. These are the only places the network is used, and most of them happen only when you ask. None of them is labelled “to improve our product”.",
    p2: "Your location history is sensitive personal information under China's PIPL. Our answer is simple: the app never sends it anywhere on its own.",
    rows: [
      {
        title: "Routes, stays, places",
        desc: "The app never uploads them. Export them before you uninstall or clear app data.",
        tag: "Never uploaded",
        tone: "never",
      },
      {
        title: "Backup files",
        desc: "Written into the folder you pick in the system file picker. If that folder syncs to cloud storage, the backup syncs there too.",
        tag: "Your choice",
        tone: "warm",
      },
      {
        title: "Map tiles",
        desc: "Requested by the AMap SDK while drawing the map, just like any map app.",
        tag: "Map",
      },
      {
        title: "Route correction",
        desc: "Only when you tap 补全路线 (Snap to roads): the coordinates of that stretch go to AMap's web service.",
        tag: "On demand",
        tone: "warm",
      },
      {
        title: "Place names",
        desc: "When you create a place or tap 补全名称 (Fill in names): one coordinate in, a name and district back.",
        tag: "On demand",
        tone: "warm",
      },
      {
        title: "Update check",
        desc: "Reads the release manifest on GitHub. A downloaded APK is verified by SHA-256 and signature before the system installer sees it.",
        tag: "Version",
      },
      {
        title: "Quick push",
        desc: "Only when you tap send: one location message goes to your own Bark, ntfy or webhook endpoint. Keys never enter backups.",
        tag: "You start it",
      },
    ],
  },
  tempo: {
    kicker: "Sampling presets",
    titleLine1: "Battery saver is not about recording less.",
    titleLine2: "It is knowing when to record.",
    lead: "The interval follows your average speed: more points when you move fast, fewer when you stop. Switch presets below and the beat chart shows exactly how often a point is recorded. These three are the defaults — in the app every preset can be edited or you can add your own modes.",
    groupLabel: "Choose a sampling preset",
    tiers: [
      {
        key: "saver",
        button: "Saver",
        label: "Saver preset",
        note: "The default. After 60 minutes still, recording sleeps at one point per hour — 15 minutes inside a known place.",
        rows: [
          { label: "Driving", stepMin: 1, duration: "1 min" },
          { label: "Walking", stepMin: 2, duration: "2 min" },
          { label: "Still", stepMin: 10, duration: "10 min" },
        ],
      },
      {
        key: "balanced",
        button: "Balanced",
        label: "Balanced preset",
        note: "A point every 5 minutes while still. For days of stop-and-go without paying too much battery.",
        rows: [
          { label: "Driving", stepMin: 1, duration: "1 min" },
          { label: "Walking", stepMin: 1, duration: "1 min" },
          { label: "Still", stepMin: 5, duration: "5 min" },
        ],
      },
      {
        key: "high",
        button: "High precision",
        label: "High precision preset",
        note: "Driving and walking drop to 30 seconds, still to 2 minutes. Finer routes, more battery.",
        rows: [
          { label: "Driving", stepMin: 0.5, duration: "30 sec" },
          { label: "Walking", stepMin: 0.5, duration: "30 sec" },
          { label: "Still", stepMin: 2, duration: "2 min" },
        ],
      },
    ],
    ticks: [
      "Connect to Wi-Fi and sampling parks completely: location and motion sensors are unregistered, then one probe checks whether you really left.",
      "After long enough still, it sleeps and wakes on the significant-motion sensor, grabbing a point at once instead of keeping GPS busy.",
      "Points with accuracy worse than 200 m are dropped, so drift never draws a fake route.",
    ],
    instrumentHead: "How often a point is recorded",
    instrumentFootLeft: "Asleep after 60 min still · then one point an hour",
    instrumentFootRight: "15 min is enough inside a known place",
  },
  review: {
    kicker: "Looking back",
    titleLine1: "Keep going long enough,",
    titleLine2: "and your days grow rings.",
    lead: "Not a cold logbook. The overview lays out all time, one year, a quarter or the last 90 days in a way you can read at a glance.",
    ring: {
      year: "2026",
      dayUnit: " days",
      subLabel: (km) => `logged · ${km} km`,
      caption: (days, km) =>
        `Illustrative ring: ${days} active days, about ${km} km. One bar per day, read from the outside inward; bar length is graded by the square root of that day's sample count.`,
      aria: (days, km) =>
        `Illustrative year ring: ${days} active days, about ${km} km. One bar per day, read from the outside inward, with bar length graded by the square root of that day's sample count.`,
    },
    items: [
      {
        title: "Year ring",
        desc: "One ring per year, one bar per day. With only one year of data it becomes a monthly arc; under 30 days it does not force a ring.",
      },
      {
        title: "Distance trend",
        desc: "See how far you went across months and years. Days without records stay blank — never padded with zeros or guesses.",
      },
      {
        title: "Frequent places",
        desc: "Stays longer than 8 minutes become places. Rename, merge, or mark them as Home and Work.",
      },
      {
        title: "Cities visited",
        desc: "Province, city and county folded into three levels. Only places you actually stayed count — passing through does not.",
      },
      {
        title: "Time of travel",
        desc: "A 24-hour histogram drawn from raw points shows when you are most often on the road.",
      },
    ],
  },
  data: {
    kicker: "Your data & the web viewer",
    titleLine1: "Take it with you,",
    titleLine2: "whenever you want.",
    lead: "When your data lives in an ordinary folder, it is yours. New phone, lost phone, or one day you stop using it — there is always a way out.",
    cardTitle: "Export · Backup · Restore",
    rows: [
      {
        k: "Export",
        v: "GeoJSON or GPX for everything, the last 7 days, this month or a custom range; coordinates convert back to WGS-84 on the way out.",
      },
      {
        k: "Backup",
        v: "A full zip on demand, or automatic copies every day, 3 days, week or two weeks into a folder you pick — keeping only the newest few.",
      },
      {
        k: "Import",
        v: "Merge files of the same format into their days in one transaction, so a failure never leaves half the data behind.",
      },
      {
        k: "Restore",
        v: "After a switch, restore the database and settings verbatim from a backup zip. Backups go through system-level folder access, so they survive uninstalling the app.",
      },
    ],
    browser: {
      url: "web.daytrail.hmilyld.com",
      dropTitle: "Drop the backup zip exported from your phone",
      dropSub: "Opened right in your browser. Nothing is uploaded.",
      chips: ["Route replay", "Overlay the whole span", "Stats by place", "Works offline"],
      aria: "DayTrail web viewer mock-up: drop a backup exported from the phone to replay routes, overlay a whole span and see stats by place",
    },
    microBefore:
      "The phone records on the go; the computer is for looking back. The web viewer has no account, no login, and no “upload” button — the server only delivers the page. Open it at ",
    microUrl: "web.daytrail.hmilyld.com",
    microAfter: ".",
  },
  more: {
    kicker: "Details made for the long run",
    title: "More than a map that draws lines.",
    items: [
      {
        title: "Trip merging",
        desc: "Consecutive days of travel merge into one trip, even across midnight, with a multi-day map and a daily summary.",
      },
      {
        title: "Places, Home and Work",
        desc: "Stays cluster into places automatically. Rename, merge or fill in names; mark a place as Home or Work and push messages can work out distance and ETA.",
      },
      {
        title: "Fine-tune the drawing",
        desc: "Drag vertices, add a point or remove one. Only the line on the map changes — raw points, statistics and exports stay untouched.",
      },
      {
        title: "Quick “made it” push",
        desc: "Send your location, distance from home, ETA and a map link to your own Bark, ntfy or webhook with one tap. Channel secrets stay out of backups.",
      },
      {
        title: "Diagnostic log",
        desc: "State changes only, never coordinates. Kept for 7 days and exportable when you need to ask “why no points today?”.",
      },
      {
        title: "Clean updates",
        desc: "Reads the release manifest from GitHub, verifies the APK by SHA-256 and signature, then hands it to the system installer.",
      },
    ],
  },
  get: {
    kicker: "Get & build",
    titleLine1: "The recommended way",
    titleLine2: "is to build your own.",
    paragraph:
      "When everyone installs the same prebuilt APK, everyone shares one AMap key — usage stacks up until it is rate-limited or starts costing money. Building your own takes a few extra steps and gets you a key that is only yours, plus a name and colours you can change.",
    primary: "Get it on GitHub",
    secondary: "Build guide",
    fine: (version) => `Android 12+ · ${version} · MIT licensed · Source on GitHub`,
    steps: [
      {
        title: "One-click wizard",
        desc: "Double-click on Windows or macOS: rename the app, generate your package id and release signing key, print the card to paste into the AMap console, then build the APK.",
      },
      {
        title: "AI prompt",
        desc: "Copy a short prompt to an AI that can operate your computer. No GitHub account and no commands to understand.",
      },
      {
        title: "Manual Gradle",
        desc: "If you know your way around Gradle, follow the doc: package id, signing, AMap keys, then run the verification script.",
      },
    ],
  },
};
