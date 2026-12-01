# 0003 -- The `chk_ssts_gallery_events_image_urls` multi-line regex incident

Rule location: `AGENTS.md` -> `### Images`. The pattern itself, the rule that
the `$` stays outside the repeating group, and the
`GalleryImagePathConstraintTest` guard are stated there; this file holds the
incident.

## What happened (2026-09-28)

The CHECK was originally written the obvious way:

```
^(\s*(/images/...|https://...)\s*$)+
```

The inner `\s*$` must match at end-of-string, and Postgres `$` does not match
at an interior newline, so the repetition could never advance past line 1. The
pattern could only ever match a SINGLE trailing line.

That is not an edge case: `SstsGalleryEvent.setSlides` joins with `\n`, so a
multi-file upload ALWAYS produces a multi-line value. Every gallery entry with
2+ photos was therefore rejected by the constraint and surfaced to the admin
as a bare HTTP 500. The single-photo path worked, which is exactly why this
survived so long.

## The fix

Move `$` outside the repeating group:

```
^(\s*(/images/[A-Za-z0-9._/-]+|https://[A-Za-z0-9.-]+/[A-Za-z0-9._/-]+)\s*)+$
```

Fixed in `schema.sql` AND migrated on the live table -- the
`CREATE TABLE IF NOT EXISTS` in schema.sql is a no-op against an existing
table, so a schema fix needs its own `ALTER TABLE`.

## Why only a transcription test guards it

A CHECK constraint is invisible to the rest of the test suite, which mocks
every repository. `GalleryImagePathConstraintTest` transcribes both regexes in
Java and pins the accept/reject cases; it was cross-checked against a real
Postgres run and Java and Postgres agree on the semantics, so the transcription
is faithful. Without it, the next regex edit is unguarded in exactly the same
way.
