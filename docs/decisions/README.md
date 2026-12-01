# Decision records

Dated incident histories and measurement forensics moved out of `AGENTS.md` so
that file stays a rule-first reference. **Every rule still lives in AGENTS.md**;
these files hold the full "what happened, on which day, and what we measured"
stories behind them. Read the rule first -- it links here when the why matters.

| File | Topic | Rule location in AGENTS.md |
| --- | --- | --- |
| [0001-database-recreate-2026-09.md](0001-database-recreate-2026-09.md) | The 2026-09-27/28 dev-database drop/recreate, user restore, and dead migration script | `## Database` |
| [0002-donor-card-layout.md](0002-donor-card-layout.md) | Donor card height/alignment measurements and the hardcoded-carousel history | `### Donors and donations` |
| [0003-gallery-image-url-check.md](0003-gallery-image-url-check.md) | The multi-line `$` regex incident behind `chk_ssts_gallery_events_image_urls` | `### Images` |
