using System.Windows.Markup;

namespace Sinduk.Core;

/// <summary>Very small localisation layer. English text is the key; Bangla is looked up when the language is "bn".</summary>
public static class Strings
{
    public static bool Bangla => Settings.Current.Language == "bn";

    static readonly Dictionary<string, string> Bn = new()
    {
        ["Home"] = "হোম", ["Browse"] = "ব্রাউজ", ["Create"] = "তৈরি", ["Extract"] = "এক্সট্র্যাক্ট", ["Tools"] = "টুলস",
        ["Settings"] = "সেটিংস", ["Developer"] = "ডেভেলপার",
        ["Drop files or archives here"] = "ফাইল বা আর্কাইভ এখানে ছেড়ে দিন",
        ["Archives open in Browse. Files and folders go to Create."] = "আর্কাইভ ব্রাউজে খুলবে। ফাইল ও ফোল্ডার যাবে তৈরিতে।",
        ["Open archive"] = "আর্কাইভ খুলুন", ["New archive"] = "নতুন আর্কাইভ", ["Extract archive"] = "আর্কাইভ এক্সট্র্যাক্ট",
        ["Test archive"] = "আর্কাইভ পরীক্ষা", ["Quick backup"] = "দ্রুত ব্যাকআপ", ["Recent archives"] = "সাম্প্রতিক আর্কাইভ",
        ["Quick actions"] = "দ্রুত কাজ", ["Clear"] = "মুছুন",
        ["Create archive"] = "আর্কাইভ তৈরি করুন", ["Files and folders"] = "ফাইল ও ফোল্ডার", ["Add files"] = "ফাইল যোগ",
        ["Add folder"] = "ফোল্ডার যোগ", ["Remove"] = "সরান", ["Archive name"] = "আর্কাইভের নাম", ["Format"] = "ফরম্যাট",
        ["Compression level"] = "সংকোচনের মাত্রা", ["Method"] = "পদ্ধতি", ["Dictionary size"] = "ডিকশনারি সাইজ",
        ["Solid archive"] = "সলিড আর্কাইভ", ["CPU threads"] = "সিপিইউ থ্রেড", ["Password"] = "পাসওয়ার্ড",
        ["Encrypt file names"] = "ফাইলের নামও এনক্রিপ্ট", ["Split to volumes"] = "ভলিউমে ভাগ করুন",
        ["Self-extracting (.exe)"] = "সেলফ-এক্সট্র্যাক্টিং (.exe)", ["Delete files after archiving"] = "আর্কাইভের পর ফাইল মুছুন",
        ["Comment"] = "মন্তব্য", ["Exclude"] = "বাদ দিন", ["Profile"] = "প্রোফাইল", ["Save profile"] = "প্রোফাইল সংরক্ষণ",
        ["Extract to"] = "এক্সট্র্যাক্ট করুন", ["Overwrite"] = "ওভাররাইট", ["Keep folder paths"] = "ফোল্ডারের পথ রাখুন",
        ["Test"] = "পরীক্ষা", ["Repair"] = "মেরামত", ["Convert"] = "রূপান্তর", ["Find"] = "খুঁজুন", ["Benchmark"] = "বেঞ্চমার্ক",
        ["Backup"] = "ব্যাকআপ", ["General"] = "সাধারণ", ["Compression defaults"] = "সংকোচনের ডিফল্ট", ["Extraction"] = "এক্সট্র্যাকশন",
        ["Integration"] = "ইন্টিগ্রেশন", ["Appearance"] = "চেহারা", ["Updates"] = "আপডেট", ["Language"] = "ভাষা",
        ["Check for updates"] = "আপডেট দেখুন", ["Theme"] = "থিম", ["Light"] = "লাইট", ["Dark"] = "ডার্ক", ["System"] = "সিস্টেম",
        ["Report a bug"] = "বাগ জানান", ["Rate on GitHub"] = "গিটহাবে রেটিং দিন", ["Donate"] = "ডোনেট", ["Website"] = "ওয়েবসাইট",
        ["Email"] = "ইমেইল", ["Made with care in Doha for everyone."] = "সবার জন্য যত্ন নিয়ে তৈরি।",
        ["Up"] = "উপরে", ["Add"] = "যোগ", ["Delete"] = "মুছুন", ["Rename"] = "নাম বদল", ["Info"] = "তথ্য",
        ["Search in archive"] = "আর্কাইভে খুঁজুন", ["Preview"] = "প্রিভিউ", ["Start"] = "শুরু", ["Cancel"] = "বাতিল",
        ["Pause"] = "বিরতি", ["Resume"] = "চালু", ["Close"] = "বন্ধ", ["OK"] = "ঠিক আছে", ["Browse…"] = "বাছুন…",
        ["Restart Sinduk to apply the language."] = "ভাষা বদলাতে Sinduk আবার চালু করুন।",
    };

    public static string T(string en) => Bangla && Bn.TryGetValue(en, out var b) ? b : en;
}

[MarkupExtensionReturnType(typeof(string))]
public sealed class TrExtension : MarkupExtension
{
    public string Text { get; set; } = "";
    public TrExtension() { }
    public TrExtension(string text) { Text = text; }
    public override object ProvideValue(IServiceProvider serviceProvider) => Strings.T(Text);
}
