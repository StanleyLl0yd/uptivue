import java.io.InputStream;
import java.nio.file.Path;
import java.security.CodeSigner;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

class VerifyBundle {
    private static boolean signatureMetadata(String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        if (!upper.startsWith("META-INF/")) return false;
        String file = upper.substring("META-INF/".length());
        if (file.contains("/")) return false;
        return file.equals("MANIFEST.MF") || file.endsWith(".SF") ||
            file.endsWith(".RSA") || file.endsWith(".DSA") || file.endsWith(".EC") ||
            file.startsWith("SIG-");
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[1].matches("(?i)[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Usage: VerifyBundle.java <bundle> <expected-cert-sha256>");
        }
        String expected = args[1].toLowerCase(Locale.ROOT);
        Set<String> names = new HashSet<>();
        byte[] buffer = new byte[32768];
        int verified = 0;
        try (JarFile bundle = new JarFile(Path.of(args[0]).toFile(), true)) {
            var entries = bundle.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!names.add(name)) throw new SecurityException("Duplicate archive entry: " + name);
                if (entry.isDirectory() || signatureMetadata(name)) continue;
                try (InputStream stream = bundle.getInputStream(entry)) {
                    while (stream.read(buffer) != -1) { }
                }
                CodeSigner[] signers = entry.getCodeSigners();
                if (signers == null || signers.length != 1) {
                    throw new SecurityException("Expected exactly one signer for: " + name);
                }
                var certificates = signers[0].getSignerCertPath().getCertificates();
                if (certificates.isEmpty() || !(certificates.get(0) instanceof X509Certificate cert)) {
                    throw new SecurityException("Missing signing certificate: " + name);
                }
                cert.checkValidity();
                String actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()));
                if (!actual.equals(expected)) throw new SecurityException("Unexpected signing identity: " + name);
                verified++;
            }
        }
        if (verified == 0) throw new SecurityException("No signed content entries");
        System.out.println("Verified signed bundle content entries: " + verified);
    }
}
