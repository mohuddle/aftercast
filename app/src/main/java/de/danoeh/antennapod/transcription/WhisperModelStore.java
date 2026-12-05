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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * On-device ASR weights (Whisper English int8 or Parakeet TDT int8).
 * Downloaded on first Transcribe for the chosen model. Not in the apk.
 */
final class WhisperModelStore {
    private static final String TAG = "Transcribe";
    private static final String WHISPER_TOKENS_SHA =
            "306cd27f03c1a714eca7108e03d66b7dc042abe8c258b44c199a7ed9838dd930";

    static Spec specFor(String id) {
        if (Spec.BASE.id.equals(id)) {
            return Spec.BASE;
        }
        if (Spec.MEDIUM.id.equals(id)) {
            return Spec.MEDIUM;
        }
        if (Spec.PARAKEET.id.equals(id)) {
            return Spec.PARAKEET;
        }
        return Spec.SMALL;
    }

    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.MINUTES)
            .build();

    File ensure(Context context, Spec spec, CancelFlag cancel, DownloadProgress progress)
            throws IOException {
        File directory = modelDir(context, spec);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("Could not create the model folder");
        }
        ModelFile[] files = spec.files();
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

    static File modelDir(Context context, Spec spec) {
        String folder = spec.family == Family.NEMO_TRANSDUCER ? "parakeet" : "whisper";
        File external = context.getExternalFilesDir(folder);
        if (external != null) {
            return external;
        }
        return new File(context.getFilesDir(), folder);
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

    enum Family {
        WHISPER,
        NEMO_TRANSDUCER
    }

    static final class Spec {
        static final Spec BASE = whisper(
                "base",
                "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base.en/resolve/main/",
                160,
                250L * 1024L * 1024L,
                "base.en-encoder.int8.onnx",
                "ef6b936f4c9b1d90a3b68634b60c4ed8576b26172b33c2535ec0e933c9edb823",
                "base.en-decoder.int8.onnx",
                "f7162ad6db2dbef16cfaeaa7f945b9d7dd9c1b8d472f6aca82f2273d185e4d41");
        static final Spec SMALL = whisper(
                "small",
                "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small.en/resolve/main/",
                375,
                500L * 1024L * 1024L,
                "small.en-encoder.int8.onnx",
                "8bdac288f369aa94ee2194059238c465ed82ea9d47ee8fa4a8c0a891873e462f",
                "small.en-decoder.int8.onnx",
                "710ccf890e10f3faa15f51ec346081a2723c9f3adb6e4da81c6573a5a6f877fb");
        static final Spec MEDIUM = whisper(
                "medium",
                "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-medium.en/resolve/main/",
                900,
                1100L * 1024L * 1024L,
                "medium.en-encoder.int8.onnx",
                "5a8e3a36619e0b67db9320eef3152db59d4b440f5ce0212d2c162a61b750bf80",
                "medium.en-decoder.int8.onnx",
                "7303be339ed4e51f4ffb7ae84f3803b10cf8e67e1dcf8a98cb4d843f0dea0141");
        static final Spec PARAKEET = new Spec(
                "parakeet",
                Family.NEMO_TRANSDUCER,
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
        final Family family;
        final String baseUrl;
        final int approxMegabytes;
        final long minFreeBytes;
        final ModelFile encoder;
        final ModelFile decoder;
        final ModelFile joiner;
        final ModelFile tokens;

        private static Spec whisper(String id, String baseUrl, int approxMegabytes, long minFreeBytes,
                                    String encoderName, String encoderSha,
                                    String decoderName, String decoderSha) {
            return new Spec(
                    id,
                    Family.WHISPER,
                    baseUrl,
                    approxMegabytes,
                    minFreeBytes,
                    new ModelFile(encoderName, encoderSha),
                    new ModelFile(decoderName, decoderSha),
                    null,
                    new ModelFile(id + ".en-tokens.txt", WHISPER_TOKENS_SHA));
        }

        private Spec(String id, Family family, String baseUrl, int approxMegabytes, long minFreeBytes,
                     ModelFile encoder, ModelFile decoder, ModelFile joiner, ModelFile tokens) {
            this.id = id;
            this.family = family;
            this.baseUrl = baseUrl;
            this.approxMegabytes = approxMegabytes;
            this.minFreeBytes = minFreeBytes;
            this.encoder = encoder;
            this.decoder = decoder;
            this.joiner = joiner;
            this.tokens = tokens;
        }

        ModelFile[] files() {
            List<ModelFile> list = new ArrayList<>();
            list.add(encoder);
            list.add(decoder);
            if (joiner != null) {
                list.add(joiner);
            }
            list.add(tokens);
            return list.toArray(new ModelFile[0]);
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
