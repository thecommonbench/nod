use crate::number::Number;
use crate::score::{Report, Tag, is_scam};
use rusqlite::{Connection, Result, params};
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
             CREATE TABLE IF NOT EXISTS decisions (number INTEGER PRIMARY KEY, listed INTEGER NOT NULL);",
        )?;
        Ok(Store(db))
    }

    // A phone has one vote per number: a new tag replaces the old one, and no tag takes it back.
    pub fn report(&mut self, device: &str, votes: &[(Number, Option<Tag>)], now: i64) -> Result<()> {
        let tx = self.0.transaction()?;
        tx.execute("INSERT OR IGNORE INTO devices VALUES (?1, ?2)", params![device, now])?;
        let mut today: i64 = tx.query_row(
            "SELECT COUNT(*) FROM reports WHERE device = ?1 AND at > ?2",
            params![device, now - DAY],
            |row| row.get(0),
        )?;
        for (number, tag) in votes {
            match tag {
                None => drop(tx.execute("DELETE FROM reports WHERE number = ?1 AND device = ?2", params![number, device])?),
                Some(tag) if today < DAILY_LIMIT => {
                    today += 1;
                    let tag = serde_json::to_string(tag).expect("tags are plain words");
                    tx.execute("INSERT OR REPLACE INTO reports VALUES (?1, ?2, ?3, ?4)", params![number, device, tag, now])?;
                }
                Some(_) => {}
            }
        }
        tx.commit()
    }

    pub fn forget(&mut self, device: &str) -> Result<()> {
        let tx = self.0.transaction()?;
        tx.execute("DELETE FROM reports WHERE device = ?1", [device])?;
        tx.execute("DELETE FROM devices WHERE id = ?1", [device])?;
        tx.commit()
    }

    // Your own decision on a number beats the score, e.g. when someone proves their number was listed by mistake.
    pub fn decide(&self, number: Number, listed: Option<bool>) -> Result<()> {
        match listed {
            Some(listed) => self.0.execute("INSERT OR REPLACE INTO decisions VALUES (?1, ?2)", params![number, listed])?,
            None => self.0.execute("DELETE FROM decisions WHERE number = ?1", [number])?,
        };
        Ok(())
    }

    pub fn drop_old(&self, now: i64) -> Result<()> {
        self.0.execute("DELETE FROM reports WHERE at < ?1", [now - KEEP_DAYS * DAY])?;
        self.0.execute(
            "DELETE FROM devices WHERE since < ?1 AND id NOT IN (SELECT device FROM reports)",
            [now - KEEP_DAYS * DAY],
        )?;
        Ok(())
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
            let Ok(tag) = serde_json::from_str(&row.get::<_, String>(1)?) else { continue };
            reports.push(Report {
                tag,
                day: row.get::<_, i64>(2)? / DAY,
                device_since: row.get::<_, i64>(3)? / DAY,
            });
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
        for day in 0..10 {
            store.report(&format!("{:032}", 0), &[(CALLER, Some(Tag::Scam))], NOW - day * DAY).unwrap();
        }
        assert!(store.scammers(NOW).unwrap().is_empty());
    }

    #[test]
    fn decisions_beat_the_score() {
        let store = reported_by(5);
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
        store.report(&"a".repeat(32), &votes, NOW).unwrap();
        assert_eq!(count(&store), DAILY_LIMIT);
    }

    #[test]
    fn old_reports_are_deleted() {
        let store = reported_by(5);
        store.drop_old(NOW + 400 * DAY).unwrap();
        assert_eq!(count(&store), 0);
    }
}
