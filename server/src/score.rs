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
    let (mut established, mut days) = (0, HashSet::new());
    for report in reports {
        let age = (today - report.day).max(0) as f64;
        let known = report.day - report.device_since >= NEW_DEVICE_DAYS;
        let trust = if known { 1.0 } else { NEW_DEVICE_WEIGHT };
        let weight = trust * 0.5_f64.powf(age / HALF_LIFE_DAYS);
        match report.tag {
            Tag::Scam => {
                against += weight;
                if known {
                    established += 1;
                    days.insert(report.day);
                }
            }
            Tag::Delivery | Tag::Fine => support += weight,
            Tag::LoanAgent | Tag::Telemarketer => {}
        }
    }
    established >= MIN_DEVICES && days.len() >= MIN_DAYS && against >= MIN_SCORE && against / (against + support) >= MIN_AGREEMENT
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
    fn new_phones_cannot_supply_the_established_votes() {
        let mut mixed = reports(Tag::Scam, 4, 0);
        mixed.extend(reports(Tag::Scam, 100, 97));
        assert!(!is_scam(&mixed, 100));
    }

    #[test]
    fn people_who_trust_a_number_keep_it_off() {
        let mut mixed = reports(Tag::Scam, 6, 0);
        mixed.extend(reports(Tag::Fine, 3, 0));
        assert!(!is_scam(&mixed, 100));
    }

    #[test]
    fn sales_calls_are_not_scams() {
        let mut mixed = reports(Tag::Scam, 4, 0);
        mixed.extend(reports(Tag::Telemarketer, 100, 0));
        mixed.extend(reports(Tag::LoanAgent, 100, 0));
        assert!(!is_scam(&mixed, 100));
    }

    #[test]
    fn listings_fade() {
        assert!(!is_scam(&reports(Tag::Scam, 6, 0), 190));
    }
}
