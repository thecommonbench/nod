use serde::{Deserialize, Serialize};
use std::collections::HashSet;

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
// The names match the app's own, which are also what it sends.
pub enum Tag {
    Scam,
    Telemarketer,
    LoanAgent,
    Delivery,
    Fine,
}

pub struct Report {
    pub tag: Tag,
    pub day: i64,
    pub device_since: i64,
}

// A wrong listing mutes a real person's calls, so the bar is several phones, on different days, that mostly agree.
const MIN_DEVICES: usize = 5;
const MIN_DAYS: usize = 2;
const MIN_SCORE: f64 = 4.0;
const MIN_AGREEMENT: f64 = 0.8;
// Numbers get reassigned, so a listing fades unless reports keep coming.
const HALF_LIFE_DAYS: f64 = 45.0;
// New phones count for less, which makes a burst of fake ones weak.
const NEW_DEVICE_DAYS: i64 = 7;
const NEW_DEVICE_WEIGHT: f64 = 0.3;

// Reports are the latest one from each phone, all for the same number.
pub fn is_scam(reports: &[Report], today: i64) -> bool {
    let (mut against, mut support) = (0.0, 0.0);
    let (mut devices, mut days) = (0, HashSet::new());
    for report in reports {
        let age = (today - report.day).max(0) as f64;
        let trust = if report.day - report.device_since < NEW_DEVICE_DAYS {
            NEW_DEVICE_WEIGHT
        } else {
            1.0
        };
        let weight = trust * 0.5_f64.powf(age / HALF_LIFE_DAYS);
        match severity(report.tag) {
            Some(severity) => {
                against += weight * severity;
                devices += 1;
                days.insert(report.day);
            }
            None => support += weight,
        }
    }
    devices >= MIN_DEVICES && days.len() >= MIN_DAYS && against >= MIN_SCORE && against / (against + support) >= MIN_AGREEMENT
}

// None means the caller is wanted. An annoying caller isn't a scammer, so sales calls add little.
fn severity(tag: Tag) -> Option<f64> {
    match tag {
        Tag::Scam => Some(1.0),
        Tag::LoanAgent => Some(0.5),
        Tag::Telemarketer => Some(0.2),
        Tag::Delivery | Tag::Fine => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn reports(tag: Tag, count: i64, device_since: i64) -> Vec<Report> {
        (0..count)
            .map(|i| Report {
                tag,
                day: 100 - i % 3,
                device_since,
            })
            .collect()
    }

    #[test]
    fn several_phones_that_agree_list_a_number() {
        assert!(is_scam(&reports(Tag::Scam, 5, 0), 100));
        assert!(!is_scam(&reports(Tag::Scam, 4, 0), 100));
    }

    #[test]
    fn one_busy_day_is_not_enough() {
        let same_day: Vec<_> = (0..20)
            .map(|_| Report {
                tag: Tag::Scam,
                day: 100,
                device_since: 0,
            })
            .collect();
        assert!(!is_scam(&same_day, 100));
    }

    #[test]
    fn new_phones_count_for_less() {
        assert!(!is_scam(&reports(Tag::Scam, 10, 97), 100));
        assert!(is_scam(&reports(Tag::Scam, 15, 97), 100));
    }

    #[test]
    fn people_who_trust_a_number_keep_it_off() {
        let mut mixed = reports(Tag::Scam, 6, 0);
        mixed.extend(reports(Tag::Fine, 3, 0));
        assert!(!is_scam(&mixed, 100));
    }

    #[test]
    fn sales_calls_are_not_scams() {
        assert!(!is_scam(&reports(Tag::Telemarketer, 15, 0), 100));
    }

    #[test]
    fn listings_fade() {
        assert!(!is_scam(&reports(Tag::Scam, 6, 0), 190));
    }
}
