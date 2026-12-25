//! Pack, sign, and check Apricot game kits. The signing secret stays in a file.

mod run;

fn main() {
    let words: Vec<String> = std::env::args().skip(1).collect();
    if let Err(error) = run::dispatch(&words) {
        eprintln!("{error}");
        std::process::exit(1);
    }
}
