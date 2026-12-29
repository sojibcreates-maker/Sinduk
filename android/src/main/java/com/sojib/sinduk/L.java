package com.sojib.sinduk;

import android.content.Context;
import java.util.HashMap;
import java.util.Map;

/** English / Bangla labels. Bangla covers the main labels; technical details stay English. */
final class L {
    static boolean bn;
    private static final Map<String, String> B = new HashMap<>();
    static void apply(Context c) { bn = "bn".equals(Store.prefs(c).getString("lang", "en")); }

    /** Returns Bangla for the English text when Bangla is on and a translation exists. */
    static String t(String en) { if (!bn) return en; String b = B.get(en); return b == null ? en : b; }
    static String f(String en, Object... a) { return String.format(java.util.Locale.US, t(en), a); }

    private static void b(String en, String bn) { B.put(en, bn); }
    static {
        b("Home", "হোম"); b("Browse", "ব্রাউজ"); b("Create", "তৈরি"); b("Tools", "টুলস"); b("Settings", "সেটিংস");
        b("Good morning", "শুভ সকাল"); b("Good afternoon", "শুভ দুপুর"); b("Good evening", "শুভ সন্ধ্যা"); b("Good night", "শুভ রাত্রি");
        b("RAR, ZIP, 7z, TAR, ISO and 30+ formats", "RAR, ZIP, 7z, TAR, ISO সহ ৩০+ ফরম্যাট");
        b("Open or compress files", "ফাইল খুলুন বা কম্প্রেস করুন"); b("Archives open, files get packed", "আর্কাইভ খুলবে, ফাইল প্যাক হবে");
        b("Pick files", "ফাইল বাছুন"); b("Browse storage", "স্টোরেজ দেখুন");
        b("Extract", "এক্সট্র্যাক্ট"); b("Compress", "কম্প্রেস"); b("Test", "টেস্ট"); b("Convert", "কনভার্ট");
        b("Recent archives", "সাম্প্রতিক আর্কাইভ"); b("See all", "সব দেখুন"); b("Internal storage", "ইন্টারনাল স্টোরেজ");
        b("No recent archives yet", "এখনো কোনো আর্কাইভ খোলা হয়নি"); b("Archives you open show up here", "যে আর্কাইভ খুলবেন সেটা এখানে দেখাবে");
        b("Media", "মিডিয়া"); b("Archives", "আর্কাইভ"); b("Other", "অন্যান্য"); b("Apps", "অ্যাপ");
        b("Search in archive", "আর্কাইভে খুঁজুন"); b("Original", "আসল"); b("Packed", "প্যাকড"); b("Saved", "সাশ্রয়");
        b("Preview", "প্রিভিউ"); b("Share", "শেয়ার"); b("selected", "নির্বাচিত"); b("items", "আইটেম"); b("item", "আইটেম");
        b("New archive", "নতুন আর্কাইভ"); b("Archive name", "আর্কাইভের নাম"); b("Format", "ফরম্যাট"); b("Compression level", "কম্প্রেশন লেভেল");
        b("Password", "পাসওয়ার্ড"); b("Encrypt file names", "ফাইলের নাম লুকান"); b("Hide the file list without the password", "পাসওয়ার্ড ছাড়া ফাইল তালিকা দেখা যাবে না");
        b("Split into volumes", "ভলিউমে ভাগ করুন"); b("Delete originals after packing", "প্যাক করার পর মূল ফাইল মুছুন"); b("Create archive", "আর্কাইভ তৈরি করুন");
        b("Extracting", "এক্সট্র্যাক্ট হচ্ছে"); b("Compressing", "কম্প্রেস হচ্ছে"); b("Testing", "টেস্ট হচ্ছে"); b("Converting", "কনভার্ট হচ্ছে");
        b("Keeps running in the background", "ব্যাকগ্রাউন্ডেও চলতে থাকবে"); b("Speed", "গতি"); b("Remaining", "বাকি"); b("Elapsed", "সময় গেছে");
        b("Pause", "থামান"); b("Resume", "চালু করুন"); b("Cancel", "বাতিল"); b("Waiting", "অপেক্ষায়"); b("Done", "সম্পন্ন");
        b("Theme", "থিম"); b("Light", "লাইট"); b("Dark", "ডার্ক"); b("System", "সিস্টেম"); b("Language", "ভাষা"); b("Files", "ফাইল");
        b("Extract to", "এক্সট্র্যাক্ট করার জায়গা"); b("All files access", "সব ফাইলের অনুমতি"); b("To open archives anywhere", "যেকোনো জায়গার আর্কাইভ খুলতে");
        b("Allowed", "অনুমতি আছে"); b("Allow", "অনুমতি দিন"); b("Progress notification", "প্রগ্রেস নোটিফিকেশন"); b("Work continues in background", "কাজ ব্যাকগ্রাউন্ডে চলবে");
        b("Remember recent archives", "সাম্প্রতিক আর্কাইভ মনে রাখুন"); b("About", "সম্পর্কে"); b("Check for updates", "আপডেট দেখুন");
        b("Developer", "ডেভেলপার"); b("links & support", "লিংক ও সাপোর্ট"); b("up to date", "সর্বশেষ সংস্করণ");
        b("Find me", "আমাকে খুঁজুন"); b("Support Sinduk", "সিন্দুককে সাপোর্ট করুন"); b("Maker of Sinduk", "সিন্দুকের নির্মাতা");
        b("Write to me", "আমাকে লিখুন"); b("Report a bug", "সমস্যা জানান"); b("Rate Sinduk", "সিন্দুককে রেটিং দিন"); b("Buy a coffee", "এক কাপ কফি দিন"); b("From Bangladesh", "বাংলাদেশ থেকে");
        b("Check updates", "আপডেট দেখুন"); b("7-Zip engine inside", "ভেতরে 7-Zip ইঞ্জিন");
        b("Test archive", "আর্কাইভ টেস্ট"); b("Convert archive", "আর্কাইভ কনভার্ট"); b("Archive info", "আর্কাইভের তথ্য"); b("Extract archive", "আর্কাইভ এক্সট্র্যাক্ট");
        b("Pick an archive", "একটি আর্কাইভ বাছুন"); b("Open", "খুলুন"); b("Close", "বন্ধ");
        b("Enter password", "পাসওয়ার্ড দিন"); b("Wrong password", "ভুল পাসওয়ার্ড"); b("This archive is locked", "এই আর্কাইভটি লক করা");
        b("Update available", "আপডেট আছে"); b("Download & install", "ডাউনলোড ও ইনস্টল"); b("Later", "পরে"); b("What's new", "নতুন কী আছে");
        b("Extract all", "সব এক্সট্র্যাক্ট"); b("If a file exists", "ফাইল আগে থেকে থাকলে"); b("Overwrite", "ওভাররাইট"); b("Skip", "বাদ দিন"); b("Keep both", "দুটোই রাখুন");
        b("Storage", "স্টোরেজ"); b("Folder", "ফোল্ডার"); b("Empty folder", "খালি ফোল্ডার"); b("Select", "নির্বাচন");
        b("Add files", "ফাইল যোগ করুন"); b("Continue", "চালিয়ে যান"); b("Nothing selected yet", "এখনো কিছু বাছা হয়নি");
        b("Pick files or folders to pack into an archive", "আর্কাইভে প্যাক করতে ফাইল বা ফোল্ডার বাছুন"); b("Clear", "মুছুন");
        b("Activity", "কার্যক্রম"); b("Find archives", "আর্কাইভ খুঁজুন"); b("Open folder", "ফোল্ডার খুলুন"); b("Failed", "ব্যর্থ"); b("Cancelled", "বাতিল হয়েছে");
        b("Sort by", "সাজান"); b("Name", "নাম"); b("Size", "সাইজ"); b("Type", "ধরন"); b("Date", "তারিখ");
        b("Allow all files access", "সব ফাইলের অনুমতি দিন");
        b("Sinduk needs All files access to open archives in any folder and save extracted files next to them. Nothing leaves your phone.",
          "যেকোনো ফোল্ডারের আর্কাইভ খুলতে আর এক্সট্র্যাক্ট করা ফাইল পাশে রাখতে সিন্দুকের সব ফাইলের অনুমতি লাগবে। কোনো কিছু ফোনের বাইরে যায় না।");
        b("Pick files instead", "এর বদলে ফাইল বাছুন");
    }
}
