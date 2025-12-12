import javax.sound.sampled.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.DoubleFunction;
import java.util.stream.Collectors;

public class HypnoticToneGen {

    static final int SAMPLE_RATE = 44100;
    static final int BLOCK_SIZE = 4096;

    static class Tone {
        double start, leftFreq, rightFreq, duration, amplitude, fade, phaseLeft, phaseRight;
        String channel, shape;

        Tone(double start, double leftFreq, double rightFreq, double duration,
             double amplitude, double fade, String channel, String shape,
             double phaseLeft, double phaseRight) {
            this.start = start;
            this.leftFreq = leftFreq;
            this.rightFreq = rightFreq;
            this.duration = duration;
            this.amplitude = amplitude;
            this.fade = fade;
            this.channel = channel.toLowerCase();
            this.shape = shape.toLowerCase();
            this.phaseLeft = phaseLeft;
            this.phaseRight = phaseRight;
        }

        boolean activeAt(double t) {
            return t >= start && t < start + duration;
        }

        double envelope(double t) {
            double dt = t - start;
            if (fade <= 0) return 1.0;
            if (dt < 0 || dt > fade) return dt <= 0 ? 1.0 : 0.0;
            double x = dt / fade;
            return shape.equals("exp") ? Math.exp(-4.605 * x) : 1.0 - x;
        }

        double envelopeDeriv(double t) {
            double dt = t - start;
            if (fade <= 0 || dt < 0 || dt > fade) return 0.0;
            if (shape.equals("exp")) {
                double k = 4.605 / fade;
                return -k * Math.exp(-k * dt);
            } else {
                return -1.0 / fade;
            }
        }

        double sampleLeft(double t) {
            if (!activeAt(t)) return 0.0;
            
            switch (channel) {
                case "right": 
                    return 0.0;
                case "left":
                case "stereo":
                case "mono": 
                    double env = envelope(t);
                    double phase = 2 * Math.PI * leftFreq * (t - start) + phaseLeft;
                    return amplitude * env * Math.sin(phase);
                default:
                    return 0.0;
            }
        }

        double sampleRight(double t) {
            if (!activeAt(t)) return 0.0;
            
            switch (channel) {
                case "left":
                    return 0.0;
                case "right":
                case "stereo": 
                case "mono":
                    double env = envelope(t);
                    double freq = channel.equals("stereo") ? rightFreq : leftFreq;
                    double phase = 2 * Math.PI * freq * (t - start) + phaseRight;
                    return amplitude * env * Math.sin(phase);
                default:
                    return 0.0;
            }
        }

        double getEndTime() { return start + duration; }

        @Override
        public String toString() {
            return String.format("Tone[start=%.3f,leftFreq=%.2f,rightFreq=%.2f,dur=%.2f,amp=%.2f,fade=%.2f,channel=%s,shape=%s,phL=%.2f,phR=%.2f]",
                    start, leftFreq, rightFreq, duration, amplitude, fade, channel, shape, phaseLeft, phaseRight);
        }
    }

    public static void main(String[] args) {
        if (args.length > 0) processFile(args[0]);
        else interactiveMode();
    }

    static void interactiveMode() {
        Scanner sc = new Scanner(System.in);
        System.out.print("Enter input file name: ");
        String filename = sc.nextLine().trim();
        sc.close();
        processFile(filename);
    }

