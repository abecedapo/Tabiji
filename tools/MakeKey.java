import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

/**
 * Makes the key that signs every release. Run it once, on your own computer, with JDK 17 or newer:
 *
 *     java tools/MakeKey.java "C:\Tabiji key"
 *
 * It writes two files there: the key, and a note with everything that GitHub and a local build need to know.
 * Keep both in two places, and never in this repository. A lost key means that nobody can update the app any more.
 */
public class MakeKey {
    public static void main(String[] args) throws Exception {
        Path folder = Path.of(args.length > 0 ? args[0] : System.getProperty("user.home") + "/Tabiji key").toAbsolutePath().normalize();
        Path key = folder.resolve("tabiji-release.jks"), note = folder.resolve("tabiji-release.txt");
        for (Path up = folder; up != null; up = up.getParent()) if (Files.exists(up.resolve(".git"))) stop("Choose a folder outside of a Git repository, so that the key never gets published.");
        if (Files.exists(key) || Files.exists(note)) stop("There is already a key in " + folder + ". It stays as it is.");
        Files.createDirectories(folder);

        String letters = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        StringBuilder password = new StringBuilder();
        SecureRandom random = new SecureRandom();
        for (int i = 0; i < 32; i++) password.append(letters.charAt(random.nextInt(letters.length())));

        boolean windows = System.getProperty("os.name").startsWith("Windows");
        ProcessBuilder make = new ProcessBuilder(List.of(
            Path.of(System.getProperty("java.home"), "bin", windows ? "keytool.exe" : "keytool").toString(),
            "-genkeypair", "-keystore", key.toString(), "-storetype", "PKCS12", "-alias", "tabiji", "-storepass:env", "KEY_PASSWORD",
            "-keyalg", "RSA", "-keysize", "4096", "-validity", "18250", "-dname", "CN=Tabiji"));
        make.environment().put("KEY_PASSWORD", password.toString());
        if (make.inheritIO().start().waitFor() != 0) stop("The key could not be made.");

        Files.writeString(note, """
            Tabiji release key. Keep this file and tabiji-release.jks in two safe places, and show them to nobody.

            For GitHub: Settings, Secrets and variables, Actions, New repository secret. One secret for each name.

            RELEASE_KEYSTORE_PASSWORD
            %s

            RELEASE_KEYSTORE_BASE64
            %s

            For a build on your own computer, these lines go into signing.properties:

            RELEASE_KEYSTORE_FILE=%s
            RELEASE_KEY_ALIAS=tabiji
            RELEASE_KEYSTORE_PASSWORD=%s
            """.formatted(password, Base64.getEncoder().encodeToString(Files.readAllBytes(key)), key.toString().replace('\\', '/'), password));
        System.out.println("The key is ready. Open this file and follow it: " + note);
    }

    private static void stop(String why) {
        System.err.println(why);
        System.exit(1);
    }
}
