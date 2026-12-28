# Backend

Phase 0 uses one Supabase project with a handful of database functions. There is no server program.

## Set it up

1. Create a project on supabase.com.
2. Run `backend/supabase/migrations` in order, in the SQL editor or with `supabase db push`.
3. Run `backend/supabase/tests/coop_sessions.sql`. The last row must say `all checks passed`. It leaves nothing behind.
4. Copy the project address and the publishable key into `backend.properties`.

A free project pauses after about a week without use. Restore it on the project page.

## How two phones stay in step

- The server stores a random seed and a numbered list of choices. It never calculates the fight.
- Each phone plays the same rules over the same list. The order in which choices arrive does not matter.
- Phones ask for news once a second. After each round they compare a checksum, and rebuild the fight if it differs.
- Thirty seconds after the first choice of a round, the server guards for whoever is missing.
- Every call can safely be repeated, so a lost answer does no harm.

`RULES_VERSION` in `core/rules` must go up whenever the same seed and choices would give a different fight.
Phones with different versions cannot join each other.

## Security

- Tables are in the `game` schema, which the public API does not expose. Phones can only call the listed functions.
- A guest account is a random secret on the phone. The server keeps only its hash.
- Supabase's advisor warns that anyone can call these functions. That is intended: each one checks the secret first.
