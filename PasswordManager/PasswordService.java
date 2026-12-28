import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

public class PasswordService {
    private static final byte[] MAGIC = { 'P', 'M', 'V', '1' };
    private static final int SALT_LENGTH = 16;
    private static final int IV_LENGTH = 12;
    private static final int KEY_ITERATIONS = 310_000;
    private static final int KEY_BITS = 256;
    private static final int GCM_TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ArrayList<PasswordEntry> credList = new ArrayList<>();
    private final Path vaultPath;
    private final Path legacyPath;
    private byte[] salt;
    private SecretKeySpec encryptionKey;

    public PasswordService(char[] masterPassword) throws IOException, GeneralSecurityException {
        this(masterPassword, Path.of("passwords.enc"), Path.of("passwords.txt"));
    }

    PasswordService(char[] masterPassword, Path vaultPath, Path legacyPath)
            throws IOException, GeneralSecurityException {
        if (masterPassword == null || masterPassword.length < 12) {
            throw new IllegalArgumentException("La passphrase deve contenere almeno 12 caratteri.");
        }

        this.vaultPath = vaultPath;
        this.legacyPath = legacyPath;
        try {
            if (Files.exists(vaultPath)) {
                loadEncrypted(masterPassword);
            } else {
                salt = new byte[SALT_LENGTH];
                RANDOM.nextBytes(salt);
                encryptionKey = deriveKey(masterPassword, salt);
                if (Files.exists(legacyPath)) {
                    loadLegacyFile();
                }
                persist();
            }
            Files.deleteIfExists(legacyPath);
        } finally {
            Arrays.fill(masterPassword, '\0');
        }
    }

    public ArrayList<PasswordEntry> searchData(String username) {
        ArrayList<PasswordEntry> matches = new ArrayList<>();
        for (PasswordEntry entry : credList) {
            if (entry.username.equals(username)) {
                matches.add(new PasswordEntry(entry.username, entry.website, entry.password));
            }
        }
        return matches;
    }

    public String deleteFromFile(String username, String website) throws IOException {
        for (int i = 0; i < credList.size(); i++) {
            PasswordEntry entry = credList.get(i);
            if (entry.username.equals(username) && entry.website.equals(website)) {
                credList.remove(i);
                try {
                    persist();
                    return "Utente eliminato";
                } catch (IOException e) {
                    credList.add(i, entry);
                    throw e;
                }
            }
        }
        return "Dati non trovati";
    }

    public void addPassword(String username, String website, String password) throws IOException {
        PasswordEntry entry = new PasswordEntry(username, website, password);
        credList.add(entry);
        try {
            persist();
        } catch (IOException e) {
            credList.remove(credList.size() - 1);
            throw e;
        }
    }

    private void loadEncrypted(char[] masterPassword) throws IOException, GeneralSecurityException {
        byte[] contents = Files.readAllBytes(vaultPath);
        int minimumLength = MAGIC.length + SALT_LENGTH + IV_LENGTH + 1;
        if (contents.length < minimumLength || !startsWithMagic(contents)) {
            throw new IOException("Archivio cifrato non valido.");
        }

        int offset = MAGIC.length;
        salt = Arrays.copyOfRange(contents, offset, offset + SALT_LENGTH);
        offset += SALT_LENGTH;
        byte[] iv = Arrays.copyOfRange(contents, offset, offset + IV_LENGTH);
        offset += IV_LENGTH;
        byte[] ciphertext = Arrays.copyOfRange(contents, offset, contents.length);
        encryptionKey = deriveKey(masterPassword, salt);

        byte[] plaintext;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            cipher.updateAAD(MAGIC);
            plaintext = cipher.doFinal(ciphertext);
        } catch (AEADBadTagException e) {
            throw new GeneralSecurityException("Passphrase errata o archivio alterato.", e);
        }

        try {
            readEntries(plaintext);
        } finally {
            Arrays.fill(plaintext, (byte) 0);
        }
    }

    private void loadLegacyFile() throws IOException {
        String username = null;
        String website = null;
        String password = null;

        try (BufferedReader reader = Files.newBufferedReader(legacyPath)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    continue;
                }
                if (line.startsWith("Username: ")) {
                    username = line.substring("Username: ".length());
                } else if (line.startsWith("Website: ")) {
                    website = line.substring("Website: ".length());
                } else if (line.startsWith("Password: ")) {
                    password = line.substring("Password: ".length());
                } else {
                    throw new IOException("Formato del vecchio archivio non riconosciuto.");
                }

                if (username != null && website != null && password != null) {
                    credList.add(new PasswordEntry(username, website, password));
                    username = null;
                    website = null;
                    password = null;
                }
            }
        }

        if (username != null || website != null || password != null) {
            throw new IOException("Il vecchio archivio contiene un record incompleto.");
        }
    }

    private void readEntries(byte[] plaintext) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(plaintext))) {
            int count = input.readInt();
            if (count < 0 || count > 100_000) {
                throw new IOException("Numero di record non valido nell'archivio.");
            }
            for (int i = 0; i < count; i++) {
                credList.add(new PasswordEntry(input.readUTF(), input.readUTF(), input.readUTF()));
            }
            if (input.available() != 0) {
                throw new IOException("Dati aggiuntivi non validi nell'archivio.");
            }
        }
    }

    private void persist() throws IOException {
        byte[] plaintext;
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeInt(credList.size());
            for (PasswordEntry entry : credList) {
                output.writeUTF(entry.username);
                output.writeUTF(entry.website);
                output.writeUTF(entry.password);
            }
            plaintext = bytes.toByteArray();
        }

        byte[] iv = new byte[IV_LENGTH];
        RANDOM.nextBytes(iv);
        byte[] ciphertext;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            cipher.updateAAD(MAGIC);
            ciphertext = cipher.doFinal(plaintext);
        } catch (GeneralSecurityException e) {
            throw new IOException("Impossibile cifrare l'archivio.", e);
        } finally {
            Arrays.fill(plaintext, (byte) 0);
        }

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write(MAGIC);
        bytes.write(salt);
        bytes.write(iv);
        bytes.write(ciphertext);

        Path absoluteVault = vaultPath.toAbsolutePath();
        Files.createDirectories(absoluteVault.getParent());
        Path temporaryFile = Files.createTempFile(absoluteVault.getParent(), "passwords-", ".tmp");
        try {
            setOwnerOnlyPermissions(temporaryFile);
            Files.write(temporaryFile, bytes.toByteArray());
            try {
                Files.move(temporaryFile, absoluteVault,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporaryFile, absoluteVault, StandardCopyOption.REPLACE_EXISTING);
            }
            setOwnerOnlyPermissions(absoluteVault);
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    private static SecretKeySpec deriveKey(char[] password, byte[] salt)
            throws GeneralSecurityException {
        PBEKeySpec keySpec = new PBEKeySpec(password, salt, KEY_ITERATIONS, KEY_BITS);
        try {
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(keySpec).getEncoded();
            try {
                return new SecretKeySpec(key, "AES");
            } finally {
                Arrays.fill(key, (byte) 0);
            }
        } finally {
            keySpec.clearPassword();
        }
    }

    private static boolean startsWithMagic(byte[] contents) {
        for (int i = 0; i < MAGIC.length; i++) {
            if (contents[i] != MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    private static void setOwnerOnlyPermissions(Path path) throws IOException {
        try {
            Set<PosixFilePermission> permissions = EnumSet.of(
                    PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(path, permissions);
        } catch (UnsupportedOperationException ignored) {
            // POSIX permissions are unavailable on some platforms.
        }
    }
}