    static void processFile(String filename) {
        System.out.println("Reading file: " + filename);
        File f = new File(filename);
        if (!f.exists()) { System.out.println("File not found: " + filename); return; }

        List<Tone> tones = readFile(filename);
        if (tones.isEmpty()) { System.out.println("No tones found."); return; }

        Map<String, Long> channelCount = tones.stream()
            .collect(Collectors.groupingBy(t -> t.channel, Collectors.counting()));
        System.out.println("Channel distribution: " + channelCount);

        System.out.println("Loaded " + tones.size() + " tones (first 5):");
        for (int i = 0; i < Math.min(5, tones.size()); i++) System.out.println(tones.get(i));
        if (tones.size() > 5) System.out.println("... and " + (tones.size() - 5) + " more tones");

        double totalDuration = tones.stream().mapToDouble(Tone::getEndTime).max().orElse(0.0);
        int totalSamples = (int) Math.ceil(totalDuration * SAMPLE_RATE);
        System.out.printf("Total duration: %.3f s (%d samples)%n", totalDuration, totalSamples);

        String outName = filename.replaceFirst("\\.txt$", "") + ".wav";

        AtomicInteger progress = new AtomicInteger(0);
        Thread progressThread = new Thread(() -> {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    int p = progress.get();
                    double percent = Math.min(100.0, p * 100.0 / (double) Math.max(1, totalSamples));
                    System.out.printf("\rProgress: %.2f%%", percent);
                    if (percent >= 100.0) { System.out.println("\rProgress: 100.00%"); break; }
                    Thread.sleep(200);
                }
            } catch (InterruptedException ignored) {}
        });
        progressThread.setDaemon(true);
        progressThread.start();

        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 2, true, false);

            System.out.println("\nFinding peaks (completely separated)...");
            AtomicInteger peakProgress = new AtomicInteger(0);
            
            double[] peaks = findStereoPeaksCompletelySeparated(tones, peakProgress);
            System.out.printf("Left peak: %.10f, Right peak: %.10f%n", peaks[0], peaks[1]);
            System.out.printf("Normalization factors - Left: %.10f, Right: %.10f, Diff: %.2e%n",
                1.0/Math.max(1.0, peaks[0]), 1.0/Math.max(1.0, peaks[1]), 
                Math.abs((1.0/Math.max(1.0, peaks[0])) - (1.0/Math.max(1.0, peaks[1]))));

            double leftNormalize = 1.0 / Math.max(1.0, peaks[0]);
            double rightNormalize = 1.0 / Math.max(1.0, peaks[1]);

            progress.set(0);
            writeWavStreamSeparated(outName, tones, totalSamples, format, leftNormalize, rightNormalize, progress);

            progress.set(totalSamples);
            Thread.sleep(100);
            System.out.println("Saved: " + outName);
        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
        } finally {
            progress.set(Integer.MAX_VALUE);
        }
    }

    static List<Tone> readFile(String filename) {
        List<Tone> out = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(filename))) {
            String line; int ln = 0;
            while ((line = br.readLine()) != null) {
                ln++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = line.split(",");
                Tone t = parseTone(parts, ln);
                if (t != null) out.add(t);
            }
        } catch (IOException e) {
            System.err.println("Read error: " + e.getMessage());
        }
        return out;
    }

    static Tone parseTone(String[] p, int ln) {
        try {
            double start = Double.parseDouble(p[0].trim());
            
            // SMART PARSING: Detect format based on content, not just count
            if (p.length == 3) {
                // Format: start,freq,duration
                double f = Double.parseDouble(p[1].trim());
                double d = Double.parseDouble(p[2].trim());
                return new Tone(start, f, f, d, 0.5, 0.0, "mono", "linear", 0.0, 0.0);
            }
            else if (p.length == 4) {
                // Format: start,freq,duration,amplitude
                double f = Double.parseDouble(p[1].trim());
                double d = Double.parseDouble(p[2].trim());
                double a = Double.parseDouble(p[3].trim());
                return new Tone(start, f, f, d, a, 0.0, "mono", "linear", 0.0, 0.0);
            }
            else if (p.length == 5) {
                // Format: start,freq,duration,amplitude,fade
                double f = Double.parseDouble(p[1].trim());
                double d = Double.parseDouble(p[2].trim());
                double a = Double.parseDouble(p[3].trim());
                double fade = Double.parseDouble(p[4].trim());
                return new Tone(start, f, f, d, a, fade, "mono", "linear", 0.0, 0.0);
            }
            else if (p.length == 6) {
                // Format: start,freq,duration,amplitude,fade,channel
                double f = Double.parseDouble(p[1].trim());
                double d = Double.parseDouble(p[2].trim());
                double a = Double.parseDouble(p[3].trim());
                double fade = Double.parseDouble(p[4].trim());
                String ch = p[5].trim();
                return new Tone(start, f, f, d, a, fade, ch, "linear", 0.0, 0.0);
            }
            else if (p.length == 7) {
                // Format: start,freq,duration,amplitude,fade,channel,shape
                double f = Double.parseDouble(p[1].trim());
                double d = Double.parseDouble(p[2].trim());
                double a = Double.parseDouble(p[3].trim());
                double fade = Double.parseDouble(p[4].trim());
                String ch = p[5].trim();
                String sh = p[6].trim();
                return new Tone(start, f, f, d, a, fade, ch, sh, 0.0, 0.0);
            }
            else if (p.length == 8) {
                // SMART DETECTION: Could be either:
                // 1. start,leftFreq,rightFreq,duration,amplitude,fade,channel,shape (stereo without phase)
                // 2. start,freq,duration,amplitude,fade,channel,shape,phase (mono with phase)
                
                // Check if parameter 6 is a channel name (text) or a number
                boolean sixthIsChannel = isChannelName(p[6].trim());
                boolean seventhIsShape = isShapeName(p[7].trim());
                
                if (sixthIsChannel && seventhIsShape) {
                    // Format: start,leftFreq,rightFreq,duration,amplitude,fade,channel,shape (stereo without phase)
                    double lf = Double.parseDouble(p[1].trim());
                    double rf = Double.parseDouble(p[2].trim());
                    double d = Double.parseDouble(p[3].trim());
                    double a = Double.parseDouble(p[4].trim());
                    double fade = Double.parseDouble(p[5].trim());
                    String ch = p[6].trim();
                    String sh = p[7].trim();
                    return new Tone(start, lf, rf, d, a, fade, ch, sh, 0.0, 0.0);
                } else {
                    // Format: start,freq,duration,amplitude,fade,channel,shape,phase (mono with phase)
                    double f = Double.parseDouble(p[1].trim());
                    double d = Double.parseDouble(p[2].trim());
                    double a = Double.parseDouble(p[3].trim());
                    double fade = Double.parseDouble(p[4].trim());
                    String ch = p[5].trim();
                    String sh = p[6].trim();
                    double phase = Double.parseDouble(p[7].trim());
                    return new Tone(start, f, f, d, a, fade, ch, sh, phase, phase);
                }
            }
            else if (p.length == 9) {
                // Format: start,leftFreq,rightFreq,duration,amplitude,fade,channel,shape,phase
                double lf = Double.parseDouble(p[1].trim());
                double rf = Double.parseDouble(p[2].trim());
                double d = Double.parseDouble(p[3].trim());
                double a = Double.parseDouble(p[4].trim());
                double fade = Double.parseDouble(p[5].trim());
                String ch = p[6].trim();
                String sh = p[7].trim();
                double phase = Double.parseDouble(p[8].trim());
                return new Tone(start, lf, rf, d, a, fade, ch, sh, phase, phase);
            }
            else if (p.length == 10) {
                // Format: start,leftFreq,rightFreq,duration,amplitude,fade,channel,shape,phaseLeft,phaseRight
                double lf = Double.parseDouble(p[1].trim());
                double rf = Double.parseDouble(p[2].trim());
                double d = Double.parseDouble(p[3].trim());
                double a = Double.parseDouble(p[4].trim());
                double fade = Double.parseDouble(p[5].trim());
                String ch = p[6].trim();
                String sh = p[7].trim();
                double pL = Double.parseDouble(p[8].trim());
                double pR = Double.parseDouble(p[9].trim());
                return new Tone(start, lf, rf, d, a, fade, ch, sh, pL, pR);
            }
            else {
                System.out.printf("Line %d: invalid parameter count (%d)%n", ln, p.length);
                return null;
            }
        } catch (NumberFormatException e) {
            System.out.printf("Line %d: number format error: %s%n", ln, e.getMessage());
            return null;
        }
    }

    // Helper methods to detect format
    private static boolean isChannelName(String s) {
        String lower = s.toLowerCase();
        return lower.equals("mono") || lower.equals("left") || lower.equals("right") || lower.equals("stereo");
    }
    
    private static boolean isShapeName(String s) {
        String lower = s.toLowerCase();
        return lower.equals("linear") || lower.equals("exp");
    }

    static void writeWavStreamSeparated(String outFile, List<Tone> tones, int totalSamples, AudioFormat fmt,
                                       double leftNormalize, double rightNormalize, AtomicInteger progress) throws IOException {
        int channels = fmt.getChannels();
        int bytesPerSample = fmt.getSampleSizeInBits() / 8;
        byte[] buffer = new byte[BLOCK_SIZE * channels * bytesPerSample];

        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            writeWavHeader(fos, totalSamples, channels, fmt.getSampleSizeInBits(), (int) fmt.getSampleRate());

            for (int baseSample = 0; baseSample < totalSamples; baseSample += BLOCK_SIZE) {
                int blockSamples = Math.min(BLOCK_SIZE, totalSamples - baseSample);
                for (int i = 0; i < blockSamples; i++) {
                    int sampleIndex = baseSample + i;
                    double t = sampleIndex / (double) SAMPLE_RATE;
                    
                    double L = 0.0, R = 0.0;
                    for (Tone tone : tones) {
                        L += tone.sampleLeft(t);
                        R += tone.sampleRight(t);
                    }
                    
                    L *= leftNormalize;
                    R *= rightNormalize;
                    
                    double threshold = 1e-8;
                    if (Math.abs(L) < threshold) L = 0.0;
                    if (Math.abs(R) < threshold) R = 0.0;
                    
                    L = Math.max(-1.0, Math.min(1.0, L));
                    R = Math.max(-1.0, Math.min(1.0, R));

                    int Li = (int) Math.round(L * 32767.0);
                    int Ri = (int) Math.round(R * 32767.0);

                    int off = i * channels * bytesPerSample;
                    buffer[off] = (byte) (Li & 0xFF);
                    buffer[off + 1] = (byte) ((Li >> 8) & 0xFF);
                    buffer[off + 2] = (byte) (Ri & 0xFF);
                    buffer[off + 3] = (byte) ((Ri >> 8) & 0xFF);
                }

                fos.write(buffer, 0, blockSamples * channels * bytesPerSample);
                progress.addAndGet(blockSamples);
            }
        }

        updateWavHeader(outFile, totalSamples, channels, bytesPerSample);
    }

    static double[] findStereoPeaksCompletelySeparated(List<Tone> tones, AtomicInteger peakProgress) {
        List<Tone> leftTones = tones.stream()
            .filter(t -> !t.channel.equals("right"))
            .collect(Collectors.toList());
            
        List<Tone> rightTones = tones.stream()
            .filter(t -> !t.channel.equals("left"))
            .collect(Collectors.toList());

        System.out.printf("Left analysis: %d tones, Right analysis: %d tones%n", 
            leftTones.size(), rightTones.size());

        double leftPeak = findChannelPeakCompletelySeparated(leftTones, true, peakProgress);
        double rightPeak = findChannelPeakCompletelySeparated(rightTones, false, peakProgress);
        
        return new double[]{leftPeak, rightPeak};
    }

    static double findChannelPeakCompletelySeparated(List<Tone> channelTones, boolean isLeft, AtomicInteger peakProgress) {
        TreeSet<Double> bounds = new TreeSet<>();
        for (Tone t : channelTones) { 
            bounds.add(t.start); 
            bounds.add(t.getEndTime()); 
        }
        List<Double> segments = new ArrayList<>(bounds);
        double globalPeak = 0.0;

        for (int s = 0; s < segments.size() - 1; s++) {
            double t0 = segments.get(s), t1 = segments.get(s + 1);

            List<Tone> active = new ArrayList<>();
            for (Tone tone : channelTones) if (tone.start < t1 && tone.getEndTime() > t0) active.add(tone);
            if (active.isEmpty()) { peakProgress.incrementAndGet(); continue; }

            DoubleFunction<Double> S = t -> {
                double sum = 0.0;
                for (Tone tone : active) {
                    sum += isLeft ? tone.sampleLeft(t) : tone.sampleRight(t);
                }
                return sum;
            };

            DoubleFunction<Double> Sd = t -> {
                double sum = 0.0;
                for (Tone tone : active) {
                    if (!tone.activeAt(t)) continue;
                    double lt = t - tone.start;
                    double env = tone.envelope(t);
                    double envd = tone.envelopeDeriv(t);
                    
                    double freq, phi;
                    if (isLeft) {
                        freq = tone.leftFreq;
                        phi = tone.phaseLeft;
                    } else {
                        freq = tone.channel.equals("stereo") ? tone.rightFreq : tone.leftFreq;
                        phi = tone.phaseRight;
                    }
                    
                    double w = 2 * Math.PI * freq;
                    sum += tone.amplitude * (envd * Math.sin(w * lt + phi) + env * w * Math.cos(w * lt + phi));
                }
                return sum;
            };

            double fmax = 0;
            for (Tone tone : active) {
                double freq = isLeft ? tone.leftFreq : (tone.channel.equals("stereo") ? tone.rightFreq : tone.leftFreq);
                fmax = Math.max(fmax, freq);
            }
            double step = Math.max(1e-4, 1.0 / (4 * fmax));

            double prevT = t0;
            double prevD = Sd.apply(prevT);

            for (double tt = t0 + step; tt <= t1 + 1e-12; tt += step) {
                double d = Sd.apply(tt);
                if (Double.isFinite(prevD) && Double.isFinite(d) && prevD * d < 0) {
                    double root = bisection(Sd, prevT, tt, 1e-10, 100);
                    if (!Double.isNaN(root)) {
                        double val = Math.abs(S.apply(root));
                        if (val > globalPeak) globalPeak = val;
                    }
                }
                prevT = tt; prevD = d;
                peakProgress.incrementAndGet();
            }

            double endPeak = Math.max(Math.abs(S.apply(t0)), Math.abs(S.apply(t1)));
            if (endPeak > globalPeak) globalPeak = endPeak;
        }

        return globalPeak;
    }

    static double bisection(DoubleFunction<Double> f, double a, double b, double tol, int maxIter) {
        double fa = f.apply(a), fb = f.apply(b);
        if (!Double.isFinite(fa) || !Double.isFinite(fb) || fa * fb > 0) return Double.NaN;
        for (int i = 0; i < maxIter; i++) {
            double c = 0.5 * (a + b);
            double fc = f.apply(c);
            if (!Double.isFinite(fc)) return Double.NaN;
            if (Math.abs(fc) < tol) return c;
            if (fa * fc <= 0) { b = c; fb = fc; } else { a = c; fa = fc; }
            if (Math.abs(b - a) < tol) return 0.5 * (a + b);
        }
        return 0.5 * (a + b);
    }

    static void writeWavHeader(OutputStream os, int totalSamples, int channels, int bitsPerSample, int sampleRate) throws IOException {
        DataOutputStream dos = new DataOutputStream(os);
        dos.writeBytes("RIFF"); dos.writeInt(0); dos.writeBytes("WAVE");
        dos.writeBytes("fmt "); dos.writeInt(Integer.reverseBytes(16));
        dos.writeShort(Short.reverseBytes((short)1)); dos.writeShort(Short.reverseBytes((short)channels));
        dos.writeInt(Integer.reverseBytes(sampleRate));
        int byteRate = sampleRate * channels * bitsPerSample / 8; dos.writeInt(Integer.reverseBytes(byteRate));
        short blockAlign = (short)(channels * bitsPerSample / 8); dos.writeShort(Short.reverseBytes(blockAlign));
        dos.writeShort(Short.reverseBytes((short)bitsPerSample));
        dos.writeBytes("data"); dos.writeInt(0);
    }

    static void updateWavHeader(String filePath, int totalSamples, int channels, int bytesPerSample) throws IOException {
        int subChunk2Size = totalSamples * channels * bytesPerSample;
        int chunkSize = 36 + subChunk2Size;
        try (RandomAccessFile raf = new RandomAccessFile(filePath, "rw")) {
            raf.seek(4); raf.writeInt(Integer.reverseBytes(chunkSize));
            raf.seek(40); raf.writeInt(Integer.reverseBytes(subChunk2Size));
        }
    }
}