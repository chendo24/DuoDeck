package nl.duodeck;

import static nl.duodeck.Net.*;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Vault {
    private final SharedPreferences prefs;
    private static final String ALIAS = "deck.local.v1";
    static final String ACCOUNT = "account@api.torbox.app";
    static final String REAL_DEBRID = "account@api.real-debrid.com";
    static final String ALL_DEBRID = "account@api.alldebrid.com";
    Vault(Context context) {
        prefs = context.getSharedPreferences("private", 0);
    }
    private SecretKey secret() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS))
            return (SecretKey) ks.getKey(ALIAS, null);
        KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        g.init(new KeyGenParameterSpec
                        .Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes("GCM")
                        .setEncryptionPaddings("NoPadding")
                        .build());
        return g.generateKey();
    }
    synchronized void put(String id, String data) throws Exception {
        require(data.matches("[!-~]{1,512}"), "Ongeldige sleutel.");
        if (!id.equals(ACCOUNT) && !id.equals(REAL_DEBRID) && !id.equals(ALL_DEBRID))
            require(!data.equals(get(ACCOUNT)), "Gebruik een aparte bronsleutel.");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, secret());
        c.updateAAD(utf(id));
        String raw =
                Base64.encodeToString(c.getIV(), 2) + "." + Base64.encodeToString(c.doFinal(utf(data)), 2);
        require(prefs.edit().putString(id, raw).commit(), "Bewaren van sleutel mislukt.");
    }
    synchronized String get(String id) throws Exception {
        String raw = prefs.getString(id, null);
        if (raw == null)
            return null;
        String[] parts = raw.split("\\.");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, secret(), new GCMParameterSpec(128, Base64.decode(parts[0], 2)));
        c.updateAAD(utf(id));
        return new String(c.doFinal(Base64.decode(parts[1], 2)), "UTF-8");
    }
    boolean has(String id) {
        return prefs.contains(id);
    }
    synchronized void remove(String id) {
        prefs.edit().remove(id).commit();
    }
}
