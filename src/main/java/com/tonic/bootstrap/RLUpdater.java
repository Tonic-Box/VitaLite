package com.tonic.bootstrap;

import com.google.gson.Gson;
import com.tonic.Static;
import com.tonic.bootstrap.beans.Artifact;
import com.tonic.bootstrap.beans.Bootstrap;
import com.tonic.bootstrap.beans.Platform;
import com.tonic.util.HashUtil;
import com.tonic.util.LauncherVersionUtil;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.tonic.vitalite.Main.REPOSITORY_DIR;

public class RLUpdater
{
    private static Map<String, String> properties;
    private static HttpClient httpClient;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    public static void main(String[] args) throws Exception
    {
        run();
    }

    public static void run() throws IOException, InterruptedException, NoSuchAlgorithmException
    {
        properties = new HashMap<>(); //Properties.fetch();
        properties.put("runelite.launcher.version", LauncherVersionUtil.getLauncherVersion());

        httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .connectTimeout(CONNECT_TIMEOUT)
                .build();

        Bootstrap bootstrap;
        try {
            bootstrap = fetchBootstrap();
        } catch (IOException e) {
            if (!hasJars()) {
                throw e;
            }
            System.err.println("Warning: Could not check RuneLite for updates (" + e + "). Starting with the files already downloaded.");
            return;
        }

        if (!Files.exists(REPOSITORY_DIR)) {
            Files.createDirectories(REPOSITORY_DIR);
        }

        String version = bootstrap.getVersion();
        String forcedVersion = Static.getCliArgs().getTargetBootstrap();
        String target = forcedVersion != null && !forcedVersion.isEmpty() ? forcedVersion : version;

        Map<String, Artifact> expected = new HashMap<>();
        for (Artifact art : bootstrap.getArtifacts()) {
            if (!platformMatches(art)) {
                continue;
            }
            Artifact wanted = new Artifact();
            wanted.setName(retarget(art.getName(), version, target));
            wanted.setPath(retarget(art.getPath(), version, target));
            wanted.setHash(wanted.getName().equals(art.getName()) ? art.getHash() : null);
            expected.put(wanted.getName(), wanted);
        }

        boolean updated = false;
        List<Path> files;
        try (Stream<Path> listing = Files.list(REPOSITORY_DIR))
        {
            files = listing.collect(Collectors.toList());
        }
        for (Path file : files)
        {
            Artifact art = expected.get(file.getFileName().toString());
            if (art == null || (art.getHash() != null && !art.getHash().equalsIgnoreCase(HashUtil.computeSha256(file))))
            {
                delete(file);
                updated = true;
            }
        }

        for (Artifact art : expected.values()) {
            Path localFile = REPOSITORY_DIR.resolve(art.getName());
            if (Files.exists(localFile)) {
                continue;
            }

            System.out.println("Downloading " + art.getName());
            Path part = REPOSITORY_DIR.resolve(art.getName() + ".part");
            downloadFile(art.getPath(), part);

            String downloadedHash = HashUtil.computeSha256(part);
            if (art.getHash() != null && !downloadedHash.equalsIgnoreCase(art.getHash())) {
                Files.delete(part);
                throw new IOException("Hash mismatch for " + art.getName()
                        + " (expected " + art.getHash()
                        + ", got " + downloadedHash + ")");
            }
            Files.move(part, localFile, StandardCopyOption.REPLACE_EXISTING);
            updated = true;
        }

        System.out.println(updated ? "Repository updated to RuneLite " + target + "!" : "Repository is up to date!");
    }

    private static Bootstrap fetchBootstrap() throws IOException, InterruptedException
    {
        HttpRequest bootstrapReq = HttpRequest.newBuilder()
                .uri(URI.create("https://static.runelite.net/bootstrap.json"))
                .header("User-Agent", "RuneLite/" + properties.get("runelite.launcher.version"))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();

        HttpResponse<String> bootstrapRes = httpClient.send(bootstrapReq,
                HttpResponse.BodyHandlers.ofString());

        if (bootstrapRes.statusCode() != 200) {
            throw new IOException("Failed to fetch bootstrap JSON (status=" + bootstrapRes.statusCode() + ")");
        }

        return new Gson().fromJson(bootstrapRes.body(), Bootstrap.class);
    }

    private static boolean hasJars() throws IOException
    {
        if (!Files.isDirectory(REPOSITORY_DIR)) {
            return false;
        }
        try (Stream<Path> listing = Files.list(REPOSITORY_DIR))
        {
            return listing.anyMatch(file -> file.getFileName().toString().endsWith(".jar"));
        }
    }

    private static String retarget(String text, String version, String target)
    {
        return text.replaceAll("(?<=[-/])" + Pattern.quote(version) + "(?=[-./])", Matcher.quoteReplacement(target));
    }

    private static void delete(Path file) throws IOException
    {
        try
        {
            Files.delete(file);
            System.out.println("Deleted: " + file.getFileName());
        }
        catch (IOException e)
        {
            throw new IOException("Could not delete " + file.getFileName() + " to update RuneLite, as another client still has it open; close every VitaLite client and start again", e);
        }
    }

    private static void downloadFile(String url, Path destination)
            throws IOException, InterruptedException
    {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("User-Agent", "RuneLite/" + properties.get("runelite.launcher.version"))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();

        HttpResponse<InputStream> res = httpClient.send(req,
                HttpResponse.BodyHandlers.ofInputStream());

        if (res.statusCode() != 200) {
            throw new IOException("Failed to download " + url
                    + " (status=" + res.statusCode() + ")");
        }

        try (InputStream in = res.body();
             OutputStream out = Files.newOutputStream(destination)) {
            in.transferTo(out);
        }
    }

    private static String getCurrentOS()
    {
        String osName = System.getProperty("os.name").toLowerCase();
        if (osName.contains("win")) {
            return "win";
        } else if (osName.contains("mac")) {
            return "macos";
        } else if (osName.contains("linux")) {
            return "linux";
        }
        return "unknown";
    }

    private static String getCurrentArch()
    {
        String osArch = System.getProperty("os.arch").toLowerCase();
        if (osArch.contains("amd64") || osArch.contains("x86_64")) {
            return "x64";
        } else if (osArch.contains("x86")) {
            return "x86";
        } else if (osArch.contains("aarch64") || osArch.contains("arm64")) {
            return "aarch64";
        }
        return "unknown";
    }

    private static boolean platformMatches(Artifact artifact)
    {
        Platform[] platforms = artifact.getPlatform();

        // If no platform restrictions, artifact applies to all platforms
        if (platforms == null || platforms.length == 0) {
            return true;
        }

        String currentOS = getCurrentOS();
        String currentArch = getCurrentArch();

        // Check if any platform restriction matches current platform
        for (Platform platform : platforms) {
            boolean osMatches = platform.getName() == null || platform.getName().equalsIgnoreCase(currentOS);
            boolean archMatches = platform.getArch() == null || platform.getArch().equalsIgnoreCase(currentArch);

            if (osMatches && archMatches) {
                return true;
            }
        }

        return false;
    }
}
