import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.jar.JarFile;

/** Check the upload signature on every payload entry against the owner's public certificate fingerprint. */
class CheckUpload {
    public static void main(String[] args) throws Exception {
        var athens = ZoneId.of("Europe/Athens");
        if (args.length == 1) {
            System.out.println(LocalDate.ofInstant(Instant.parse(args[0]), athens));
            return;
        }
        System.out.println(LocalDate.now(athens));
        if (args.length == 0) return;
        var expected = HexFormat.of().parseHex(args[1]);
        var digest = MessageDigest.getInstance("SHA-256");
        int count = 0;
        try (var jar = new JarFile(args[0], true)) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (entry.isDirectory() || entry.getName().matches(
                    "(?i)META-INF/(MANIFEST\\.MF|[A-Z0-9_-]{1,8}\\.(SF|RSA|DSA|EC))")) continue;
                try (var stream = jar.getInputStream(entry)) {
                    stream.transferTo(OutputStream.nullOutputStream());
                }
                var signers = entry.getCodeSigners();
                if (signers == null || signers.length != 1) throw new SecurityException("Expected one signer");
                var leaf = (X509Certificate) signers[0].getSignerCertPath().getCertificates().get(0);
                leaf.checkValidity();
                if (!MessageDigest.isEqual(expected, digest.digest(leaf.getEncoded()))) {
                    throw new SecurityException("Unexpected upload certificate");
                }
                count++;
            }
        }
        if (count == 0) throw new SecurityException("Missing bundle payload");
    }
}
