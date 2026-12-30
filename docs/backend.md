# Backend

The game uses one Supabase project with a handful of database functions. There is no server program.

## Set it up

1. Create a project on supabase.com.
2. Run `backend/supabase/migrations` in order, in the SQL editor or with `supabase db push`.
3. Run each file in `backend/supabase/tests`. The last row must say `all checks passed`. They leave nothing behind.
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

Reading puzzles use the same list. A move is then the position of a sign, and nobody is replaced, because reading takes
as long as it takes. Two games can only solve one together if their lessons are the same (`Lessons.version`).
The old mine is `DelveRounds`: a move is a number in a chamber, or what somebody does in a fight. The four Japanese skills
travel as the numbers 0 to 3, which the server allowed from the beginning, so neither of them needed a migration.

A new kind of shared game is a new implementation of `Rounds` in `core/session`.

## Friends, gifts and saves

- `duo_sync` is one call for everything between two friends. New finished steps go in as a numbered list, the
  friend's come out. Each step counts once, whoever was faster.
- A decision needs the same vote from both. A game acts only on a vote that the server has confirmed.
- A gift has its own number, made on the giver's device. Sending it twice stores it once, opening it twice gives it once.
  Gifts belong to the two players, so an unopened one survives the end of a friendship.
- A save has a revision. A device can only replace the revision it knows. Otherwise the player is asked which save stays.
- What was learned is stored apart from the save. Two devices join their work by themselves, so nobody has to choose.
- A question about a sign has its own number like a gift. Only the friend can answer it, once, and only the one who
  asked can say that it worked.
- The study timer lives with the friendship. Starting it while it runs joins it.
- A second device gets its own secret with a code that works once, for ten minutes.
- Friends can cheat each other, because the server does not check what is in a bag. Public play in phase 9 needs more.

## Everybody else

The companion of the chapter above is one friend of many. `circle_sync` is one call for all the others: it brings the own
sheet, and answers with friends, requests, calls, trades, contest results and blocked people. A game asks every twenty
seconds, every five on the pages about friends, and every two and a half while a chat is open.

- `game.profile` is the only way in which one player sees another. It looks at the three privacy choices and at blocks, so
  no function has to remember them. A blocked player gets the same answer as if nobody were there.
- A trade is proposed, and then ends once: done, declined or withdrawn. The first answer counts, and the server says which
  one it was. Each game puts its own side aside until then (`Deal` in `core/world`), so nothing exists twice or gets lost.
- A party is a session that gathers. `party_open` calls friends, `party_join` and `party_leave` move seats, and
  `party_start` closes the list and numbers the seats again. A client for the shared game is only made after that. With two
  people it begins by itself, which is also how a duel works.
- A contest result counts once a day. Points come from the device, so they are worth as much as a word among friends.
- `game.allow` counts what somebody did lately and refuses too much of it, with `too_many`.
- Reports go to the table `game.report`. Nobody can read them through the game, only on the project page.
- `account_delete` removes the player. Everything else hangs on that row and goes with it.
- Messages are not encrypted from one device to the other. Whoever runs the project can read them, and the game says so.

## Try it without Supabase

`tools/backend_test.sh` starts PostgreSQL and PostgREST on this computer, runs the SQL tests and lets complete
games meet, give, fight, walk through the mine and move to another device. In one of them four games find each other, trade,
spar and beat the guardian together. `TESTS` picks one of them. GitHub does the same on every push.

## Security

- Tables are in the `game` schema, which the public API does not expose. Phones can only call the listed functions.
- A guest account is a random secret on the device. The server keeps only its hash.
- The companion sees name, level, place, looks and strength, and if the player allows it study days, lessons and strong
  signs. Other friends see what the three privacy choices allow. Bag, decisions and mistakes stay private. In a shared puzzle both games know both levels.
- Supabase's advisor warns that anyone can call these functions. That is intended: each one checks the secret first.
