package org.thorrecomp.gba;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Portable, bounded request format shared with the desktop builder. */
public final class HomebrewRequest {
    public static final int MAX_BYTES = 262144;
    public static final String REVISION = "de4edf59b872d887046d6a3b005e2df551b6d44c";
    private HomebrewRequest() {}
    public static byte[] readBounded(InputStream stream, int max) throws IOException {
        if (stream == null) throw new IOException("No file data");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = stream.read(buffer)) != -1;) {
            if (n == 0) throw new IOException("Read made no progress");
            if (out.size() > max - n) throw new IOException("File exceeds " + max + " bytes");
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
    public static void validate(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length < 4 || bytes.length > MAX_BYTES || bytes.length % 4 != 0)
            throw new IOException("Use trusted GBA homebrew, 4-byte aligned, at most 256 KiB.");
    }
    public static String hash(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest) hex.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    public static String packageId(String sha) {
        if (!sha.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("Invalid SHA-256");
        return "org.thorrecomp.gba.p" + sha.substring(0, 24);
    }
    public static void export(byte[] program, OutputStream output) throws IOException {
        validate(program);
        String sha = hash(program);
        String json = "{\"schema\":1,\"backend\":\"gba\",\"revision\":\"" + REVISION
            + "\",\"target\":\"android-33-arm64-v8a\",\"sha256\":\"" + sha
            + "\",\"size\":" + program.length + ",\"authorized_homebrew\":true}\n";
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry("request.json"));
            zip.write(json.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("program.bin"));
            zip.write(program);
            zip.closeEntry();
        }
    }
}
