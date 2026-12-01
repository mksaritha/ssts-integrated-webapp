# 0001 -- The 2026-09 database recreate and user restore

Rule location: `AGENTS.md` -> `## Database`. The normative rules (restore by
role NAME, UPSERT not UPDATE, never guess a hash, backups in `/tmp/keep/`, do
not resurrect `merge_user_profiles_into_users.sql`) are stated there; this file
holds the full history.

## The two recreates

The dev database (Render `ssts_pr`) was dropped and recreated from
`schema.sql` on 2026-09-27, then AGAIN on 2026-09-28 when the three seed
scripts were merged into `data.sql`. It now carries the final normalized shape
directly (18 tables after the donor module landed, all FKs named `fk_*`), and
`ssts_user_profiles` / `ssts_parent_details` / `ssts_staff_details` /
`ssts_teachers` no longer exist. There is no `profile_id` column on
`ssts_users` either.

## Do not trust a CHECK count you did not measure

Different psql/pg versions report different totals for `pg_constraint`
(`contype='c'` counts NOT-NULL constraints too, so 42/43/44 all appeared for
the same file). The only trustworthy check is a per-constraint NAME diff
between the local schema.sql build and the live database -- that came back
empty, which is what actually proves the two shapes agree.

## Restoring users across the recreate

Map by role NAME, never by `role_id`. Reseeding renumbers roles
(`super_admin` 3 -> 1 and down), so copying `role_id` would silently give every
user the wrong role while still looking successful.

Two further traps, both hit during this migration:

- The 5 seeded accounts `editor_user`/`teacher_user`/`parent2`/
  `volunteer_lead`/`school_admin` had been hand-overwritten with the PLAINTEXT
  string `test123` in the live DB (`BCryptPasswordEncoder.matches()` can never
  accept it), so they are deliberately NOT restored -- `data.sql` recreates
  them with valid bcrypt hashes.
- 7 of the 11 real accounts collide on `email` with the staff seed block, which
  already holds the same people's data under better usernames
  (`art_teacher` -> `munmazhalai_teacher`), so only 4 were actually restored.
  18 users remain, all with a role.

### The restore must be an UPSERT, not an `UPDATE ... FROM`

`INSERT ... ON CONFLICT (username) DO UPDATE`. The e2e accounts
(`e2ereg1790219578`, `e2o1790219648`, `flowtest1790221519`,
`full1790219816`) are NOT in the seed, so they do not exist in a freshly built
database and a plain `UPDATE` matches **0 rows while still exiting 0**. A
silent zero-row restore looks exactly like a successful one. Always check the
affected-row count, and verify by logging in afterwards.

### Never guess a password hash

`ssts_admin`'s real hash is NOT in the repo and NOT in the seed. Reading a hash
out of context and writing it over the live account silently breaks super-admin
login, and `data.sql`'s placeholder cannot be used to recover it. Take it from
the pre-migration `pg_dump` in `/tmp/keep/`, or ask the user to set a new one
with the `htpasswd` recipe. Verify the login round-trips before declaring
success.

## The dead "normalize the school system" migration

A one-time script used to exist for this and was deleted on 2026-09-27: it was
a verified PURE NO-OP against a `schema.sql`-built database (42 named CHECKs /
64 indexes before and after), and it could not run at all against a database at
the export shape, because it referenced `ssts_families` -- a table that does
not exist there -- so it died with `relation "ssts_families" does not exist`,
psql exit 3, and its single BEGIN/COMMIT rolled the whole thing back.
`schema.sql` now carries the whole final shape declaratively.

## Backups

Full backups of the live database live in `/tmp/keep/`, not in git --
`ssts_pr_PRE_MERGE_*.sql` (2026-09-28) and `ssts_pr_PRE_RECREATE_*.sql`
(2026-09-27), plus `real_users_snapshot.psv` (the 4 real accounts, `~`-delimited
so passwords containing `,` cannot corrupt it). These contain every password
hash, are `chmod 600`, and are **sensitive**. `/tmp` is wiped on reboot, so
copy them somewhere durable before relying on them.

`/tmp/keep/ssts_pr_PRE_RECREATE_*.sql` also holds the complete original
database (schema + all rows) if anything needs re-deriving.
