package org.graded_classes.graded_attendance.components;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Single-file LaTeX renderer.
 *
 * Converts an existing .tex file into PDF by invoking a real LaTeX compiler.
 * No JavaFX, Swing, JLaTeXMath, Jatex, FreeMarker, or third-party Java library.
 *
 * Supported engines:
 *   pdflatex, lualatex, xelatex, tectonic
 *
 * Examples:
 *   java LatexRenderer report.tex
 *   java LatexRenderer report.tex pdflatex
 *   java LatexRenderer report.tex tectonic
 *   java LatexRenderer report.tex pdflatex 180
 *
 * Requirements:
 *   Windows: MiKTeX with pdflatex available on PATH
 *   Linux:   TeX Live with pdflatex available on PATH
 *   Or:      Tectonic available on PATH
 */
public final class LatexRenderer {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(120);

    private LatexRenderer() {
    }

    public enum Engine {
        PDFLATEX("pdflatex"),
        LUALATEX("lualatex"),
        XELATEX("xelatex"),
        TECTONIC("tectonic");

        private final String executable;

        Engine(String executable) {
            this.executable = executable;
        }

        public String executable() {
            return executable;
        }

        public static Engine from(String value) {
            if (value == null || value.isBlank()) {
                return PDFLATEX;
            }

            return switch (value.trim().toLowerCase(Locale.ROOT)) {
                case "pdflatex" -> PDFLATEX;
                case "lualatex" -> LUALATEX;
                case "xelatex" -> XELATEX;
                case "tectonic" -> TECTONIC;
                default -> throw new IllegalArgumentException(
                        "Unsupported engine: " + value
                                + ". Use pdflatex, lualatex, xelatex, or tectonic."
                );
            };
        }
    }

    public record Result(
            Path texFile,
            Path pdfFile,
            Path buildLog,
            Engine engine,
            long elapsedMillis
    ) {
    }

    public static Result render(Path texFile)
            throws IOException, InterruptedException {
        return render(texFile, Engine.PDFLATEX, DEFAULT_TIMEOUT, 1);
    }

    public static Result render(Path texFile, Engine engine)
            throws IOException, InterruptedException {
        return render(texFile, engine, DEFAULT_TIMEOUT, 1);
    }

    /**
     * Renders a .tex file to PDF.
     *
     * @param texFile LaTeX source file
     * @param engine compiler engine
     * @param timeout timeout for each compilation pass
     * @param passes number of passes; use 2 for references or a table of contents
     */
    public static Result render(
            Path texFile,
            Engine engine,
            Duration timeout,
            int passes
    ) throws IOException, InterruptedException {
        System.out.println("dffgdfg");
        Path source = validate(texFile);

        if (engine == null) {
            engine = Engine.PDFLATEX;
        }

        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("Timeout must be positive.");
        }

        if (passes < 1 || passes > 5) {
            throw new IllegalArgumentException("Passes must be between 1 and 5.");
        }

        Path workingDirectory = source.getParent();
        String baseName = removeExtension(source.getFileName().toString());
        Path pdfFile = workingDirectory.resolve(baseName + ".pdf");
        Path buildLog = workingDirectory.resolve(baseName + "-build.log");

        Files.deleteIfExists(buildLog);

        long start = System.nanoTime();

        for (int pass = 1; pass <= passes; pass++) {
            Path passLog = workingDirectory.resolve(baseName + "-pass-" + pass + ".log");
            Files.deleteIfExists(passLog);

            List<String> command = createCommand(source, workingDirectory, engine);
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.directory(workingDirectory.toFile());
            builder.redirectErrorStream(true);
            builder.redirectOutput(passLog.toFile());

            Process process;
            try {
                process = builder.start();
            } catch (IOException ex) {
                throw new IOException(
                        "Could not start '" + engine.executable() + "'. "
                                + "Install MiKTeX, TeX Live, or Tectonic and add it to PATH.",
                        ex
                );
            }

            boolean finished = process.waitFor(
                    timeout.toMillis(),
                    TimeUnit.MILLISECONDS
            );

            if (!finished) {
                process.destroy();
                if (!process.waitFor(5, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                }

                appendLog(buildLog, pass, passLog);
                throw new IOException(
                        "LaTeX compilation timed out on pass " + pass
                                + " after " + timeout.toSeconds() + " seconds. "
                                + "Build log: " + buildLog
                );
            }

            appendLog(buildLog, pass, passLog);
            Files.deleteIfExists(passLog);

            if (process.exitValue() != 0) {
                throw new IOException(
                        "LaTeX compilation failed on pass " + pass
                                + " with exit code " + process.exitValue()
                                + ". Build log: " + buildLog
                );
            }
        }

        if (!Files.isRegularFile(pdfFile)) {
            throw new IOException(
                    "The compiler finished but no PDF was created. Build log: " + buildLog
            );
        }

        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - start
        );

