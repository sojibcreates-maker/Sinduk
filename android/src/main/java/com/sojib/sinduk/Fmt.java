package com.sojib.sinduk;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Formatting and file-type helpers shared by the screens. */
final class Fmt {
    private Fmt() {}

    static String left(long ms) { long s = Math.max(0, ms / 1000); return s < 60 ? s + " s left" : s < 3600 ? (s / 60) + " min left" : (s / 3600) + " h left"; }
    static String clock(long ms) { long s = Math.max(0, ms / 1000); return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) : String.format(Locale.US, "%d:%02d", s / 60, s % 60); }
    static String date(long t) { return t <= 0 ? "" : new SimpleDateFormat("d MMM yyyy", Locale.US).format(new Date(t)); }
    static String ext(String n) { int d = n.lastIndexOf('.'); return d < 0 ? "" : n.substring(d + 1).toLowerCase(Locale.ROOT); }

    static boolean isImage(String n) { switch (ext(n)) { case "png": case "jpg": case "jpeg": case "gif": case "webp": case "bmp": case "heic": case "heif": return true; default: return false; } }
    static boolean isText(String n) {
        switch (ext(n)) {
            case "txt": case "md": case "log": case "json": case "xml": case "csv": case "ini": case "cfg": case "conf": case "properties": case "yml": case "yaml":
            case "html": case "htm": case "css": case "js": case "ts": case "java": case "kt": case "kts": case "gradle": case "c": case "h": case "cpp": case "py": case "sh": case "bat":
            case "cs": case "go": case "rs": case "php": case "sql": case "srt": case "toml": case "gitignore": return true;
            default: return n.toLowerCase(Locale.ROOT).matches("(readme|license|licence|changelog|makefile|dockerfile)");
        }
    }
    static boolean isCode(String n) { switch (ext(n)) { case "java": case "kt": case "kts": case "gradle": case "js": case "ts": case "py": case "c": case "h": case "cpp": case "cs": case "go": case "rs": case "php": case "sh": case "html": case "css": case "json": case "xml": case "yml": case "yaml": case "sql": return true; default: return false; } }
    static boolean isVideo(String n) { switch (ext(n)) { case "mp4": case "mkv": case "mov": case "avi": case "webm": case "3gp": case "m4v": return true; default: return false; } }
    static boolean isAudio(String n) { switch (ext(n)) { case "mp3": case "wav": case "flac": case "ogg": case "m4a": case "aac": case "opus": case "wma": return true; default: return false; } }

    /** {icon, tone, kind label} for a file name. */
    static String[] kind(String n, boolean dir, boolean locked) {
        if (dir) return new String[]{"folder", "amber", L.t("Folder")};
        if (locked) return new String[]{"file", "slate", L.t("Locked")};
        if (isImage(n)) return new String[]{"image", "pink", ext(n).toUpperCase(Locale.ROOT) + " " + L.t("image")};
        if (isVideo(n)) return new String[]{"file-video", "purple", L.t("Video")};
        if (isAudio(n)) return new String[]{"file-music", "rust", L.t("Audio")};
        if (isCode(n)) return new String[]{"file-code", "teal", L.t("Source")};
        if (isText(n)) return new String[]{"file-text", "blue", L.t("Text")};
        if (Engine.isArchiveName(n)) return new String[]{"file-archive", "violet", L.t("Archive")};
        if (ext(n).equals("apk")) return new String[]{"package", "green", L.t("App")};
        if (ext(n).equals("pdf")) return new String[]{"file-text", "red", "PDF"};
        return new String[]{"file", "slate", ext(n).isEmpty() ? L.t("File") : ext(n).toUpperCase(Locale.ROOT) + " " + L.t("file")};
    }

    static String archiveTone(String fmt) {
        if (fmt == null) return "blue";
        switch (fmt) { case "RAR": case "RAR5": return "purple"; case "ZIP": return "green"; case "TAR": case "TAR.GZ": case "TAR.XZ": case "TAR.BZ2": case "GZ": case "XZ": case "BZ2": return "orange"; default: return "blue"; }
    }

    static String bnDigits(String s) {
        if (!L.bn) return s;
        StringBuilder b = new StringBuilder(); for (char c : s.toCharArray()) b.append(c >= '0' && c <= '9' ? (char) ('০' + (c - '0')) : c); return b.toString();
    }
}
