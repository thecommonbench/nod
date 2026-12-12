// A phone number as its full international digits, e.g. 918765432109. Fits in an i64 because no number has more than 15 digits.
pub type Number = i64;

// Accepts what the app stores: "+44…" for foreign numbers and ten bare digits for Indian ones.
pub fn parse(text: &str) -> Option<Number> {
    let (digits, full) = match text.strip_prefix('+') {
        Some(rest) => (rest, rest.to_string()),
        None => (text, format!("91{text}")),
    };
    let valid = digits.bytes().all(|b| b.is_ascii_digit()) && !digits.starts_with('0');
    let length = if digits.len() == full.len() { 8..=15 } else { 10..=10 };
    let number = full.parse().ok().filter(|_| valid && length.contains(&digits.len()))?;
    (!is_protected(number)).then_some(number)
}

// TRAI doesn't allow apps to treat the 140, 1600 and 1601 series as spam, so they can never be reported or listed.
fn is_protected(number: Number) -> bool {
    let text = number.to_string();
    let Some(national) = text.strip_prefix("91").filter(|n| n.len() == 10) else {
        return false;
    };
    ["140", "1600", "1601"].iter().any(|series| national.starts_with(series))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_the_apps_spelling() {
        assert_eq!(parse("8765432109"), Some(918765432109));
        assert_eq!(parse("+447700900123"), Some(447700900123));
        assert_eq!(parse("+918765432109"), Some(918765432109));
    }

    #[test]
    fn refuses_junk_and_protected_series() {
        for bad in [
            "",
            "+",
            "112",
            "0876543210",
            "87654 32109",
            "+1234567890123456",
            "1600123456",
            "1601445902",
            "+911402201188",
        ] {
            assert_eq!(parse(bad), None, "{bad}");
        }
    }
}
