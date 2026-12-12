use crate::number::Number;
use crate::score::{Report, Tag, is_scam};
use rusqlite::{Connection, OptionalExtension, Result, TransactionBehavior, params};
use std::collections::BTreeSet;
use std::path::Path;

pub const DAY: i64 = 86_400;
// A phone that tags more numbers than this in a day is a script, not a person.
const DAILY_LIMIT: i64 = 50;
const KEEP_DAYS: i64 = 180;

pub struct Store(Connection);

impl Store {
    pub fn open(path: &Path) -> Result<Self> {
        let db = Connection::open(path)?;
        db.busy_timeout(std::time::Duration::from_secs(5))?;
        // Write-ahead logging lets reports keep arriving while the list is being rebuilt.
        db.pragma_update(None, "journal_mode", "WAL")?;
        db.execute_batch(
            "CREATE TABLE IF NOT EXISTS devices (id TEXT PRIMARY KEY, since INTEGER NOT NULL) WITHOUT ROWID;
             CREATE TABLE IF NOT EXISTS reports (number INTEGER, device TEXT, tag TEXT NOT NULL, at INTEGER NOT NULL, PRIMARY KEY (number, device)) WITHOUT ROWID;
             CREATE INDEX IF NOT EXISTS reports_by_device ON reports (device, at);
             CREATE TABLE IF NOT EXISTS decisions (number INTEGER PRIMARY KEY, listed INTEGER NOT NULL);
             CREATE TABLE IF NOT EXISTS dirty (number INTEGER PRIMARY KEY);
             CREATE TABLE IF NOT EXISTS report_budget (device TEXT PRIMARY KEY, day INTEGER NOT NULL, used INTEGER NOT NULL) WITHOUT ROWID;
             CREATE TABLE IF NOT EXISTS versions (kind TEXT PRIMARY KEY, version INTEGER NOT NULL) WITHOUT ROWID;",
        )?;
        Ok(Store(db))
    }

    // A phone has one vote per number: a new tag replaces the old one, and no tag takes it back.
    pub fn report(&mut self, device: &str, votes: &[(Number, Option<Tag>)], now: i64) -> Result<Vec<bool>> {
        let tx = self.0.transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute("INSERT OR IGNORE INTO devices VALUES (?1, ?2)", params![device, now])?;
        let day = now / DAY;
        let used: i64 = tx
            .query_row("SELECT used FROM report_budget WHERE device = ?1 AND day = ?2", params![device, day], |row| {
                row.get(0)
            })
            .optional()?
            .unwrap_or(0);
        let mut spent = used;
        let mut accepted = Vec::with_capacity(votes.len());
        for (number, tag) in votes {
            let changed = match tag {
                None => tx.execute("DELETE FROM reports WHERE number = ?1 AND device = ?2", params![number, device])? > 0,
                Some(tag) => {
                    let tag = serde_json::to_string(tag).expect("tags are plain words");
                    let old: Option<String> = tx
                        .query_row("SELECT tag FROM reports WHERE number = ?1 AND device = ?2", params![number, device], |row| {
                            row.get(0)
                        })
                        .optional()?;
                    // A retry after a lost response must neither spend quota nor make the report newer.
                    if old.as_deref() == Some(&tag) {
                        accepted.push(true);
                        continue;
                    }
                    if spent >= DAILY_LIMIT {
                        accepted.push(false);
                        continue;
                    }
                    spent += 1;
                    tx.execute("INSERT OR REPLACE INTO reports VALUES (?1, ?2, ?3, ?4)", params![number, device, tag, now])?;
                    true
                }
            };
            if changed {
                tx.execute("INSERT OR IGNORE INTO dirty VALUES (?1)", [number])?;
            }
            accepted.push(true);
        }
        if spent != used {
            tx.execute("INSERT OR REPLACE INTO report_budget VALUES (?1, ?2, ?3)", params![device, day, spent])?;
        }
        tx.commit()?;
        Ok(accepted)
    }

    pub fn forget(&mut self, device: &str) -> Result<()> {
        let tx = self.0.transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute("INSERT OR IGNORE INTO dirty SELECT number FROM reports WHERE device = ?1", [device])?;
        tx.execute("DELETE FROM reports WHERE device = ?1", [device])?;
        tx.execute("DELETE FROM report_budget WHERE device = ?1", [device])?;
        tx.execute("DELETE FROM devices WHERE id = ?1", [device])?;
        tx.commit()
    }

