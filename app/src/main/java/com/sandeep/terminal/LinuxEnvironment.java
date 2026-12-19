package com.sandeep.terminal;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.os.Build;
import android.system.Os;
import android.system.OsConstants;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.tukaani.xz.XZInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Installs and launches a Debian userspace through the Android-native PRoot binary. */
public final class LinuxEnvironment {
    private static final String DEBIAN_URL_ARM64 =
            "https://github.com/termux/proot-distro/releases/download/v4.7.0/debian-bookworm-aarch64-pd-v4.7.0.tar.xz";
    private static final String DEBIAN_SHA_ARM64 =
            "4baa32280cc70b67e2c650777c1d974349f0cdf23afaabc305ad3bc6182b8df8";
    private static final String DEBIAN_URL_X64 =
            "https://github.com/termux/proot-distro/releases/download/v4.7.0/debian-bookworm-x86_64-pd-v4.7.0.tar.xz";
    private static final String DEBIAN_SHA_X64 =
            "164932ab77a0b94a8e355c9b68158a5b76d5abef89ada509488c44ff54655d61";

    private LinuxEnvironment() {}

    public static File rootfs(Context context) {
        return new File(new File(context.getFilesDir(), "linux"), "debian");
    }

    public static boolean isInstalled(Context context) {
        File root = rootfs(context);
        return new File(root, ".sandeep-terminal-rootfs").isFile()
                && new File(root, "bin/sh").exists();
    }

    public static void install(Context context, Consumer<String> progress) throws Exception {
        String url;
        String expected;
        String[] abis = Build.SUPPORTED_ABIS;
        if (abis.length == 0) throw new IllegalStateException("Cannot detect this device CPU architecture.");
        if (abis[0].equals("arm64-v8a")) {
            url = DEBIAN_URL_ARM64;
            expected = DEBIAN_SHA_ARM64;
        } else if (abis[0].equals("x86_64")) {
            url = DEBIAN_URL_X64;
            expected = DEBIAN_SHA_X64;
        } else {
            throw new IllegalStateException("Linux environment currently supports ARM64 and x86_64 devices. Detected: " + abis[0]);
        }

        File base = new File(context.getFilesDir(), "linux");
        if (!base.exists() && !base.mkdirs()) throw new IllegalStateException("Cannot create Linux data directory.");
        File archive = new File(base, "debian-rootfs.tar.xz.part");
        File staging = new File(base, "debian.installing");
        File target = rootfs(context);
        if (progress != null) progress.accept("Downloading Debian Bookworm root filesystem (~41 MB)...");
        downloadAndVerify(url, expected, archive, progress);
        deleteRecursively(staging);
        if (!staging.mkdirs()) throw new IllegalStateException("Cannot create temporary root filesystem directory.");

        try {
            if (progress != null) progress.accept("Extracting Debian root filesystem. This may take several minutes...");
            extractRootfs(archive, staging, progress);
            configureRootfs(context, staging);
            File marker = new File(staging, ".sandeep-terminal-rootfs");
            writeText(marker, "Debian Bookworm / termux-proot-distro v4.7.0\n");
            deleteRecursively(target);
            if (!staging.renameTo(target)) throw new IllegalStateException("Could not activate the extracted Debian root filesystem.");
            if (progress != null) progress.accept("Debian installed successfully.");
        } catch (Exception e) {
            deleteRecursively(staging);
            throw e;
        } finally {
            archive.delete();
        }
    }

