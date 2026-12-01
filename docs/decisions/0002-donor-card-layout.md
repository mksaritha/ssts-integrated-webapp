# 0002 -- Donor card layout: measurements and history

Rule location: `AGENTS.md` -> `### Donors and donations`. The normative rules
(the `clamp()` values, the 204px floor, the `photo + 118px` coupling, centring
both panels, no `margin-top`) are stated there with their budgets; this file
holds the measurements and history behind them. `donors.css` is the only
stylesheet that touches `.donor-card`.

## Why the card height is fluid rather than fixed

`clamp(204px, calc((100vh - 226px) / 3), 252px)`.

252px x 3 does not fit a 15" MacBook, where a real browser viewport is only
~800px tall: header (96) + heading (~110) + hero padding leaves ~570px for the
column, and 3 x 252 + 72 overflowed it by ~325px, so the entire first screen
was cut off. The formula hits 252px at exactly `100vh = 976`, the 1512x982
default-scaled setting, so **large displays are byte-for-byte unchanged** and
the card only shrinks below that. It shrinks on short screens and can never
grow, so it is stable against macOS display scaling rather than at the mercy of
it.

Measured at 800px: card 204, column 711px, first screen still ~181px past the
fold -- the user was shown that 3 cards cannot fully fit and chose the 204px
floor over a 2-card window. Do not close that remaining gap by shrinking the
card further.

## Asymmetric line clamps: the measurement behind them

Of the nine seeded donors, eight taglines fit one line but ONE -- "Human
resources consulting services", 35 characters -- needs two. So the name gets
`-webkit-line-clamp: 1` and the tagline gets 2. Clamping the tagline to one line
to "save" 19px would ellipsis a real sponsor's text; budgeting a two-line NAME
as well reserves 20px that no current donor uses and pushes 3 x 288 to 962px,
which is taller than the hero slider it sits beside.

The eight one-line donors leave ~20px unused inside `.donor-info`; with
`align-content: start` that dumped all of it at the bottom as a visible hole
below the link. Centring splits it ~10px above the name and ~10px below the
link, so a short card reads as padded rather than as one with a gap in it.

## Panel centring: the measurements

`hero-full.css` gives `.hero-slider` a **definite** height
(`min(calc(75vh - 105px), 640px)`), and a definite height makes
`align-self: stretch` a **no-op** -- so a stretched slider silently sits at the
TOP of the flex line. Meanwhile `.donor-cards` is the tallest item and
therefore defines the line height and trivially fills it. The two centres then
differ by half the height difference: measured **+142.7px** at 1440x900 and
**+192.2px** at 1366x768. Centring BOTH panels fixes it to exactly 0 at
1280/1366/1440/1920 wide.

An earlier revision had `margin-top: -40px` on `.donor-cards`, which pushed the
panel up by hand to fake the alignment. It is gone; do not reintroduce it,
because it silently re-breaks the moment the card height changes.

## The hardcoded-carousel history

The donor carousel used to be HARDCODED TWICE in `index.html`: three static
server-rendered cards AND a separate JS block rotating nine hardcoded donor
objects with dead `example.com` links. Both are gone;
`static/js/donor-carousel.js` now does the rotation, fed by the server data in
`window.__SSTS_DONORS`. The "Visit website" links the current cards carry were
a regression fix over that old block, not a new feature.