    // Your own decision on a number beats the score, e.g. when someone proves their number was listed by mistake.
    pub fn decide(&mut self, number: Number, listed: Option<bool>) -> Result<()> {
        let tx = self.0.transaction_with_behavior(TransactionBehavior::Immediate)?;
        match listed {
            Some(listed) => tx.execute("INSERT OR REPLACE INTO decisions VALUES (?1, ?2)", params![number, listed])?,
            None => tx.execute("DELETE FROM decisions WHERE number = ?1", [number])?,
        };
        tx.execute("INSERT OR IGNORE INTO dirty VALUES (?1)", [number])?;
        tx.commit()
    }

    pub fn drop_old(&self, now: i64) -> Result<()> {
        self.0.execute("DELETE FROM report_budget WHERE day < ?1", [now / DAY - 1])?;
        self.0.execute("DELETE FROM reports WHERE at < ?1", [now - KEEP_DAYS * DAY])?;
        self.0.execute(
            "DELETE FROM devices WHERE since < ?1 AND id NOT IN (SELECT device FROM reports)",
            [now - KEEP_DAYS * DAY],
        )?;
        Ok(())
    }

    pub fn batch_ready(&self, size: i64) -> Result<bool> {
        self.0
            .query_row("SELECT EXISTS(SELECT 1 FROM dirty LIMIT 1 OFFSET ?1)", [size - 1], |row| row.get(0))
    }

    // The reports read here and the dirty marks consumed here must belong to the same snapshot.
    pub fn take_changes(&mut self, now: i64) -> Result<Vec<(Number, bool)>> {
        let tx = self.0.transaction_with_behavior(TransactionBehavior::Immediate)?;
        let changes = {
            let mut dirty = tx.prepare("SELECT number FROM dirty")?;
            let mut decide = tx.prepare("SELECT listed FROM decisions WHERE number = ?1")?;
            let mut reports = tx.prepare("SELECT tag, at, since FROM reports JOIN devices ON id = device WHERE number = ?1")?;
            let mut changes = Vec::new();
            for number in dirty.query_map([], |row| row.get::<_, Number>(0))? {
                let number = number?;
                let listed = match decide.query_row([number], |row| row.get(0)).optional()? {
                    Some(listed) => listed,
                    None => {
                        let reports = reports.query_map([number], |row| read_report(0, row))?.collect::<Result<Vec<_>>>()?;
                        is_scam(&reports.into_iter().flatten().collect::<Vec<_>>(), now / DAY)
                    }
                };
                changes.push((number, listed));
            }
            changes
        };
        tx.execute("DELETE FROM dirty", [])?;
        tx.commit()?;
        Ok(changes)
    }

    // A clock adjustment or restart must never give a new snapshot an old version.
    pub fn next_version(&self, now: i64) -> Result<u64> {
        self.0.query_row(
            "INSERT INTO versions VALUES ('numbers', ?1)
             ON CONFLICT(kind) DO UPDATE SET version = max(version + 1, excluded.version)
             RETURNING version",
            [now],
            |row| row.get::<_, i64>(0).map(|version| version as u64),
        )
    }

    // Reads one number's reports at a time, so memory stays flat however many there are.
    pub fn scammers(&self, now: i64) -> Result<BTreeSet<Number>> {
        let today = now / DAY;
        let mut listed = BTreeSet::new();
        let mut query = self
            .0
            .prepare("SELECT number, tag, at, since FROM reports JOIN devices ON id = device ORDER BY number")?;
        let mut rows = query.query([])?;
        let (mut current, mut reports) = (0, Vec::new());
        while let Some(row) = rows.next()? {
            let number: Number = row.get(0)?;
            if number != current {
                if is_scam(&reports, today) {
                    listed.insert(current);
                }
                (current, reports) = (number, Vec::new());
            }
            reports.extend(read_report(1, row)?);
        }
        if is_scam(&reports, today) {
            listed.insert(current);
        }
        let mut decisions = self.0.prepare("SELECT number, listed FROM decisions")?;
        for decision in decisions.query_map([], |row| Ok((row.get(0)?, row.get(1)?)))? {
            match decision? {
                (number, true) => listed.insert(number),
                (number, false) => listed.remove(&number),
            };
        }
        Ok(listed)
    }
}

fn read_report(column: usize, row: &rusqlite::Row<'_>) -> Result<Option<Report>> {
    let Ok(tag) = serde_json::from_str(&row.get::<_, String>(column)?) else {
        return Ok(None);
    };
    Ok(Some(Report {
        tag,
        day: row.get::<_, i64>(column + 1)? / DAY,
        device_since: row.get::<_, i64>(column + 2)? / DAY,
    }))
}