        return new Result(
                source,
                pdfFile.toAbsolutePath().normalize(),
                buildLog.toAbsolutePath().normalize(),
                engine,
                elapsedMillis
        );
    }

    private static Path validate(Path texFile) throws IOException {
        if (texFile == null) {
            throw new IllegalArgumentException("The .tex file path is required.");
        }

        Path source = texFile.toAbsolutePath().normalize();

        if (!Files.isRegularFile(source)) {
            throw new IOException("LaTeX file does not exist: " + source);
        }

        if (!source.getFileName().toString()
                .toLowerCase(Locale.ROOT)
                .endsWith(".tex")) {
            throw new IllegalArgumentException("Expected a .tex file: " + source);
        }

        return source;
    }

    private static List<String> createCommand(
            Path texFile,
            Path outputDirectory,
            Engine engine
    ) {
        List<String> command = new ArrayList<>();
        command.add(engine.executable());

        if (engine == Engine.TECTONIC) {
            command.add("--keep-logs");
            command.add("--keep-intermediates");
            command.add("--outdir");
            command.add(outputDirectory.toString());
            command.add(texFile.toString());
        } else {
            command.add("-interaction=nonstopmode");
            command.add("-halt-on-error");
            command.add("-file-line-error");
            command.add("-output-directory=" + outputDirectory);
            command.add(texFile.toString());
        }

        return command;
    }

    private static void appendLog(
            Path combinedLog,
            int pass,
            Path passLog
    ) throws IOException {
        String heading = System.lineSeparator()
                + "========== LATEX PASS " + pass + " =========="
                + System.lineSeparator();

        Files.writeString(
                combinedLog,
                heading,
                StandardCharsets.UTF_8,
                Files.exists(combinedLog)
                        ? java.nio.file.StandardOpenOption.APPEND
                        : java.nio.file.StandardOpenOption.CREATE
        );

        if (Files.exists(passLog)) {
            Files.write(
                    combinedLog,
                    Files.readAllBytes(passLog),
                    java.nio.file.StandardOpenOption.APPEND
            );
        }
    }

    private static String removeExtension(String fileName) {
        int position = fileName.lastIndexOf('.');
        return position > 0 ? fileName.substring(0, position) : fileName;
    }

    private static void printUsage() {
        System.out.println("Usage:");
        System.out.println("  java LatexRenderer <file.tex> [engine] [timeoutSeconds] [passes]");
        System.out.println();
        System.out.println("Engines:");
        System.out.println("  pdflatex  (default)");
        System.out.println("  lualatex");
        System.out.println("  xelatex");
        System.out.println("  tectonic");
        System.out.println();
        System.out.println("Examples:");
        System.out.println("  java LatexRenderer report.tex");
        System.out.println("  java LatexRenderer report.tex pdflatex 180 1");
        System.out.println("  java LatexRenderer report.tex xelatex 180 2");
    }

    public static void main(String[] args) {


        try {
            Path texFile = Path.of("Download the cleaned MiKTeX file.tex");
            Engine engine = args.length >= 2
                    ? Engine.from(args[1])
                    : Engine.PDFLATEX;
            long timeoutSeconds = args.length >= 3
                    ? Long.parseLong(args[2])
                    : DEFAULT_TIMEOUT.toSeconds();
            int passes = args.length >= 4
                    ? Integer.parseInt(args[3])
                    : 1;

            Result result = render(
                    texFile,
                    engine,
                    Duration.ofSeconds(timeoutSeconds),
                    passes
            );

            System.out.println("PDF created successfully.");
            System.out.println("Engine: " + result.engine().executable());
            System.out.println("PDF: " + result.pdfFile());
            System.out.println("Log: " + result.buildLog());
            System.out.println("Time: " + result.elapsedMillis() + " ms");

        } catch (Exception ex) {
            System.err.println("ERROR: " + ex.getMessage());
            System.exit(1);
        }
    }


}
