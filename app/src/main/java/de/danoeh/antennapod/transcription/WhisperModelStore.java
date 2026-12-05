package de.danoeh.antennapod.transcription;

import android.content.Context;
import android.os.SystemClock;
import android.os.StatFs;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Parakeet TDT 0.6B v2 int8 weights. Downloaded on first Transcribe. Not in the apk.
 */
final class WhisperModelStore {
    private static final String TAG = "Transcribe";

    static Spec spec() {
        return Spec.PARAKEET;
    }

    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.MINUTES)
            .build();

    File ensure(Context context, Spec spec, CancelFlag cancel, DownloadProgress progress)
            throws IOException {
        deleteLegacyWhisperModels(context);
        File directory = modelDir(context);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("Could not create the model folder");
        }
        ModelFile[] files = new ModelFile[] {spec.encoder, spec.decoder, spec.joiner, spec.tokens};
        boolean missing = false;
        for (ModelFile file : files) {
            if (!verified(directory, file)) {
                missing = true;
                break;
            }
        }
        if (missing) {
            ensureSpace(directory, spec.minFreeBytes);
        }
        for (ModelFile file : files) {
            if (cancel.isCancelled()) {
                throw new InterruptedIOException("cancelled");
            }
            ensureFile(directory, spec, file, cancel, progress);
        }
        return directory;
    }

    /** Removes leftover Whisper downloads from earlier Aftercast builds. */
    static void deleteLegacyWhisperModels(Context context) {
        deleteDir(context.getExternalFilesDir("whisper"));
        deleteDir(new File(context.getFilesDir(), "whisper"));
    }

    private static void deleteDir(File directory) {
        if (directory == null || !directory.exists()) {
            return;
        }
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) {
                    deleteDir(child);
                } else if (!child.delete()) {
                    Log.w(TAG, "Could not delete " + child.getAbsolutePath());
                }
            }
        }
        if (!directory.delete()) {
            Log.w(TAG, "Could not delete " + directory.getAbsolutePath());
        }
    }

    private void ensureFile(File directory, Spec spec, ModelFile model, CancelFlag cancel,
                            DownloadProgress progress) throws IOException {
        File target = new File(directory, model.name);
        if (verified(directory, model)) {
            return;
        }
        if (target.isFile()) {
            if (model.sha256.equals(sha256(target))) {
                writeText(marker(directory, model), model.sha256);
                return;
            }
            if (!target.delete()) {
                throw new IOException("Could not replace a bad model file");
            }
        }
        download(directory, spec, model, cancel, progress);
    }

    private void download(File directory, Spec spec, ModelFile model, CancelFlag cancel,
                          DownloadProgress progress) throws IOException {
        File partial = new File(directory, model.name + ".partial");
        long already = partial.isFile() ? partial.length() : 0L;
        Request.Builder request = new Request.Builder().url(spec.baseUrl + model.name);
        if (already > 0) {
            request.header("Range", "bytes=" + already + "-");
        }
        try (Response response = client.newCall(request.build()).execute()) {
            if (response.code() == 416) {
                throw new IOException("Transcription model download was corrupted");
            }
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("Could not download the transcription model ("
                        + response.code() + ")");
            }
            boolean append = response.code() == 206 && already > 0;
            if (!append) {
                already = 0L;
            }
            long remaining = response.body().contentLength();
            long total = remaining > 0 ? already + remaining : -1L;
            long received = already;
            long lastReport = 0L;
            try (InputStream input = response.body().byteStream();
                    FileOutputStream output = new FileOutputStream(partial, append)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) >= 0) {
                    if (cancel.isCancelled()) {
                        output.getFD().sync();
                        throw new InterruptedIOException("cancelled");
                    }
                    output.write(buffer, 0, count);
                    received += count;
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastReport > 400L || (total > 0 && received >= total)) {
                        progress.onDownload(received, Math.max(total, 0L));
                        lastReport = now;
                    }
                }
                output.getFD().sync();
            }
            if (!model.sha256.equals(sha256(partial))) {
                throw new IOException("Transcription model download was corrupted");
            }
        } catch (InterruptedIOException e) {
            throw e;
        } catch (IOException e) {
            if (partial.exists() && !partial.delete()) {
                Log.w(TAG, "Could not delete a partial model download");
            }
            throw e;
        }
        File target = new File(directory, model.name);
        if (target.exists() && !target.delete()) {
            throw new IOException("Could not replace " + model.name);
        }
        if (!partial.renameTo(target)) {
            throw new IOException("Could not store " + model.name);
        }
        writeText(marker(directory, model), model.sha256);
    }

    private static boolean verified(File directory, ModelFile model) {
        File target = new File(directory, model.name);
        File marker = marker(directory, model);
        if (!target.isFile() || !marker.isFile()) {
            return false;
        }
        try {
            return model.sha256.equals(readText(marker).trim());
        } catch (IOException e) {
            return false;
        }
    }

    private static void ensureSpace(File directory, long minFreeBytes) throws IOException {
        StatFs stat = new StatFs(directory.getAbsolutePath());
        if (stat.getAvailableBytes() < minFreeBytes) {
            throw new IOException("Not enough free space for the transcription model");
        }
    }

    static File modelDir(Context context) {
        File external = context.getExternalFilesDir("parakeet");
        if (external != null) {
            return external;
        }
        return new File(context.getFilesDir(), "parakeet");
    }

    private static File marker(File directory, ModelFile model) {
        return new File(directory, model.name + ".sha256");
    }

    private static String sha256(File file) throws IOException {
        MessageDigest digest = sha256Digest();
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, count);
            }
        }
        return hex(digest.digest());
    }

    private static MessageDigest sha256Digest() throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is not available", e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(String.format(Locale.US, "%02x", value));
        }
        return builder.toString();
    }

    private static void writeText(File file, String text) throws IOException {
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String readText(File file) throws IOException {
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[128];
            int count = input.read(buffer);
            if (count < 0) {
                return "";
            }
            return new String(buffer, 0, count, StandardCharsets.UTF_8);
        }
    }

    interface DownloadProgress {
        void onDownload(long doneBytes, long totalBytes);
    }

    static final class Spec {
        static final Spec PARAKEET = new Spec(
                "parakeet",
                "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8/resolve/main/",
                630,
                750L * 1024L * 1024L,
                new ModelFile("encoder.int8.onnx",
                        "92a10bd9c23936ea0566c29f963bc57c2a5df4261b6a8921c39abea66557ca8b"),
                new ModelFile("decoder.int8.onnx",
                        "4d097bae3bac5c96018d5293ba39f1b657296102b142affda40378f38b020f41"),
                new ModelFile("joiner.int8.onnx",
                        "77a29f3e5ac7d37074e0af465391b80f314015d5b97f0f90c6c7767f1d56f428"),
                new ModelFile("tokens.txt",
                        "ec182b70dd42113aff6c5372c75cac58c952443eb22322f57bbd7f53977d497d"));

        final String id;
        final String baseUrl;
        final int approxMegabytes;
        final long minFreeBytes;
        final ModelFile encoder;
        final ModelFile decoder;
        final ModelFile joiner;
        final ModelFile tokens;

        private Spec(String id, String baseUrl, int approxMegabytes, long minFreeBytes,
                     ModelFile encoder, ModelFile decoder, ModelFile joiner, ModelFile tokens) {
            this.id = id;
            this.baseUrl = baseUrl;
            this.approxMegabytes = approxMegabytes;
            this.minFreeBytes = minFreeBytes;
            this.encoder = encoder;
            this.decoder = decoder;
            this.joiner = joiner;
            this.tokens = tokens;
        }
    }

    static final class ModelFile {
        final String name;
        final String sha256;

        ModelFile(String name, String sha256) {
            this.name = name;
            this.sha256 = sha256;
        }
    }
}