#[cfg(test)]
mod tests {
    use super::*;

    const NOW: i64 = 1_000 * DAY;
    const CALLER: Number = 918765432109;

    fn count(store: &Store) -> i64 {
        store.0.query_row("SELECT COUNT(*) FROM reports", [], |row| row.get(0)).unwrap()
    }

    fn reported_by(count: i64) -> Store {
        let mut store = Store::open(Path::new(":memory:")).unwrap();
        for i in 0..count {
            let device = format!("{i:032}");
            store.report(&device, &[(1234567890, Some(Tag::Fine))], NOW - 30 * DAY).unwrap();
            store.report(&device, &[(CALLER, Some(Tag::Scam))], NOW - i % 3 * DAY).unwrap();
        }
        store
    }

    #[test]
    fn agreed_numbers_are_listed_until_votes_are_taken_back() {
        let mut store = reported_by(5);
        assert_eq!(store.scammers(NOW).unwrap(), BTreeSet::from([CALLER]));
        store.report(&format!("{:032}", 0), &[(CALLER, None)], NOW).unwrap();
        assert!(store.scammers(NOW).unwrap().is_empty());
    }

    #[test]
    fn repeating_a_vote_changes_nothing() {
        let mut store = reported_by(1);
        store.take_changes(NOW).unwrap();
        for day in 0..10 {
            assert_eq!(
                store.report(&format!("{:032}", 0), &[(CALLER, Some(Tag::Scam))], NOW + day * DAY).unwrap(),
                [true]
            );
        }
        assert!(store.take_changes(NOW).unwrap().is_empty());
        let at: i64 = store.0.query_row("SELECT at FROM reports WHERE number = ?1", [CALLER], |r| r.get(0)).unwrap();
        assert_eq!(at, NOW);
        assert!(store.scammers(NOW).unwrap().is_empty());
    }

    #[test]
    fn decisions_beat_the_score() {
        let mut store = reported_by(5);
        store.decide(CALLER, Some(false)).unwrap();
        store.decide(447700900123, Some(true)).unwrap();
        assert_eq!(store.scammers(NOW).unwrap(), BTreeSet::from([447700900123]));
        store.decide(CALLER, None).unwrap();
        assert!(store.scammers(NOW).unwrap().contains(&CALLER));
    }

    #[test]
    fn forgetting_a_phone_removes_everything_it_sent() {
        let mut store = reported_by(1);
        store.forget(&format!("{:032}", 0)).unwrap();
        assert_eq!(count(&store), 0);
    }

    #[test]
    fn a_phone_cannot_flood_the_list() {
        let mut store = reported_by(0);
        let votes: Vec<_> = (0..200).map(|i| (918000000000 + i, Some(Tag::Scam))).collect();
        let accepted = store.report(&"a".repeat(32), &votes, NOW).unwrap();
        assert_eq!(accepted.iter().filter(|&&done| done).count() as i64, DAILY_LIMIT);
        assert_eq!(count(&store), DAILY_LIMIT);
        assert_eq!(
            store.report(&"a".repeat(32), &[votes[0], (votes[1].0, None), votes[51]], NOW).unwrap(),
            [true, true, false]
        );
        assert_eq!(store.report(&"a".repeat(32), &[votes[51]], NOW + DAY).unwrap(), [true]);
    }

    #[test]
    fn incremental_updates_publish_both_additions_and_withdrawals() {
        let mut store = reported_by(5);
        assert!(store.batch_ready(2).unwrap());
        assert!(store.take_changes(NOW).unwrap().contains(&(CALLER, true)));
        assert!(store.take_changes(NOW).unwrap().is_empty());
        store.forget(&format!("{:032}", 0)).unwrap();
        assert!(store.take_changes(NOW).unwrap().contains(&(CALLER, false)));
    }

    #[test]
    fn a_lower_clock_cannot_reuse_a_version() {
        let store = reported_by(0);
        assert_eq!(store.next_version(NOW).unwrap(), NOW as u64);
        assert_eq!(store.next_version(NOW - DAY).unwrap(), NOW as u64 + 1);
    }

    #[test]
    fn old_reports_are_deleted() {
        let store = reported_by(5);
        store.drop_old(NOW + 400 * DAY).unwrap();
        assert_eq!(count(&store), 0);
    }
}
