//! Command words for the kit tool. The signing secret stays in a file.

pub fn command_line() -> Vec<String> {
    std::env::args_os().skip(1).map(|word| word.to_string_lossy().into_owned()).collect()
}
