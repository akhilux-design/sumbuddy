-- Two more expense categories, MEDICAL and CARD_BILL (SumBuddy 0.3.3; docs/server.md 3, 4.7). 0001 to 0003 are
-- frozen: they are applied to the live database.
--
-- Apply it --remote BEFORE deploying the Worker that accepts the new names (scripts/check-remote-migrations.mjs refuses
-- the deploy until it is applied). On its own it changes nothing for the Worker that runs now: same columns, same rows,
-- and every name that Worker writes is still allowed. Until the new Worker is deployed it answers MEDICAL with
-- 400 bad_request (field `category`), and the 0.3.3 app sends that change again as OTHER (OlderServers.kt), so
-- nothing is lost but the category.
--
-- Why a rebuild: 0001's CHECK on expenses.category allows only the first seven names, and SQLite cannot alter a CHECK
-- in place. So expenses is rebuilt as 0003 rebuilt groups, in the order Cloudflare documents for D1 (create the new
-- table, copy the rows, drop the old one, rename the new one) inside PRAGMA defer_foreign_keys. D1 runs the whole file
-- as one transaction.
--
-- Why it is safe: expense_shares references expenses(id) with a plain REFERENCES (no ON DELETE CASCADE or SET NULL; D1
-- runs cascades even with deferred foreign keys), so the implicit DELETE of DROP TABLE expenses removes no share. It
-- only counts foreign-key violations, and only while expenses is gone: expense_shares names the table "expenses", so
-- once expenses_new is renamed to it every share has its expense again. The copy happens before the DROP, so that count
-- is still above 0 at the end; PRAGMA defer_foreign_keys = off discards it before the commit. That last PRAGMA is
-- required: without it the commit fails on the stale count and the migration rolls back.
-- Columns (names, types, order, defaults, CHECKs, the group foreign key), WITHOUT ROWID, every row and the index
-- expenses_group_version are kept exactly; only the CHECK on category changes. Nothing else names expenses with a
-- foreign key (changes and group_cache name an expense without one) and nothing else is touched.

DROP TABLE IF EXISTS expenses_new;   -- a leftover from a failed earlier attempt, never real data

PRAGMA defer_foreign_keys = on;

CREATE TABLE expenses_new (
  id                    TEXT PRIMARY KEY,   -- client-made UUID
  group_id              TEXT NOT NULL REFERENCES groups(id),
  description           TEXT NOT NULL,
  category              TEXT NOT NULL CHECK (category IN
                          ('FOOD','GROCERIES','TRAVEL','RENT_AND_BILLS','SHOPPING','FUN','MEDICAL','CARD_BILL','OTHER')),
  amount_paise          INTEGER NOT NULL CHECK (amount_paise > 0),
  currency              TEXT NOT NULL DEFAULT 'INR' CHECK (currency = 'INR'),
  occurred_on           TEXT NOT NULL,
  paid_by_member_id     TEXT NOT NULL,      -- a member of the group (no REFERENCES: see members_no_fk in 0001)
  split_method          TEXT NOT NULL CHECK (split_method IN ('EQUAL','AMOUNTS','PERCENT','SHARES')),
  auto                  INTEGER NOT NULL DEFAULT 0,   -- "splits itself"
  created_by_member_id  TEXT NOT NULL,
  updated_by_member_id  TEXT NOT NULL,
  version               INTEGER NOT NULL,
  created_at            INTEGER NOT NULL,
  updated_at            INTEGER NOT NULL,
  deleted_at            INTEGER
) WITHOUT ROWID;

INSERT INTO expenses_new (id, group_id, description, category, amount_paise, currency, occurred_on, paid_by_member_id,
                          split_method, auto, created_by_member_id, updated_by_member_id, version, created_at,
                          updated_at, deleted_at)
  SELECT id, group_id, description, category, amount_paise, currency, occurred_on, paid_by_member_id, split_method, auto,
         created_by_member_id, updated_by_member_id, version, created_at, updated_at, deleted_at
  FROM expenses;

DROP TABLE expenses;
ALTER TABLE expenses_new RENAME TO expenses;

CREATE INDEX expenses_group_version ON expenses(group_id, version);

PRAGMA defer_foreign_keys = off;
