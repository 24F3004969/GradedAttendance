package org.graded_classes.graded_attendance.controller.quiz;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.graded_classes.graded_attendance.Main;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;
import javafx.scene.transform.Scale;
import org.graded_classes.graded_attendance.components.LatexView;
import org.graded_classes.graded_attendance.data.ExamData;
import org.graded_classes.graded_attendance.data.QuestionData;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.HashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Generates a compact, high-quality answer-review PDF for one student.
 *
 * The class intentionally keeps layout, pagination, LaTeX conversion and PDF
 * writing in small focused helpers. Question and option content is rendered by
 * LatexView snapshots at 6x, while metadata uses an embedded Noto Sans font.
 */
public final class ExamAnswerReviewGenerator {

    private static final PDRectangle PAGE_SIZE = PDRectangle.A4;
    private static final float MARGIN = 42f;
    private static final float TOP_MARGIN = 44f;
    private static final float BOTTOM_MARGIN = 42f;
    private static final float CONTENT_WIDTH = PAGE_SIZE.getWidth() - (2f * MARGIN);

    private static final float BODY_SIZE = 10f;
    private static final float SMALL_SIZE = 8f;
    private static final float QUESTION_SIZE = 11.5f;
    private static final float OPTION_SIZE = 10f;
    private static final float LINE_HEIGHT = 14f;
    private static final int MARKS_PER_QUESTION = 4;

    private static final Color NAVY = new Color(18, 52, 91);
    private static final Color MUTED = new Color(75, 85, 99);
    private static final Color BORDER = new Color(214, 222, 232);
    private static final Color GREEN = new Color(22, 101, 52);
    private static final Color RED = new Color(153, 27, 27);
    private static final Color AMBER = new Color(146, 64, 14);

    private static final String NORMAL_FONT_RESOURCE =
            "/org/graded_classes/graded_attendance/fonts/NotoSans-Regular.ttf";
    private static final String BOLD_FONT_RESOURCE =
            "/org/graded_classes/graded_attendance/fonts/NotoSans-Bold.ttf";

    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern INLINE_MATH = Pattern.compile("(?<!\\\\)\\$(.+?)(?<!\\\\)\\$");
    private static final Pattern LATEX_COMMAND = Pattern.compile(
            "\\\\(?:frac|dfrac|tfrac|sqrt|sin|cos|tan|cot|sec|csc|log|ln|sum|prod|int|lim|left|right|begin|end|mathrm|operatorname|vec|overline|underline|angle)\\b"
    );
    private static final Pattern MATH_WORD = Pattern.compile(
            "(?i)\\b(cosec|csc|sec|cot|tan|sin|cos|log|ln)\\b"
    );

    private static final double RENDER_SCALE = 6.0;
    private final Map<RenderKey, BufferedImage> latexImageCache = new HashMap<>();

