package nl.duodeck;

import static nl.duodeck.Net.*;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Vault {
    private static final Object LOCK = new Object();
    private final SharedPreferences prefs;
    private static final String ALIAS = "deck.local.v1";
    static final String ACCOUNT = "account@api.torbox.app";
    Vault(Context context) {
        prefs = context.getSharedPreferences("private", 0);
    }
    private SecretKey secret(boolean recreateOnFailure) throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) {
            try {
                java.security.Key existing = ks.getKey(ALIAS, null);
                if (existing instanceof SecretKey)
                    return (SecretKey) existing;
            } catch (java.security.UnrecoverableKeyException broken) {
                if (!recreateOnFailure)
                    throw broken;
            }
            if (!recreateOnFailure)
                throw new Problem("Beveiligde opslagsleutel ontbreekt. Koppel opnieuw.");
            try {
                ks.deleteEntry(ALIAS);
            } catch (Exception ignored) {
            }
        }
        KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        g.init(new KeyGenParameterSpec
                        .Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes("GCM")
                        .setEncryptionPaddings("NoPadding")
                        .build());
        return g.generateKey();
    }
    void put(String id, String data) throws Exception {
        synchronized (LOCK) {
            require(data.matches("[!-~]{1,512}"), "Ongeldige sleutel.");
            if (!id.equals(ACCOUNT)) {
                String existingAcc = null;
                try {
                    existingAcc = get(ACCOUNT);
                } catch (Exception ignored) {
                }
                require(!data.equals(existingAcc), "Gebruik een aparte bronsleutel.");
            }
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            try {
                c.init(Cipher.ENCRYPT_MODE, secret(true));
            } catch (KeyPermanentlyInvalidatedException invalidated) {
                KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
                ks.load(null);
                ks.deleteEntry(ALIAS);
                c.init(Cipher.ENCRYPT_MODE, secret(true));
            }
            c.updateAAD(utf(id));
            String raw =
                    Base64.encodeToString(c.getIV(), 2) + "." + Base64.encodeToString(c.doFinal(utf(data)), 2);
            require(prefs.edit().putString(id, raw).commit(), "Bewaren van sleutel mislukt.");
        }
    }
    String get(String id) throws Exception {
        synchronized (LOCK) {
            String raw = prefs.getString(id, null);
            if (raw == null)
                return null;
            String[] parts = raw.split("\\.");
            if (parts.length != 2) {
                prefs.edit().remove(id).commit();
                return null;
            }
            try {
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.DECRYPT_MODE, secret(false), new GCMParameterSpec(128, Base64.decode(parts[0], 2)));
                c.updateAAD(utf(id));
                return new String(c.doFinal(Base64.decode(parts[1], 2)), "UTF-8");
            } catch (Problem | BadPaddingException | java.security.InvalidKeyException
                    | java.security.UnrecoverableKeyException | IllegalArgumentException broken) {
                prefs.edit().remove(id).commit();
                return null;
            }
        }
    }
    boolean has(String id) {
        synchronized (LOCK) {
            return prefs.contains(id);
        }
    }
    void remove(String id) {
        synchronized (LOCK) {
            prefs.edit().remove(id).commit();
        }
    }
}
