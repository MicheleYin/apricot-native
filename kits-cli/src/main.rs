//! Hand the command line to the kit worker on stdin.
//! This program does not sign or check kits itself.

use std::io::Write;
use std::process::{Command, Stdio};

fn main() {
    let words: Vec<String> = std::env::args().skip(1).collect();
    if let Err(error) = run(&words) {
        eprintln!("{error}");
        std::process::exit(1);
    }
}

fn run(words: &[String]) -> Result<(), String> {
    let worker = std::env::current_exe()
        .map_err(|e| e.to_string())?
        .with_file_name("apricot-kits-do");
    if !worker.is_file() {
        return Err("build apricot-kits-work so apricot-kits-do sits beside apricot-kits".into());
    }
    let body = serde_json::to_vec(words).map_err(|e| e.to_string())?;
    let mut child = Command::new(&worker)
        .stdin(Stdio::piped())
        .spawn()
        .map_err(|e| e.to_string())?;
    child
        .stdin
        .take()
        .ok_or("kit worker stdin")?
        .write_all(&body)
        .map_err(|e| e.to_string())?;
    let status = child.wait().map_err(|e| e.to_string())?;
    if status.success() {
        Ok(())
    } else {
        Err("kit command failed".into())
    }
}
