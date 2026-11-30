package org.graded_classes.graded_attendance.controller.tts;

import com.k2fsa.sherpa.onnx.*;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class RealTimeTts implements AutoCloseable {

    private SourceDataLine line;
    private OfflineTts tts;
    private int currentSampleRate = -1;
    private boolean closed;

    public void init() {
        if (tts != null) {
            return;
        }

        Path modelDir;
        Path devModelDir = Paths.get(System.getProperty("user.dir"), "models", "vits-piper-en_US-lessac-medium");

        if (Files.exists(devModelDir)) {
            modelDir = devModelDir;
        } else {
            try {
                Path appDir = Paths.get(RealTimeTts.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
                modelDir = appDir.resolve("models").resolve("vits-piper-en_US-lessac-medium");
            } catch (URISyntaxException e) {
                throw new IllegalStateException("Could not locate the TTS model directory", e);
            }
        }

        Path modelPath = modelDir.resolve("en_US-lessac-medium.onnx");
        Path tokensPath = modelDir.resolve("tokens.txt");
        Path dataPath = modelDir.resolve("espeak-ng-data");

        if (!Files.isRegularFile(modelPath)) {
            throw new IllegalStateException("TTS model not found: " + modelPath);
        }

        if (!Files.isRegularFile(tokensPath)) {
            throw new IllegalStateException("TTS tokens not found: " + tokensPath);
        }

        if (!Files.isDirectory(dataPath)) {
            throw new IllegalStateException("TTS data directory not found: " + dataPath);
        }

        int processorCount = Runtime.getRuntime().availableProcessors();
        int ttsThreads = Math.max(1, processorCount - 2);

        OfflineTtsVitsModelConfig vitsConfig = OfflineTtsVitsModelConfig.builder().setModel(modelPath.toString()).setTokens(tokensPath.toString()).setDataDir(dataPath.toString()).build();
        OfflineTtsModelConfig modelConfig = OfflineTtsModelConfig.builder().setVits(vitsConfig).setNumThreads(ttsThreads).setDebug(false).build();
        OfflineTtsConfig config = OfflineTtsConfig.builder().setModel(modelConfig).build();

        tts = new OfflineTts(config);
        closed = false;
    }
    public synchronized void readAloud(String text) {
        if (closed || tts == null) {
            throw new IllegalStateException("RealTimeTts has not been initialized or has already been closed");
        }

        if (text == null || text.isBlank()) {
            return;
        }

        GeneratedAudio audio = tts.generateWithCallback(text, 0, 1.0f, samples -> 1);
        initializeAudioLine(audio.getSampleRate());
        playAudio(audio);
        line.drain();
    }

    private void initializeAudioLine(int sampleRate) {
        if (line != null && line.isOpen() && currentSampleRate == sampleRate) {
            return;
        }

        closeAudioLine();

        AudioFormat format = new AudioFormat(sampleRate, 16, 1, true, false);

        try {
            line = AudioSystem.getSourceDataLine(format);
            line.open(format);
            line.start();
            currentSampleRate = sampleRate;
        } catch (LineUnavailableException e) {
            closeAudioLine();
            throw new IllegalStateException("Audio output is unavailable", e);
        }
    }

    private void playAudio(GeneratedAudio audio) {
        float[] samples = audio.getSamples();
        byte[] pcm = new byte[samples.length * 2];
        int index = 0;

        for (float sample : samples) {
            float clampedSample = Math.clamp(sample, -1.0f, 1.0f);
            short value = (short) Math.round(clampedSample * 32767.0f);
            pcm[index++] = (byte) (value & 0xFF);
            pcm[index++] = (byte) ((value >> 8) & 0xFF);
        }

        int offset = 0;

        while (offset < pcm.length && !closed) {
            offset += line.write(pcm, offset, pcm.length - offset);
        }
    }

    public synchronized void stopSpeaking() {
        if (line != null && line.isOpen()) {
            line.stop();
            line.flush();
            line.start();
        }
    }

    private void closeAudioLine() {
        if (line != null) {
            line.stop();
            line.flush();
            line.close();
            line = null;
        }

        currentSampleRate = -1;
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }

        closed = true;
        closeAudioLine();

        if (tts != null) {
            tts.release();
            tts = null;
        }
    }
}