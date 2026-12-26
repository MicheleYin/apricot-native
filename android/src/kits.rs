//! Kit calls from the launcher. The game process also lays installed kits
//! over the bundled titles before it reads a profile.

use std::path::Path;

use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jboolean, jstring};
use jni::JNIEnv;

fn text(env: JNIEnv, text: &str) -> jstring {
    env.new_string(text).map_or(std::ptr::null_mut(), JString::into_raw)
}

fn string(env: &mut JNIEnv, value: JString) -> String {
    env.get_string(&value).map(String::from).unwrap_or_default()
}

/// Lay kits in files/kits over files/titles-bundled into files/titles.
pub fn materialize_app(files: &Path) {
    let bundled = files.join("titles-bundled");
    let kits = files.join("kits");
    let live = files.join("titles");
    if !bundled.is_dir() {
        return;
    }
    if let Err(error) = apricot_kits::materialize(&bundled, &kits, &live) {
        log::warn!("could not lay game kits over the bundled titles, {error}");
    }
}

#[no_mangle]
extern "system" fn Java_com_micheleyin_apricotnative_GameKits_nativeMaterialize(
    mut env: JNIEnv,
    _class: JClass,
    files: JString,
) -> jstring {
    let files = string(&mut env, files);
    materialize_app(Path::new(&files));
    text(env, "")
}

#[no_mangle]
extern "system" fn Java_com_micheleyin_apricotnative_GameKits_nativeInstall<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    files: JString<'a>,
    kit: JByteArray<'a>,
    trusted: jboolean,
) -> jstring {
    let files = string(&mut env, files);
    let bytes = match env.convert_byte_array(&kit) {
        Ok(bytes) => bytes,
        Err(error) => return text(env, &error.to_string()),
    };
    match apricot_kits::install(Path::new(&files).join("kits").as_path(), &bytes, trusted != 0) {
        Ok(installed) => {
            materialize_app(Path::new(&files));
            text(env, &format!("ok\t{}\t{}\t{}", installed.title, installed.version, installed.name))
        }
        Err(error) => text(env, &error.to_string()),
    }
}

#[no_mangle]
extern "system" fn Java_com_micheleyin_apricotnative_GameKits_nativeInspect<'a>(
    env: JNIEnv<'a>,
    _class: JClass<'a>,
    kit: JByteArray<'a>,
) -> jstring {
    let bytes = match env.convert_byte_array(&kit) {
        Ok(bytes) => bytes,
        Err(error) => return text(env, &error.to_string()),
    };
    match apricot_kits::inspect(&bytes, &apricot_kits::root_public_key()) {
        Ok(kit) => {
            let missing = apricot_kits::Features::missing(&kit.needs).unwrap_or_default();
            text(
                env,
                &format!(
                    "ok\t{}\t{}\t{}\t{}\t{}",
                    kit.title,
                    kit.version,
                    if kit.signed { "signed" } else { "unsigned" },
                    kit.name,
                    missing
                ),
            )
        }
        Err(error) => text(env, &error.to_string()),
    }
}

#[no_mangle]
extern "system" fn Java_com_micheleyin_apricotnative_GameKits_nativeGoBack<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    files: JString<'a>,
    title: JString<'a>,
) -> jstring {
    let files = string(&mut env, files);
    let title = string(&mut env, title);
    match apricot_kits::go_back(&Path::new(&files).join("kits"), &title) {
        Ok(()) => {
            materialize_app(Path::new(&files));
            text(env, "")
        }
        Err(error) => text(env, &error.to_string()),
    }
}

#[no_mangle]
extern "system" fn Java_com_micheleyin_apricotnative_GameKits_nativeRemove<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    files: JString<'a>,
    title: JString<'a>,
) -> jstring {
    let files = string(&mut env, files);
    let title = string(&mut env, title);
    match apricot_kits::remove(&Path::new(&files).join("kits"), &title) {
        Ok(()) => {
            materialize_app(Path::new(&files));
            text(env, "")
        }
        Err(error) => text(env, &error.to_string()),
    }
}

#[no_mangle]
extern "system" fn Java_com_micheleyin_apricotnative_GameKits_nativeInstalled(
    mut env: JNIEnv,
    _class: JClass,
    files: JString,
) -> jstring {
    let files = string(&mut env, files);
    let lines: Vec<String> = apricot_kits::installed(&Path::new(&files).join("kits"))
        .into_iter()
        .map(|kit| format!("{}\t{}\t{}\t{}", kit.title, kit.version, if kit.signed { "signed" } else { "unsigned" }, kit.name))
        .collect();
    text(env, &lines.join("\n"))
}

#[no_mangle]
extern "system" fn Java_com_micheleyin_apricotnative_GameKits_nativeDigest<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    titles: JString<'a>,
    title: JString<'a>,
) -> jstring {
    let titles = string(&mut env, titles);
    let title = string(&mut env, title);
    text(env, &apricot_kits::build_digest(Path::new(&titles), &title))
}

#[no_mangle]
extern "system" fn Java_com_micheleyin_apricotnative_GameKits_nativeOffers(
    mut env: JNIEnv,
    _class: JClass,
    files: JString,
    feed: JString,
) -> jstring {
    let files = string(&mut env, files);
    let feed = string(&mut env, feed);
    match apricot_kits::parse_feed(&feed) {
        Ok(feed) => {
            let installed = apricot_kits::installed(&Path::new(&files).join("kits"));
            let lines: Vec<String> = apricot_kits::offers(&feed, &installed)
                .into_iter()
                .map(|kit| format!("{}\t{}\t{}\t{}\t{}", kit.title, kit.version, kit.url, kit.sha256, kit.name))
                .collect();
            text(env, &lines.join("\n"))
        }
        Err(error) => text(env, &error),
    }
}

