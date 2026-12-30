package com.sojib.sinduk;

import android.content.Context;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONArray;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;

/**
 * Password manager. Archive passwords are kept only when the user turns "Remember passwords" on, encrypted with an
 * AES-256-GCM key that lives in the Android Keystore (never leaves the secure hardware). Nothing is stored in plain text:
 * if the Keystore is unavailable, passwords are simply not saved.
 */
final class Vault {
    private Vault() {}
    static final String ALIAS = "sinduk-passwords";
    /** Screenshot tests: in-memory list instead of the Keystore. */
    static List<String> testList;

    static boolean on(Context c) { return Store.prefs(c).getBoolean("pwRemember", false); }
    static boolean auto(Context c) { return Store.prefs(c).getBoolean("pwAuto", true); }

    static synchronized List<String> list(Context c) {
        if (testList != null) return new ArrayList<>(testList);
        List<String> out = new ArrayList<>();
        String blob = Store.prefs(c).getString("pwVault", null);
        if (blob == null) return out;
        try {
            byte[] all = Base64.decode(blob, Base64.NO_WRAP);
            byte[] iv = new byte[12]; System.arraycopy(all, 0, iv, 0, 12);
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            byte[] plain = ci.doFinal(all, 12, all.length - 12);
            JSONArray a = new JSONArray(new String(plain, "UTF-8"));
            for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
        } catch (Throwable ignore) {}
        return out;
    }

    static synchronized boolean save(Context c, List<String> pws) {
        if (testList != null) { testList.clear(); testList.addAll(pws); return true; }
        try {
            if (pws.isEmpty()) { Store.prefs(c).edit().remove("pwVault").apply(); return true; }
            JSONArray a = new JSONArray(); for (String p : pws) a.put(p);
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = ci.getIV(), enc = ci.doFinal(a.toString().getBytes("UTF-8"));
            byte[] all = new byte[iv.length + enc.length]; System.arraycopy(iv, 0, all, 0, iv.length); System.arraycopy(enc, 0, all, iv.length, enc.length);
            Store.prefs(c).edit().putString("pwVault", Base64.encodeToString(all, Base64.NO_WRAP)).apply();
            return true;
        } catch (Throwable t) { return false; }
    }

    /** Adds a password that worked (newest first) when remembering is on. */
    static void remember(Context c, String pw) {
        if (pw == null || pw.isEmpty() || !on(c)) return;
        List<String> l = list(c); l.remove(pw); l.add(0, pw);
        while (l.size() > 100) l.remove(l.size() - 1);
        save(c, l);
    }
    static void add(Context c, String pw) { List<String> l = list(c); l.remove(pw); l.add(0, pw); save(c, l); }
    static void remove(Context c, String pw) { List<String> l = list(c); l.remove(pw); save(c, l); }
    static void clear(Context c) { save(c, new ArrayList<>()); }

    /** Tries every saved password on a locked archive (when automatic trying is on). */
    static String tryAll(Context c, Engine.Src src, String charset) {
        if (!auto(c)) return null;
        List<String> l = list(c);
        if (l.isEmpty()) return null;
        String pw = Engine.findPassword(src, charset, l);
        if (pw != null) remember(c, pw);
        return pw;
    }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        KeyStore.Entry e = ks.getEntry(ALIAS, null);
        if (e instanceof KeyStore.SecretKeyEntry) return ((KeyStore.SecretKeyEntry) e).getSecretKey();
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        KeyGenParameterSpec.Builder b = new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256);
        if (Build.VERSION.SDK_INT >= 28) b.setUnlockedDeviceRequired(false);
        g.init(b.build());
        return g.generateKey();
    }
}
