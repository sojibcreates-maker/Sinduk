## Sinduk Archiver 1.0.1 — Windows 11 right-click menu · উইন্ডোজ ১১ রাইট-ক্লিক মেনু

**English**

Sinduk now appears **directly in the Windows 11 right-click menu** — no more digging under “Show more options”.
Right-click any file or folder → **Sinduk** →

- for archives: **Open with Sinduk**, **Extract here**, **Extract to "name\\"**, **Extract files…**, **Test archive**
- for anything: **Add to archive…**, **Add to "name.zip"**, **Add to "name.7z"**

The entries have icons, show the real file names, and switch to Bangla when Sinduk's language is Bangla.

What changed
- New Windows 11 menu handler (native `IExplorerCommand`, x64 and ARM64), registered through a small signed Windows package.
  While installing, **Windows asks once for administrator permission** — that lets Windows trust Sinduk's menu certificate. If you say No, Sinduk still works and the menu stays under “Show more options”.
- The classic menu (Windows 10 and “Show more options”) now covers every archive type Sinduk opens (.tbz2, .lz, .jar, .apk, .msi, .vhdx, .dmg, .r00 …), uses icons, and is registered for the signed-in user even when you choose “Install for all users”.
- Portable version: **Settings → Integration → Add to Explorer menu** does the same for your user account.
- Very large selections (thousands of files) are handed over in one go.
- Uninstalling removes the menu, the Windows package and the certificate.
- The in-app updater now reads the correct version number.

**বাংলা**

এখন **উইন্ডোজ ১১-এর রাইট-ক্লিক মেনুতেই সরাসরি সিন্দুক** দেখা যাবে — “Show more options”-এ যেতে হবে না।
যেকোনো ফাইল বা ফোল্ডারে রাইট-ক্লিক → **সিন্দুক** →

- আর্কাইভে: **সিন্দুক দিয়ে খুলুন**, **এখানে এক্সট্র্যাক্ট করুন**, **"নাম\\" ফোল্ডারে এক্সট্র্যাক্ট করুন**, **ফাইল এক্সট্র্যাক্ট করুন…**, **আর্কাইভ পরীক্ষা করুন**
- যেকোনো কিছুতে: **আর্কাইভে যোগ করুন…**, **"নাম.zip"-এ যোগ করুন**, **"নাম.7z"-এ যোগ করুন**

নতুন কী
- উইন্ডোজ ১১-এর নতুন মেনুর জন্য আলাদা হ্যান্ডলার (x64 ও ARM64)। ইনস্টলের সময় **উইন্ডোজ একবার অ্যাডমিন অনুমতি চাইবে** — এতে সিন্দুকের মেনু-সার্টিফিকেট বিশ্বস্ত হয়। “No” দিলেও অ্যাপ চলবে, মেনু থাকবে “Show more options”-এ।
- পুরোনো (ক্লাসিক) মেনু এখন সব ধরনের আর্কাইভে আসে, আইকনসহ।
- পোর্টেবল ভার্সনে: **Settings → Integration → Add to Explorer menu**।
- আনইনস্টল করলে মেনু, প্যাকেজ আর সার্টিফিকেট সব মুছে যায়।

**Download · ডাউনলোড**
- **Sinduk-1.0.1-setup.exe** — installer · ইনস্টলার (already installed? Sinduk updates itself · আগে থেকে থাকলে অ্যাপ নিজেই আপডেট নেবে)
- **Sinduk-1.0.1-portable-x64.zip** — portable · পোর্টেবল

The app is not code-signed yet, so SmartScreen may show “Windows protected your PC” → **More info → Run anyway**.
