package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** APiX launcher updater. Installs only through Android's confirmation screen. */
final class LauncherUpdateClient {
    static final String EXTRA_UPDATE_JSON = "launcher_update_json";
    private static final String TAG = "LauncherUpdate";
    private static final long MAX_APK_BYTES = 180L * 1024L * 1024L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    interface CheckCallback { void onResult(JSONObject update); }
    interface DownloadCallback {
        void onProgress(int percent);
        void onReady(File apk);
        void onError(String message);
    }

    private LauncherUpdateClient() {}

    static void checkForUpdate(Context context, CheckCallback callback) {
        new Thread(() -> {
            JSONObject available = null;
            try {
                JSONObject update = fetchUpdate();
                if (isNewer(context, update)) available = update;
            } catch (Exception error) {
                Log.w(TAG, "Update check unavailable; Home continues", error);
            }
            JSONObject result = available;
            MAIN.post(() -> callback.onResult(result));
        }, "apix-launcher-update-check").start();
    }

    private static JSONObject fetchUpdate() throws Exception {
        String base = BuildConfig.WORKER_URL == null || BuildConfig.WORKER_URL.trim().isEmpty()
                ? BuildConfig.CLOUD_URL : BuildConfig.WORKER_URL;
        if (base == null || base.trim().isEmpty() || BuildConfig.CLOUD_ANON_KEY == null
                || BuildConfig.CLOUD_ANON_KEY.trim().isEmpty()) return null;
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        URL url = new URL(base + "/rest/v1/system_settings?key=eq.launcherUpdate&select=value");
        if (!"https".equalsIgnoreCase(url.getProtocol()))
            throw new IllegalStateException("Launcher update API must use HTTPS");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(18000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("apikey", BuildConfig.CLOUD_ANON_KEY);
        connection.setRequestProperty("Authorization", "Bearer " + BuildConfig.CLOUD_ANON_KEY);
        connection.setRequestProperty("Accept", "application/json");
        try {
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new IllegalStateException("Update API HTTP " + code);
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) body.append(line);
            }
            String json = body.toString();
            if (connection.getHeaderField("X-Payload-Encryption") != null || looksLikeEnvelope(json))
                json = decryptEnvelope(json, BuildConfig.ENCRYPTION_SECRET_KEY);
            JSONArray rows = new JSONArray(json);
            if (rows.length() == 0) return null;
            Object value = rows.getJSONObject(0).opt("value");
            if (value instanceof JSONObject) return (JSONObject) value;
            if (value instanceof String) return new JSONObject((String) value);
            return null;
        } finally {
            connection.disconnect();
        }
    }

    private static boolean looksLikeEnvelope(String value) {
        String text = value == null ? "" : value.trim();
        return text.startsWith("{") && text.contains("\"iv\"") && text.contains("\"data\"");
    }

    private static String decryptEnvelope(String envelope, String rawKey) throws Exception {
        if (rawKey == null || rawKey.trim().isEmpty())
            throw new IllegalStateException("ENCRYPTION_SECRET_KEY is not configured");
        String keyText = rawKey.trim();
        byte[] key;
        if (keyText.matches("[0-9a-fA-F]{64}")) {
            key = new byte[32];
            for (int i = 0; i < key.length; i++)
                key[i] = (byte) Integer.parseInt(keyText.substring(i * 2, i * 2 + 2), 16);
        } else {
            key = Base64.decode(keyText, Base64.DEFAULT);
        }
        if (key.length != 32) throw new IllegalStateException("Invalid update metadata key");
        JSONObject object = new JSONObject(envelope);
        byte[] iv = Base64.decode(object.getString("iv"), Base64.DEFAULT);
        byte[] encrypted = Base64.decode(object.getString("data"), Base64.DEFAULT);
        if (iv.length != 12) throw new IllegalStateException("Invalid update metadata IV");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    private static boolean isNewer(Context context, JSONObject update) {
        if (update == null || !update.optBoolean("isActive", false)
                || update.optBoolean("deleted", false)) return false;
        String packageName = update.optString("packageName", context.getPackageName()).trim();
        if (!context.getPackageName().equals(packageName)) return false;
        Uri parsed = Uri.parse(update.optString("downloadUrl", "").trim());
        if (!"https".equalsIgnoreCase(parsed.getScheme()) || parsed.getHost() == null) return false;

        long currentCode = currentVersionCode(context);
        long targetCode = update.optLong("targetVersionCode", 0L);
        String targetName = update.optString("versionName", "").trim();
        boolean newer = targetCode > 0
                ? targetCode > currentCode
                : !targetName.isEmpty() && compareVersionNames(targetName, BuildConfig.VERSION_NAME) > 0;
        if (!newer) return false;
        long requiredCode = update.optLong("requiredVersionCode", 0L);
        boolean force = update.optBoolean("forceUpdate", false)
                || (requiredCode > 0 && currentCode < requiredCode);
        try { update.put("_apixForceUpdate", force); } catch (Exception ignored) {}
        return true;
    }

    private static long currentVersionCode(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        } catch (Exception ignored) {
            return BuildConfig.VERSION_CODE;
        }
    }

    private static int compareVersionNames(String left, String right) {
        String[] a = left.split("[^0-9]+");
        String[] b = (right == null ? "" : right).split("[^0-9]+");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            long av = i < a.length ? parseLong(a[i]) : 0;
            long bv = i < b.length ? parseLong(b[i]) : 0;
            if (av != bv) return av < bv ? -1 : 1;
        }
        return 0;
    }

    private static long parseLong(String value) {
        try { return value == null || value.isEmpty() ? 0 : Long.parseLong(value); }
        catch (NumberFormatException ignored) { return 0; }
    }

    static void download(Context context, JSONObject update, DownloadCallback callback) {
        new Thread(() -> {
            HttpURLConnection connection = null;
            File partial = null;
            try {
                URL url = new URL(update.optString("downloadUrl", "").trim());
                if (!"https".equalsIgnoreCase(url.getProtocol()))
                    throw new IllegalStateException("APK download must use HTTPS");
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(60000);
                connection.setInstanceFollowRedirects(true);
                int response = connection.getResponseCode();
                if (response < 200 || response >= 300
                        || !"https".equalsIgnoreCase(connection.getURL().getProtocol()))
                    throw new IllegalStateException("APK download HTTP/redirect error");
                long total = connection.getContentLengthLong();
                if (total > MAX_APK_BYTES) throw new IllegalStateException("APK is too large");

                File directory = new File(context.getFilesDir(), "updates");
                if (!directory.exists() && !directory.mkdirs())
                    throw new IllegalStateException("Cannot create update directory");
                partial = new File(directory, "launcher-update.apk.part");
                File target = new File(directory, "launcher-update.apk");
                if (partial.exists()) partial.delete();

                long written = 0;
                byte[] buffer = new byte[16384];
                try (InputStream input = connection.getInputStream();
                     FileOutputStream output = new FileOutputStream(partial)) {
                    int count;
                    int previous = -1;
                    while ((count = input.read(buffer)) != -1) {
                        written += count;
                        if (written > MAX_APK_BYTES) throw new IllegalStateException("APK is too large");
                        output.write(buffer, 0, count);
                        if (total > 0) {
                            int percent = (int) Math.min(100, (written * 100L) / total);
                            if (percent != previous) {
                                previous = percent;
                                int progress = percent;
                                MAIN.post(() -> callback.onProgress(progress));
                            }
                        }
                    }
                    output.flush();
                }
                if (!partial.isFile() || partial.length() == 0)
                    throw new IllegalStateException("Downloaded APK is empty");
                String expectedSha = update.optString("sha256", "").trim().toLowerCase(Locale.ROOT);
                if (!expectedSha.matches("[0-9a-f]{64}") || !expectedSha.equals(sha256(partial)))
                    throw new IllegalStateException("APK SHA-256 mismatch");
                verifyPackageAndSignature(context, partial, update);
                if (target.exists() && !target.delete())
                    throw new IllegalStateException("Cannot replace previous update");
                if (!partial.renameTo(target))
                    throw new IllegalStateException("Cannot finalize downloaded APK");
                MAIN.post(() -> callback.onReady(target));
            } catch (Exception error) {
                if (partial != null && partial.exists()) partial.delete();
                Log.e(TAG, "Update download or validation failed", error);
                String message = error.getMessage() == null ? "Update validation failed" : error.getMessage();
                MAIN.post(() -> callback.onError(message));
            } finally {
                if (connection != null) connection.disconnect();
            }
        }, "apix-launcher-update-download").start();
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[32768];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        StringBuilder result = new StringBuilder();
        for (byte value : digest.digest()) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    private static void verifyPackageAndSignature(Context context, File apk, JSONObject update) throws Exception {
        PackageManager pm = context.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo archive = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        if (archive == null || archive.packageName == null)
            throw new IllegalStateException("APK manifest could not be read");
        String expectedPackage = update.optString("packageName", context.getPackageName()).trim();
        if (!context.getPackageName().equals(archive.packageName)
                || !context.getPackageName().equals(expectedPackage))
            throw new IllegalStateException("APK package does not match this launcher");
        long downloadedCode = Build.VERSION.SDK_INT >= 28 ? archive.getLongVersionCode() : archive.versionCode;
        long currentCode = currentVersionCode(context);
        long targetCode = update.optLong("targetVersionCode", 0L);
        if (downloadedCode <= currentCode || (targetCode > 0 && downloadedCode != targetCode))
            throw new IllegalStateException("APK versionCode does not match the published update");
        PackageInfo installed = pm.getPackageInfo(context.getPackageName(), flags);
        if (!signatures(archive).equals(signatures(installed)))
            throw new IllegalStateException("APK signing certificate does not match the installed launcher");
    }

    private static Set<String> signatures(PackageInfo info) throws Exception {
        Signature[] values = Build.VERSION.SDK_INT >= 28 && info.signingInfo != null
                ? info.signingInfo.getApkContentsSigners() : info.signatures;
        if (values == null || values.length == 0)
            throw new IllegalStateException("APK signing certificate is missing");
        Set<String> result = new TreeSet<>();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (Signature signature : values) {
            byte[] hash = digest.digest(signature.toByteArray());
            StringBuilder text = new StringBuilder();
            for (byte value : hash) text.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            result.add(text.toString());
        }
        return result;
    }

    static void openInstaller(Activity activity, File apk) throws Exception {
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls())
            throw new SecurityException("Unknown-source install permission is not enabled");
        Uri uri = FileProvider.getUriForFile(activity,
                activity.getPackageName() + ".updateprovider", apk);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(intent);
    }
}