    private static void downloadAndVerify(String url, String expected, File destination,
                                          Consumer<String> progress) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(20000);
        connection.setReadTimeout(90000);
        connection.setRequestProperty("User-Agent", "Sandeep-Terminal/1.2");
        try {
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new IllegalStateException("Debian download failed: HTTP " + status);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new BufferedInputStream(connection.getInputStream());
                 OutputStream out = new FileOutputStream(destination)) {
                byte[] buffer = new byte[64 * 1024];
                int count;
                long total = 0;
                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                    digest.update(buffer, 0, count);
                    total += count;
                    if (progress != null && total > 0 && total % (8L * 1024L * 1024L) < buffer.length) {
                        progress.accept("Downloaded " + (total / (1024 * 1024)) + " MB...");
                    }
                }
            }
            String actual = toHex(digest.digest());
            if (!expected.equalsIgnoreCase(actual)) {
                destination.delete();
                throw new SecurityException("Debian archive SHA-256 verification failed. Download discarded.");
            }
        } finally {
            connection.disconnect();
        }
    }

    private static void extractRootfs(File archive, File root, Consumer<String> progress) throws Exception {
        List<File> directories = new ArrayList<>();
        List<PendingLink> hardLinks = new ArrayList<>();
        try (InputStream file = new BufferedInputStream(new FileInputStream(archive));
             XZInputStream xz = new XZInputStream(file);
             TarArchiveInputStream tar = new TarArchiveInputStream(xz)) {
            TarArchiveEntry entry;
            long count = 0;
            while ((entry = tar.getNextTarEntry()) != null) {
                String relative = stripArchivePrefix(entry.getName());
                if (relative.isEmpty()) continue;
                File output = safeChild(root, relative);
                if (entry.isDirectory()) {
                    if (!output.exists() && !output.mkdirs()) throw new IllegalStateException("Cannot create " + relative);
                    directories.add(output);
                    continue;
                }
                File parent = output.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IllegalStateException("Cannot create parent for " + relative);
                if (entry.isSymbolicLink()) {
                    output.delete();
                    Os.symlink(entry.getLinkName(), output.getAbsolutePath());
                } else if (entry.isLink()) {
                    hardLinks.add(new PendingLink(output, stripArchivePrefix(entry.getLinkName())));
                } else if (entry.isFile()) {
                    try (OutputStream out = new FileOutputStream(output)) {
                        byte[] buffer = new byte[32 * 1024];
                        int n;
                        while ((n = tar.read(buffer)) != -1) out.write(buffer, 0, n);
                    }
                    chmod(output, entry.getMode());
                }
                count++;
                if (progress != null && count % 5000 == 0) progress.accept("Extracted " + count + " filesystem entries...");
            }
        }
        for (PendingLink link : hardLinks) {
            File source = safeChild(root, link.target);
            if (source.isFile()) {
                try { Os.link(source.getAbsolutePath(), link.output.getAbsolutePath()); }
                catch (Exception ignored) {
                    try (InputStream in = new FileInputStream(source);
                         OutputStream out = new FileOutputStream(link.output)) {
                        byte[] buffer = new byte[32 * 1024];
                        int n;
                        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                    }
                }
            }
        }
        for (int i = directories.size() - 1; i >= 0; i--) {
            File dir = directories.get(i);
            // Rootfs directories remain traversable by the app UID under PRoot.
            if (!dir.setReadable(true, true) || !dir.setWritable(true, true) || !dir.setExecutable(true, true)) {
                chmod(dir, 0755);
            }
        }
        if (!new File(root, "bin/sh").exists() && !new File(root, "usr/bin/sh").exists()) {
            throw new IllegalStateException("The Debian archive did not contain a usable /bin/sh.");
        }
    }

    private static String stripArchivePrefix(String value) {
        String path = value == null ? "" : value.replace('\\', '/');
        while (path.startsWith("./")) path = path.substring(2);
        if (path.equals("debian") || path.equals(".")) return "";
        int slash = path.indexOf('/');
        if (slash >= 0) path = path.substring(slash + 1);
        else return "";
        while (path.startsWith("./")) path = path.substring(2);
        return path;
    }

    private static File safeChild(File root, String relative) throws Exception {
        // Validate archive names lexically. Canonical paths would follow legitimate Debian
        // symlinks such as /bin -> /usr/bin and incorrectly resolve them against Android's /.
        if (relative == null || relative.startsWith("/") || relative.indexOf('\0') >= 0) {
            throw new SecurityException("Unsafe path in Debian archive: " + relative);
        }
        for (String part : relative.split("/")) {
            if (part.equals("..")) throw new SecurityException("Unsafe path in Debian archive: " + relative);
        }
        return new File(root.getAbsoluteFile(), relative);
    }

    private static void configureRootfs(Context context, File root) throws Exception {
        File etc = new File(root, "etc");
        File apt = new File(etc, "apt/apt.conf.d");
        apt.mkdirs();
        File resolver = new File(etc, "resolv.conf");
        resolver.delete();
        writeText(resolver, resolverText(context));
        writeText(new File(etc, "hosts"), "127.0.0.1 localhost\n::1 localhost ip6-localhost ip6-loopback\n");
        writeText(new File(apt, "99sandeep-terminal"), "APT::Sandbox::User \"root\";\n");
        new File(root, "root").mkdirs();
        new File(root, "tmp").mkdirs();
        new File(root, "dev").mkdirs();
        new File(root, "proc").mkdirs();
        new File(root, "sys").mkdirs();
        new File(root, "dev/shm").mkdirs();
        chmod(new File(root, "tmp"), 01777);
    }

    private static String resolverText(Context context) {
        StringBuilder text = new StringBuilder();
        try {
            ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network network = manager == null ? null : manager.getActiveNetwork();
            LinkProperties properties = manager == null || network == null ? null : manager.getLinkProperties(network);
            if (properties != null) {
                for (java.net.InetAddress dns : properties.getDnsServers()) {
                    text.append("nameserver ").append(dns.getHostAddress()).append("\n");
                }
            }
        } catch (Exception ignored) {}
        if (text.length() == 0) text.append("nameserver 8.8.8.8\nnameserver 1.1.1.1\n");
        return text.toString();
    }

    private static void refreshResolver(Context context, File root) throws Exception {
        File resolver = new File(root, "etc/resolv.conf");
        resolver.delete();
        writeText(resolver, resolverText(context));
    }

    private static void writeText(File file, String value) throws Exception {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(value.getBytes("UTF-8"));
        }
        chmod(file, 0644);
    }

    private static void chmod(File file, int mode) {
        try { Os.chmod(file.getAbsolutePath(), mode & 07777); } catch (Exception ignored) {}
    }

    public static boolean isEngineAvailable(Context context) {
        File nativeDir = new File(context.getApplicationInfo().nativeLibraryDir);
        return new File(nativeDir, "libproot.so").isFile()
                && new File(nativeDir, "libproot-loader.so").isFile();
    }

    public static Process startCommand(Context context, String command, String workingDirectory) throws Exception {
        File root = rootfs(context);
        if (!isInstalled(context)) throw new IllegalStateException("Debian is not installed. Run: linux install");
        File nativeDir = new File(context.getApplicationInfo().nativeLibraryDir);
        File proot = new File(nativeDir, "libproot.so");
        File loader = new File(nativeDir, "libproot-loader.so");
        File loader32 = new File(nativeDir, "libproot-loader32.so");
        if (!proot.isFile() || !loader.isFile()) {
            throw new IllegalStateException("PRoot engine is missing from this APK. Rebuild after the PRoot build step succeeds.");
        }
        File temp = new File(context.getCacheDir(), "proot-tmp");
        temp.mkdirs();
        refreshResolver(context, root);

        List<String> args = new ArrayList<>();
        args.add(proot.getAbsolutePath());
        args.add("--kill-on-exit");
        args.add("--link2symlink");
        args.add("--root-id");
        args.add("--rootfs=" + root.getAbsolutePath());
        args.add("--cwd=" + (workingDirectory == null || workingDirectory.isEmpty() ? "/root" : workingDirectory));
        args.add("--bind=/dev");
        args.add("--bind=/proc");
        args.add("--bind=/sys");
        args.add("--bind=/dev/urandom:/dev/random");
        args.add("/usr/bin/env");
        args.add("-i");
        args.add("HOME=/root");
        args.add("USER=root");
        args.add("LOGNAME=root");
        args.add("PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin");
        args.add("LANG=C.UTF-8");
        args.add("TERM=xterm-256color");
        args.add("TMPDIR=/tmp");
        args.add("/bin/bash");
        args.add("-lc");
        args.add(command);

        ProcessBuilder builder = new ProcessBuilder(args).redirectErrorStream(true);
        builder.environment().put("PROOT_LOADER", loader.getAbsolutePath());
        if (loader32.isFile()) builder.environment().put("PROOT_LOADER_32", loader32.getAbsolutePath());
        builder.environment().put("PROOT_TMP_DIR", temp.getAbsolutePath());
        builder.environment().put("TMPDIR", temp.getAbsolutePath());
        return builder.start();
    }

    private static String toHex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        return out.toString();
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        file.delete();
    }

    private static final class PendingLink {
        final File output;
        final String target;
        PendingLink(File output, String target) { this.output = output; this.target = target; }
    }
}