    public AnswerReviewPdfResult generate(
            ExamData examInfo,
            String studentEd,
            String studentName,
            TreeMap<String, QuestionData> questionMap,
            Map<Integer, Integer> submittedAnswers
    ) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("ExamAnswerReviewGenerator.generate(...) must run on the JavaFX Application Thread, exactly like ExamPdfGenerator.");
        }

        Objects.requireNonNull(examInfo, "Exam information cannot be null.");
        Objects.requireNonNull(questionMap, "Question map cannot be null.");
        Objects.requireNonNull(submittedAnswers, "Submitted answers cannot be null.");

        String enrollment = requireText(studentEd, "Student enrollment number cannot be blank.");
        String name = isBlank(studentName) ? enrollment : studentName.trim();
        Score score = calculateScore(questionMap, submittedAnswers);

        Path outputDirectory = Path.of(
                Main.getRootPath(),
                "ExamAnswerReviews",
                "Exam_" + examInfo.id()
        );

        try {
            Files.createDirectories(outputDirectory);
        } catch (IOException e) {
            throw new RuntimeException("Could not create answer-review directory: " + outputDirectory, e);
        }

        File outputFile = outputDirectory.resolve(
                sanitizeFileName(enrollment + "_" + name + "_Answer_Review.pdf")
        ).toFile();

        try (PDDocument document = new PDDocument();
             InputStream normalStream = resource(NORMAL_FONT_RESOURCE);
             InputStream boldStream = resource(BOLD_FONT_RESOURCE)) {

            PDFont normalFont = PDType0Font.load(document, normalStream, true);
            PDFont boldFont = PDType0Font.load(document, boldStream, true);

            try (PdfCanvas pdf = new PdfCanvas(document, normalFont, boldFont)) {
                writeHeader(pdf, examInfo, enrollment, name, score);

                int displayedNumber = 1;
                for (QuestionData question : questionMap.values()) {
                    writeQuestion(pdf, displayedNumber++, question, submittedAnswers);
                }

                writeFooter(pdf);
            }

            document.save(outputFile);
        } catch (Exception e) {
            throw new RuntimeException("Could not generate answer-review PDF for " + name, e);
        }

        return new AnswerReviewPdfResult(
                enrollment,
                name,
                score.obtainedMarks(),
                score.totalMarks(),
                score.attempted(),
                score.correct(),
                score.wrong(),
                score.unanswered(),
                outputFile
        );
    }

    private Score calculateScore(
            TreeMap<String, QuestionData> questionMap,
            Map<Integer, Integer> submittedAnswers
    ) {
        int attempted = 0;
        int correct = 0;

        for (QuestionData question : questionMap.values()) {
            int questionId = questionId(question);
            Integer selected = submittedAnswers.get(questionId);
            if (!isValidOption(selected)) {
                continue;
            }

            attempted++;
            if (selected == correctOption(question)) {
                correct++;
            }
        }

        int wrong = attempted - correct;
        int unanswered = Math.max(0, questionMap.size() - attempted);
        return new Score(
                attempted,
                correct,
                wrong,
                unanswered,
                correct * MARKS_PER_QUESTION,
                questionMap.size() * MARKS_PER_QUESTION
        );
    }

    private void writeHeader(
            PdfCanvas pdf,
            ExamData exam,
            String enrollment,
            String studentName,
            Score score
    ) throws IOException {
        pdf.ensureSpace(176f);
        pdf.text("EXAM ANSWER REVIEW", MARGIN, 16f, pdf.bold(), NAVY);
        pdf.down(25f);

        pdf.text("Student: " + safe(studentName), MARGIN, 11f, pdf.bold(), Color.BLACK);
        pdf.down(17f);
        pdf.text("Enrollment No.: " + safe(enrollment), MARGIN, BODY_SIZE, pdf.normal(), MUTED);
        pdf.down(15f);
        pdf.text("Exam ID: " + safe(exam.id()), MARGIN, BODY_SIZE, pdf.normal(), MUTED);
        pdf.down(15f);
        pdf.text("Subject: " + safe(exam.subject()), MARGIN, BODY_SIZE, pdf.normal(), MUTED);
        pdf.down(15f);
        pdf.wrappedText(
                "Topics: " + safe(exam.topicNamesForDisplay()),
                MARGIN,
                CONTENT_WIDTH,
                BODY_SIZE,
                LINE_HEIGHT,
                pdf.normal(),
                MUTED
        );

        pdf.down(4f);
        pdf.line(MARGIN, pdf.y(), PAGE_SIZE.getWidth() - MARGIN, pdf.y(), BORDER, 0.8f);
        pdf.down(18f);

        double percentage = score.totalMarks() == 0
                ? 0.0
                : score.obtainedMarks() * 100.0 / score.totalMarks();

        pdf.text(
                String.format(
                        Locale.ROOT,
                        "Marks: %d/%d     Percentage: %.2f%%",
                        score.obtainedMarks(),
                        score.totalMarks(),
                        percentage
                ),
                MARGIN,
                12f,
                pdf.bold(),
                NAVY
        );
        pdf.down(20f);
        pdf.text(
                "Attempted: " + score.attempted()
                        + "     Correct: " + score.correct()
                        + "     Wrong: " + score.wrong()
                        + "     Unanswered: " + score.unanswered(),
                MARGIN,
                BODY_SIZE,
                pdf.bold(),
                MUTED
        );
        pdf.down(24f);
    }

    private void writeQuestion(
            PdfCanvas pdf,
            int displayedNumber,
            QuestionData question,
            Map<Integer, Integer> answers
    ) throws IOException {
        int id = questionId(question);
        Integer selected = answers.get(id);
        int correctOption = correctOption(question);
        boolean attempted = isValidOption(selected);
        boolean correct = attempted && selected == correctOption;

        Color statusColor = !attempted ? AMBER : correct ? GREEN : RED;
        String statusText = !attempted ? "NOT ANSWERED" : correct ? "CORRECT" : "INCORRECT";

        pdf.ensureSpace(130f);
        pdf.line(MARGIN, pdf.y(), PAGE_SIZE.getWidth() - MARGIN, pdf.y(), statusColor, 2f);
        pdf.down(17f);
        pdf.text("Question " + displayedNumber + "  [ID: " + id + "]", MARGIN, 12f, pdf.bold(), NAVY);
        pdf.rightText(statusText, PAGE_SIZE.getWidth() - MARGIN, 9f, pdf.bold(), statusColor);
        pdf.down(22f);

        pdf.latexBlock(toDisplayLatex(question.question_txt()), MARGIN, CONTENT_WIDTH, QUESTION_SIZE, Color.BLACK);
        pdf.down(11f);

        writeQuestionImage(pdf, question.question_img_path());

        Map<Integer, String> options = options(question);
        List<Map.Entry<Integer, String>> orderedOptions = new ArrayList<>(options.entrySet());
        orderedOptions.sort(Comparator.comparingInt(Map.Entry::getKey));

        for (Map.Entry<Integer, String> option : orderedOptions) {
            writeOption(
                    pdf,
                    option.getKey(),
                    option.getValue(),
                    Objects.equals(selected, option.getKey()),
                    option.getKey() == correctOption
            );
        }

        pdf.down(5f);
        Color answerColor = !attempted ? AMBER : correct ? GREEN : RED;
        String answerLine = "Student answer: "
                + (attempted ? optionLetter(selected) : "Not answered")
                + "    |    Correct answer: "
                + optionLetter(correctOption);
        pdf.wrappedText(answerLine, MARGIN, CONTENT_WIDTH, BODY_SIZE, LINE_HEIGHT, pdf.bold(), answerColor);
        pdf.down(20f);
    }

    private void writeOption(
            PdfCanvas pdf,
            int index,
            String value,
            boolean selected,
            boolean correct
    ) throws IOException {
        Color color = MUTED;
        String status = "";

        if (correct && selected) {
            color = GREEN;
            status = "CORRECT - SELECTED";
        } else if (correct) {
            color = GREEN;
            status = "CORRECT ANSWER";
        } else if (selected) {
            color = RED;
            status = "SELECTED - WRONG";
        }

        pdf.ensureSpace(35f);
        float rowTop = pdf.y();
        float labelX = MARGIN + 12f;
        float contentX = MARGIN + 42f;
        float contentWidth = PAGE_SIZE.getWidth() - MARGIN - contentX;

        pdf.text(optionLetter(index) + ".", labelX, BODY_SIZE,
                correct || selected ? pdf.bold() : pdf.normal(), color);

        if (!status.isBlank()) {
            pdf.text("[" + status + "]", contentX, 8.3f, pdf.bold(), color);
            pdf.down(13f);
        }

        float before = pdf.y();
        pdf.latexBlock(toDisplayLatex(value), contentX, contentWidth, OPTION_SIZE, color);
        float used = before - pdf.y();
        if (used < 13f) {
            pdf.setY(rowTop - 13f);
        }
        pdf.down(8f);
    }

    private void writeQuestionImage(PdfCanvas pdf, String imagePath) throws IOException {
        File imageFile = resolveImage(imagePath);
        if (imageFile == null) {
            return;
        }

        PDImageXObject image = PDImageXObject.createFromFileByContent(imageFile, pdf.document());
        float scale = Math.min(1f, Math.min(CONTENT_WIDTH / image.getWidth(), 230f / image.getHeight()));
        float width = image.getWidth() * scale;
        float height = image.getHeight() * scale;

        pdf.ensureSpace(height + 14f);
        float x = MARGIN + (CONTENT_WIDTH - width) / 2f;
        pdf.stream().drawImage(image, x, pdf.y() - height, width, height);
        pdf.down(height + 12f);
    }

    private void writeFooter(PdfCanvas pdf) throws IOException {
        pdf.ensureSpace(34f);
        pdf.down(8f);
        pdf.line(MARGIN, pdf.y(), PAGE_SIZE.getWidth() - MARGIN, pdf.y(), BORDER, 0.7f);
        pdf.down(16f);
        pdf.text("Generated by Graded Attendance", MARGIN, SMALL_SIZE, pdf.normal(), Color.GRAY);
    }

    /** Converts plain, Unicode-math and mixed $...$ content into JLaTeXMath input. */
    private String toDisplayLatex(String raw) {
        String value = cleanSource(raw);
        if (value.isBlank()) {
            return "\\text{No content available}";
        }

        value = stripOuterMathDelimiters(value);
        value = unicodeToLatex(value);
        value = normalizeUnsupportedCommands(value);

        Matcher inlineMatcher = INLINE_MATH.matcher(value);
        if (inlineMatcher.find()) {
            StringBuilder mixed = new StringBuilder();
            int start = 0;
            do {
                appendText(mixed, value.substring(start, inlineMatcher.start()));
                mixed.append('{').append(inlineMatcher.group(1).trim()).append('}');
                start = inlineMatcher.end();
            } while (inlineMatcher.find());
            appendText(mixed, value.substring(start));
            return mixed.toString();
        }

        if (looksMathematical(value)) {
            return normalizeMathWords(value);
        }
        return "\\text{" + escapeText(value) + "}";
    }

    private boolean looksMathematical(String value) {
        return LATEX_COMMAND.matcher(value).find()
                || MATH_WORD.matcher(value).find()
                || value.matches(".*(?:[=+*/^_]|\\d\\s*:\\s*\\d).*?")
                || value.contains("^{")
                || value.contains("_{");
    }

    private String normalizeMathWords(String value) {
        String result = value;
        result = result.replaceAll("(?i)\\bcosec\\b", "\\\\mathrm{cosec}");
        result = result.replaceAll("(?i)\\bcsc\\b", "\\\\csc");
        result = result.replaceAll("(?i)\\bsec\\b", "\\\\sec");
        result = result.replaceAll("(?i)\\bcot\\b", "\\\\cot");
        result = result.replaceAll("(?i)\\btan\\b", "\\\\tan");
        result = result.replaceAll("(?i)\\bsin\\b", "\\\\sin");
        result = result.replaceAll("(?i)\\bcos\\b", "\\\\cos");
        result = result.replaceAll("(?i)\\blog\\b", "\\\\log");
        result = result.replaceAll("(?i)\\bln\\b", "\\\\ln");
        return result;
    }

    private String unicodeToLatex(String value) {
        StringBuilder output = new StringBuilder();
        int i = 0;
        while (i < value.length()) {
            char ch = value.charAt(i);
            if (isSubscript(ch)) {
                StringBuilder group = new StringBuilder();
                while (i < value.length() && isSubscript(value.charAt(i))) {
                    group.append(subscriptValue(value.charAt(i++)));
                }
                output.append("_{").append(group).append('}');
                continue;
            }
            if (isSuperscript(ch)) {
                StringBuilder group = new StringBuilder();
                while (i < value.length() && isSuperscript(value.charAt(i))) {
                    group.append(superscriptValue(value.charAt(i++)));
                }
                output.append("^{").append(group).append('}');
                continue;
            }
            output.append(ch);
            i++;
        }

        return output.toString()
                .replace("×", "\\times ")
                .replace("÷", "\\div ")
                .replace("−", "-")
                .replace("–", "-")
                .replace("≤", "\\leq ")
                .replace("≥", "\\geq ")
                .replace("≠", "\\neq ")
                .replace("∞", "\\infty ")
                .replace("√", "\\sqrt{}")
                .replace("π", "\\pi ")
                .replace("θ", "\\theta ")
                .replace("α", "\\alpha ")
                .replace("β", "\\beta ")
                .replace("γ", "\\gamma ")
                .replace("δ", "\\delta ")
                .replace("λ", "\\lambda ")
                .replace("μ", "\\mu ")
                .replace("σ", "\\sigma ")
                .replace("φ", "\\phi ")
                .replace("ω", "\\omega ")
                .replace("°", "^{\\circ}")
                .replace("→", "\\rightarrow ")
                .replace("←", "\\leftarrow ")
                .replace("⇒", "\\Rightarrow ")
                .replace("⇔", "\\Leftrightarrow ")
                .replace("∠", "\\angle ")
                .replace("±", "\\pm ")
                .replace("∓", "\\mp ")
                .replace("≈", "\\approx ")
                .replace("∝", "\\propto ")
                .replace("∑", "\\sum ")
                .replace("∏", "\\prod ")
                .replace("∫", "\\int ");
    }

    private String normalizeUnsupportedCommands(String value) {
        return value
                .replaceAll("\\\\operatorname\\s*\\{([^{}]*)}", "\\\\mathrm{$1}")
                .replaceAll("\\\\arccosec(?![A-Za-z])", "\\\\mathrm{arccosec}")
                .replaceAll("\\\\arcsec(?![A-Za-z])", "\\\\mathrm{arcsec}")
                .replaceAll("\\\\cosec(?![A-Za-z])", "\\\\mathrm{cosec}");
    }

    private void appendText(StringBuilder output, String text) {
        if (text == null || text.isBlank()) {
            output.append("\\;");
        } else {
            output.append("\\text{").append(escapeText(text)).append('}');
        }
    }

    private String escapeText(String text) {
        StringBuilder result = new StringBuilder();
        for (char ch : text.toCharArray()) {
            switch (ch) {
                case '\\' -> result.append("\\backslash ");
                case '{' -> result.append("\\{");
                case '}' -> result.append("\\}");
                case '%' -> result.append("\\%");
                case '#' -> result.append("\\#");
                case '&' -> result.append("\\&");
                case '_' -> result.append("\\_");
                case '$' -> result.append("\\$");
                case '^' -> result.append("\\hat{}");
                default -> result.append(ch);
            }
        }
        return result.toString();
    }

    private String cleanSource(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw
                .replace("<br>", " ")
                .replace("<br/>", " ")
                .replace("<br />", " ");
        value = HTML_TAG.matcher(value).replaceAll("");
        return value
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
                .replace("&nbsp;", " ")
                .replace('\r', ' ')
                .replace('\n', ' ')
                .replace('\t', ' ')
                .trim()
                .replaceAll("\\s+", " ");
    }

    private String stripOuterMathDelimiters(String value) {
        String text = value.trim();
        if (text.length() >= 4 && text.startsWith("$$") && text.endsWith("$$")) {
            return text.substring(2, text.length() - 2).trim();
        }
        if (text.length() >= 2 && text.startsWith("$") && text.endsWith("$")) {
            return text.substring(1, text.length() - 1).trim();
        }
        if (text.length() >= 4 && text.startsWith("\\(") && text.endsWith("\\)")) {
            return text.substring(2, text.length() - 2).trim();
        }
        if (text.length() >= 4 && text.startsWith("\\[") && text.endsWith("\\]")) {
            return text.substring(2, text.length() - 2).trim();
        }
        return text;
    }

    private Map<Integer, String> options(QuestionData question) {
        if (question.option_data() == null || question.option_data().options() == null) {
            return Collections.emptyMap();
        }
        return question.option_data().options();
    }

    private int correctOption(QuestionData question) {
        return question.option_data() == null ? 0 : question.option_data().option_index();
    }

    private int questionId(QuestionData question) {
        if (question == null || isBlank(question.question_id())) {
            throw new IllegalArgumentException("Question ID cannot be blank.");
        }
        try {
            return Integer.parseInt(question.question_id().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid question ID: " + question.question_id(), e);
        }
    }

    private File resolveImage(String imagePath) {
        if (isBlank(imagePath)) {
            return null;
        }
        File direct = new File(imagePath.trim());
        if (direct.isFile()) {
            return direct;
        }
        File relative = new File(Main.getRootPath(), imagePath.trim());
        return relative.isFile() ? relative : null;
    }

    private InputStream resource(String path) {
        InputStream stream = getClass().getResourceAsStream(path);
        if (stream == null) {
            throw new IllegalStateException("Required PDF resource was not found: " + path);
        }
        return stream;
    }

    private boolean isValidOption(Integer option) {
        return option != null && option >= 1 && option <= 4;
    }

    private String optionLetter(int option) {
        return switch (option) {
            case 1 -> "A";
            case 2 -> "B";
            case 3 -> "C";
            case 4 -> "D";
            default -> "-";
        };
    }

    private String safe(Object value) {
        if (value == null || value.toString().isBlank()) {
            return "Not available";
        }
        return sanitizePdfText(value.toString().trim());
    }

    private String requireText(String value, String message) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String sanitizePdfText(String value) {
        return value == null
                ? ""
                : value.replace('\0', ' ')
                .replace('\t', ' ')
                .replaceAll("[\\p{Cc}&&[^\\n\\r]]", "");
    }

    private String sanitizeFileName(String value) {
        String result = isBlank(value)
                ? "Answer_Review.pdf"
                : value.trim()
                .replaceAll("[\\\\/:*?\"<>|]", "_")
                .replaceAll("\\s+", "_")
                .replaceAll("_+", "_");

        if (!result.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            result += ".pdf";
        }
        return result.length() > 150 ? result.substring(0, 146) + ".pdf" : result;
    }

    private boolean isSubscript(char ch) {
        return "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₐₑₕᵢⱼₖₗₘₙₒₚᵣₛₜᵤᵥₓ".indexOf(ch) >= 0;
    }

    private String subscriptValue(char ch) {
        String source = "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₐₑₕᵢⱼₖₗₘₙₒₚᵣₛₜᵤᵥₓ";
        String target = "0123456789+-=()aehijklmnoprstuvx";
        int index = source.indexOf(ch);
        return index >= 0 ? String.valueOf(target.charAt(index)) : String.valueOf(ch);
    }

    private boolean isSuperscript(char ch) {
        return "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿᵃᵇᶜᵈᵉᶠᵍʰⁱʲᵏˡᵐᵒᵖʳˢᵗᵘᵛʷˣʸᶻ".indexOf(ch) >= 0;
    }

    private String superscriptValue(char ch) {
        String source = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿᵃᵇᶜᵈᵉᶠᵍʰⁱʲᵏˡᵐᵒᵖʳˢᵗᵘᵛʷˣʸᶻ";
        String target = "0123456789+-=()nabcdefghijklmnopqrstuvwyxz";
        int index = source.indexOf(ch);
        return index >= 0 && index < target.length()
                ? String.valueOf(target.charAt(index))
                : String.valueOf(ch);
    }


    /**
     * Uses the same rendering concept as ExamPdfGenerator: a LatexView is laid
     * out and snapshotted at 6x on the JavaFX Application Thread. The bitmap is
     * cached and embedded losslessly in PDFBox.
     */
    private BufferedImage renderLatexImage(String formula, float fontSize, Color awtColor) {
        RenderKey key = new RenderKey(formula, fontSize, awtColor.getRGB());
        BufferedImage cached = latexImageCache.get(key);
        if (cached != null) {
            return cached;
        }

        LatexView view = new LatexView();
        applyLatexViewValue(view, formula, fontSize);
        view.applyCss();
        view.autosize();

        // LatexView extends Canvas and updates its own canvas dimensions after
        // the formula is rendered, matching the ExamPdfGenerator workflow.
        double logicalWidth = Math.max(1.0, view.getWidth());
        double logicalHeight = Math.max(1.0, view.getHeight());
        if (!Double.isFinite(logicalWidth) || logicalWidth <= 1.0) {
            logicalWidth = Math.max(1.0, view.getBoundsInLocal().getWidth());
        }
        if (!Double.isFinite(logicalHeight) || logicalHeight <= 1.0) {
            logicalHeight = Math.max(1.0, view.getBoundsInLocal().getHeight());
        }

        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(javafx.scene.paint.Color.TRANSPARENT);
        parameters.setTransform(new Scale(RENDER_SCALE, RENDER_SCALE));

        WritableImage snapshot = new WritableImage(
                Math.max(1, (int) Math.ceil(logicalWidth * RENDER_SCALE)),
                Math.max(1, (int) Math.ceil(logicalHeight * RENDER_SCALE))
        );
        view.snapshot(parameters, snapshot);

        BufferedImage image = SwingFXUtils.fromFXImage(snapshot, null);
        BufferedImage tinted = tintPreservingAlpha(image, awtColor);
        latexImageCache.put(key, tinted);
        return tinted;
    }

    /**
     * LatexView versions in this project have used either JavaBean setters or
     * JavaFX properties. Reflection keeps this generator compatible with both
     * forms without duplicating LatexView implementation details.
     */
    private void applyLatexViewValue(LatexView view, String formula, float fontSize) {
        boolean formulaApplied = invokeSetter(view, "setFormula", String.class, formula);
        if (!formulaApplied) {
            formulaApplied = invokePropertySetter(view, "formulaProperty", formula);
        }
        if (!formulaApplied) {
            throw new IllegalStateException("LatexView does not expose setFormula(String) or formulaProperty().");
        }

        boolean sizeApplied = invokeSetter(view, "setFontSize", double.class, (double) fontSize)
                || invokeSetter(view, "setFontSize", float.class, fontSize)
                || invokePropertySetter(view, "fontSizeProperty", (double) fontSize);
        if (!sizeApplied) {
            view.setStyle("-fx-font-size: " + fontSize + "px;");
        }
    }

    private boolean invokeSetter(Object target, String method, Class<?> parameterType, Object value) {
        try {
            target.getClass().getMethod(method, parameterType).invoke(target, value);
            return true;
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private boolean invokePropertySetter(Object target, String method, Object value) {
        try {
            Object property = target.getClass().getMethod(method).invoke(target);
            if (property instanceof javafx.beans.property.Property writable) {
                writable.setValue(value);
                return true;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Fall through to the next supported LatexView API.
        }
        return false;
    }

    private BufferedImage tintPreservingAlpha(BufferedImage source, Color color) {
        BufferedImage result = new BufferedImage(
                source.getWidth(),
                source.getHeight(),
                BufferedImage.TYPE_INT_ARGB
        );
        int rgb = color.getRGB() & 0x00FFFFFF;
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                int alpha = (source.getRGB(x, y) >>> 24) & 0xFF;
                result.setRGB(x, y, (alpha << 24) | rgb);
            }
        }
        return result;
    }

    private record RenderKey(String formula, float fontSize, int rgb) { }

    public record AnswerReviewPdfResult(
            String studentEd,
            String studentName,
            int obtainedMarks,
            int totalMarks,
            int attempted,
            int correct,
            int wrong,
            int unanswered,
            File pdfFile
    ) { }

    private record Score(
            int attempted,
            int correct,
            int wrong,
            int unanswered,
            int obtainedMarks,
            int totalMarks
    ) { }

    private final class PdfCanvas implements AutoCloseable {
        private final PDDocument document;
        private final PDFont normalFont;
        private final PDFont boldFont;
        private PDPageContentStream stream;
        private float y;

        private PdfCanvas(PDDocument document, PDFont normalFont, PDFont boldFont) throws IOException {
            this.document = document;
            this.normalFont = normalFont;
            this.boldFont = boldFont;
            newPage();
        }

        private void newPage() throws IOException {
            closeStream();
            PDPage page = new PDPage(PAGE_SIZE);
            document.addPage(page);
            stream = new PDPageContentStream(
                    document,
                    page,
                    PDPageContentStream.AppendMode.OVERWRITE,
                    true,
                    true
            );
            y = PAGE_SIZE.getHeight() - TOP_MARGIN;
        }

        private void ensureSpace(float requiredHeight) throws IOException {
            if (y - requiredHeight < BOTTOM_MARGIN) {
                newPage();
            }
        }

        private void text(String text, float x, float size, PDFont font, Color color) throws IOException {
            String value = text == null ? "" : text.replace('\0', ' ');
            if (value.isBlank()) {
                return;
            }
            stream.beginText();
            try {
                stream.setFont(font, size);
                stream.setNonStrokingColor(color);
                stream.newLineAtOffset(x, y);
                stream.showText(value);
            } finally {
                stream.endText();
            }
        }

        private void rightText(String text, float right, float size, PDFont font, Color color) throws IOException {
            float width = font.getStringWidth(text) / 1000f * size;
            text(text, right - width, size, font, color);
        }

        private void wrappedText(
                String text,
                float x,
                float maxWidth,
                float size,
                float lineHeight,
                PDFont font,
                Color color
        ) throws IOException {
            for (String line : wrap(text, font, size, maxWidth)) {
                ensureSpace(lineHeight);
                text(line, x, size, font, color);
                down(lineHeight);
            }
        }

        private List<String> wrap(String text, PDFont font, float size, float maxWidth) throws IOException {
            String value = text == null ? "" : text.trim().replaceAll("\\s+", " ");
            if (value.isBlank()) {
                return List.of("");
            }

            List<String> lines = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (String word : value.split(" ")) {
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (width(candidate, font, size) <= maxWidth) {
                    current.setLength(0);
                    current.append(candidate);
                } else {
                    if (!current.isEmpty()) {
                        lines.add(current.toString());
                    }
                    current.setLength(0);
                    current.append(word);
                }
            }
            if (!current.isEmpty()) {
                lines.add(current.toString());
            }
            return lines;
        }

        private float width(String text, PDFont font, float size) throws IOException {
            return font.getStringWidth(text) / 1000f * size;
        }

        private void latexBlock(
                String formula,
                float x,
                float maxWidth,
                float fontSize,
                Color color
        ) throws IOException {
            BufferedImage rendered = renderLatexImage(formula, fontSize, color);
            float width = (float) (rendered.getWidth() / RENDER_SCALE);
            float height = (float) (rendered.getHeight() / RENDER_SCALE);

            if (width > maxWidth && maxWidth > 0) {
                float scale = maxWidth / width;
                width *= scale;
                height *= scale;
            }

            ensureSpace(height + 3f);
            PDImageXObject image = LosslessFactory.createFromImage(document, rendered);
            stream.drawImage(image, x, y - height, width, height);
            down(Math.max(height, 12f));
        }

        private void line(
                float x1,
                float y1,
                float x2,
                float y2,
                Color color,
                float width
        ) throws IOException {
            stream.setStrokingColor(color);
            stream.setLineWidth(width);
            stream.moveTo(x1, y1);
            stream.lineTo(x2, y2);
            stream.stroke();
        }

        private void down(float amount) {
            y -= amount;
        }

        private float y() {
            return y;
        }

        private void setY(float y) {
            this.y = y;
        }

        private PDFont normal() {
            return normalFont;
        }

        private PDFont bold() {
            return boldFont;
        }

        private PDDocument document() {
            return document;
        }

        private PDPageContentStream stream() {
            return stream;
        }

        private void closeStream() throws IOException {
            if (stream != null) {
                stream.close();
                stream = null;
            }
        }

        @Override
        public void close() throws IOException {
            closeStream();
        }
    }
}
