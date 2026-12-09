package org.graded_classes.graded_attendance.components;
import javafx.css.StyleableObjectProperty;
import javafx.css.converter.PaintConverter;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.application.Platform;
import javafx.beans.DefaultProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.property.StringPropertyBase;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableFloatProperty;
import javafx.css.StyleableProperty;
import javafx.css.converter.SizeConverter;
import javafx.geometry.NodeOrientation;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.text.Font;
import org.jfree.fx.FXGraphics2D;
import org.scilab.forge.jlatexmath.ParseException;
import org.scilab.forge.jlatexmath.TeXConstants;
import org.scilab.forge.jlatexmath.TeXFormula;
import org.scilab.forge.jlatexmath.TeXIcon;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * JavaFX Canvas used for rendering LaTeX formulas with JLaTeXMath.
 *
 * <p>The component supports the CSS property {@code -fx-font-size} and the default style class {@code latex-view}.</p>
 *
 * <p>AtlantaFX should be applied globally to the JavaFX application. This component can then be styled through the {@code latex-view} CSS class.</p>
 *
 * @author Helal Anwar
 */
@DefaultProperty("formula")
public class LatexView extends Canvas {
    private static final Paint DEFAULT_TEXT_FILL = Color.BLACK;

    /**
     * Default CSS style class.
     */
    private static final String DEFAULT_STYLE_CLASS = "latex-view";

    /**
     * Default formula text.
     */
    private static final String DEFAULT_FORMULA = "";

    /**
     * Formula displayed when parsing fails.
     */
    private static final String ERROR_FORMULA = "\\textcolor{red}{\\text{Error}}";

    /**
     * Default formula size.
     */
    private static final float DEFAULT_SIZE = (float) Font.getDefault().getSize();

    /**
     * JLaTeXMath font resource directories.
     */
    private static final String[] FONT_RESOURCE_ROOTS = {
            "org/scilab/forge/jlatexmath/fonts/",
            "org/scilab/forge/jlatexmath/cyrillic/fonts/",
            "org/scilab/forge/jlatexmath/greek/fonts/"
    };

    static {
        loadJLatexMathFonts();
    }
    /**
     * Immediately parses and renders the current formula.
     *
     * <p>This method must be called on the JavaFX Application Thread.</p>
     */
    public final void renderNow() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException(
                    "LatexView.renderNow() must be called on the JavaFX Application Thread."
            );
        }

        /*
         * Cancel the logical pending state. A previously queued render may still
         * execute, but it will simply render the same current property values.
         */
        renderPending = false;
        updateFormula();
    }
    private StyleableObjectProperty<Paint> textFill;
    private StringProperty formula;
    private StyleableFloatProperty size;

    private TeXIcon texIcon;

    /*
     * Prevents multiple render operations from being added to the JavaFX event queue during the same CSS/property update cycle.
     */
    private boolean renderPending;

    /**
     * Creates an empty LatexView.
     */
    public LatexView() {
        initialize();
    }

    /**
     * Creates a LatexView displaying the supplied formula.
     *
     * @param formula LaTeX formula
     */
    public LatexView(String formula) {
        initialize();
        setFormula(formula);
    }

    /**
     * Initializes the custom component.
     */
    private void initialize() {
        getStyleClass().add(DEFAULT_STYLE_CLASS);
        setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);

        /*
         * Schedule the first render after JavaFX has applied CSS.
         */
        requestRender();
    }

    /**
     * Formula foreground colour.
     *
     * <p>This property can be styled using {@code -fx-text-fill}.</p>
     *
     * @return formula foreground colour property
     */
    public final StyleableObjectProperty<Paint> textFillProperty() {
        if (textFill == null) {
            textFill = new StyleableObjectProperty<>(DEFAULT_TEXT_FILL) {

                @Override
                protected void invalidated() {
                    requestRender();
                }

                @Override
                public Object getBean() {
                    return LatexView.this;
                }

                @Override
                public String getName() {
                    return "textFill";
                }

                @Override
                public CssMetaData<LatexView, Paint> getCssMetaData() {
                    return StyleableProperties.TEXT_FILL;
                }
            };
        }

        return textFill;
    }

    public final void setTextFill(Paint value) {
        textFillProperty().set(value == null ? DEFAULT_TEXT_FILL : value);
    }

    public final Paint getTextFill() {
        Paint value = textFillProperty().get();
        return value == null ? DEFAULT_TEXT_FILL : value;
    }

    /**
     * Schedules formula rendering on the JavaFX Application Thread.
     */
    private void requestRender() {
        if (renderPending) {
            return;
        }

        renderPending = true;

        Platform.runLater(() -> {
            renderPending = false;
            updateFormula();
        });
    }

    /**
     * Parses and renders the current formula.
     */
    private void updateFormula() {
        /*
         * This method should always execute on the JavaFX Application Thread. The extra guard also makes direct internal calls safe.
         */
        if (!Platform.isFxApplicationThread()) {
            requestRender();
            return;
        }

        TeXFormula parsedFormula = createFormula(getFormula());

        float formulaSize = Math.max(1.0f, getSize());

        texIcon = parsedFormula.createTeXIcon(TeXConstants.STYLE_DISPLAY, formulaSize);

        /*
         * Apply the styled foreground colour (-fx-text-fill) to the rendered icon.
         * JLaTeXMath defaults to java.awt.Color.BLACK and does not read JavaFX paints on its own.
         */
        applyTextFill(texIcon);

        double iconWidth = Math.max(1.0, texIcon.getIconWidth());
        double iconHeight = Math.max(1.0, texIcon.getIconHeight());

        /*
         * Resizing Canvas clears its drawing surface, so resize before painting the formula.
         */
        if (Double.compare(getWidth(), iconWidth) != 0) {
            setWidth(iconWidth);
        }

        if (Double.compare(getHeight(), iconHeight) != 0) {
            setHeight(iconHeight);
        }

        GraphicsContext graphicsContext = getGraphicsContext2D();

        graphicsContext.clearRect(0, 0, getWidth(), getHeight());

        FXGraphics2D graphics = new FXGraphics2D(graphicsContext);

        try {
            texIcon.paintIcon(null, graphics, 0, 0);
        } finally {
            graphics.dispose();
        }

        /*
         * Canvas does not provide requestLayout(). Its parent is responsible for laying out the resized Canvas.
         */
        if (getParent() != null) {
            getParent().requestLayout();
        }
    }

    /**
     * Applies the current {@link #getTextFill()} value to the supplied icon.
     *
     * <p>JLaTeXMath only understands {@link java.awt.Color} as a solid foreground,
     * so arbitrary JavaFX {@link Paint} implementations (gradients, images) are
     * replaced by the default colour.</p>
     *
     * @param icon rendered TeX icon
     */
    private void applyTextFill(TeXIcon icon) {
        if (icon == null) {
            return;
        }

        Paint paint = getTextFill();

        if (paint instanceof Color color) {
            icon.setForeground(new java.awt.Color(
                    (float) color.getRed(),
                    (float) color.getGreen(),
                    (float) color.getBlue(),
                    (float) color.getOpacity()
            ));
            return;
        }

        icon.setForeground(java.awt.Color.BLACK);
    }

    /**
     * Creates a TeXFormula from the supplied expression.
     *
     * @param value formula value
     * @return parsed formula or an error formula
     */
    private TeXFormula createFormula(String value) {
        String safeFormula = value == null ? DEFAULT_FORMULA : value;

        try {
            return new TeXFormula(safeFormula);

        } catch (ParseException exception) {
            System.err.println("Unable to parse LaTeX formula: " + safeFormula);
            System.err.println(exception.getMessage());

            return createErrorFormula(exception);
        }
    }

    /**
     * Creates the fallback error formula.
     *
     * @param originalException original parsing error
     * @return fallback formula
     */
    private TeXFormula createErrorFormula(ParseException originalException) {
        try {
            return new TeXFormula(ERROR_FORMULA);

        } catch (ParseException errorFormulaException) {
            /*
             * ERROR_FORMULA is a constant known to be valid. Reaching this point indicates a broken JLaTeXMath runtime.
             */
            throw new IllegalStateException("Unable to create the fallback LaTeX error formula.", originalException);
        }
    }

    /**
     * Canvas controls its dimensions from the rendered formula.
     *
     * @return false
     */
    @Override
    public boolean isResizable() {
        return false;
    }

    /**
     * Returns the preferred width of the rendered formula.
     *
     * @param height proposed height
     * @return preferred width
     */
    @Override
    public double prefWidth(double height) {
        if (texIcon != null) {
            return texIcon.getIconWidth();
        }

        return Math.max(0.0, getWidth());
    }

    /**
     * Returns the preferred height of the rendered formula.
     *
     * @param width proposed width
     * @return preferred height
     */
    @Override
    public double prefHeight(double width) {
        if (texIcon != null) {
            return texIcon.getIconHeight();
        }

        return Math.max(0.0, getHeight());
    }

    /**
     * Formula text property.
     *
     * @return formula property
     */
    public final StringProperty formulaProperty() {
        if (formula == null) {
            formula = new StringPropertyBase(DEFAULT_FORMULA) {

                @Override
                protected void invalidated() {
                    LatexView.this.requestRender();
                }

                @Override
                public Object getBean() {
                    return LatexView.this;
                }

                @Override
                public String getName() {
                    return "formula";
                }
            };
        }

        return formula;
    }

    /**
     * Sets the displayed formula.
     *
     * @param value LaTeX expression
     */
    public final void setFormula(String value) {
        formulaProperty().set(value == null ? DEFAULT_FORMULA : value);
    }

    /**
     * Returns the displayed formula.
     *
     * @return LaTeX expression
     */
    public final String getFormula() {
        String value = formulaProperty().get();
        return value == null ? DEFAULT_FORMULA : value;
    }

    /**
     * Formula font-size property.
     *
     * <p>The property can be styled using:</p>
     *
     * <pre>
     * .latex-view {
     *     -fx-font-size: 18px;
     * }
     * </pre>
     *
     * @return font-size property
     */
    public final StyleableFloatProperty sizeProperty() {
        if (size == null) {
            size = new StyleableFloatProperty(DEFAULT_SIZE) {

                @Override
                protected void invalidated() {
                    if (get() <= 0.0f) {
                        set(DEFAULT_SIZE);
                        return;
                    }

                    LatexView.this.requestRender();
                }

                @Override
                public Object getBean() {
                    return LatexView.this;
                }

                @Override
                public String getName() {
                    return "size";
                }

                @Override
                public CssMetaData<LatexView, Number> getCssMetaData() {
                    return StyleableProperties.SIZE;
                }
            };
        }

        return size;
    }

    /**
     * Sets the formula font size.
     *
     * @param value font size in pixels
     */
    public final void setSize(float value) {
        sizeProperty().set(value > 0.0f ? value : DEFAULT_SIZE);
    }

    /**
     * Returns the formula font size.
     *
     * @return font size in pixels
     */
    public final float getSize() {
        return sizeProperty().get();
    }

    /**
     * Loads all bundled JLaTeXMath fonts.
     */
    private static void loadJLatexMathFonts() {
        ClassLoader classLoader = LatexView.class.getClassLoader();

        for (String root : FONT_RESOURCE_ROOTS) {
            URL resourceUrl = classLoader.getResource(root);

            if (resourceUrl == null) {
                System.err.println("JLaTeXMath font directory not found: " + root);
                continue;
            }

            try {
                String protocol = resourceUrl.getProtocol();

                switch (protocol) {
                    case "file" -> loadFontsFromFileDirectory(resourceUrl);
                    case "jar" -> loadFontsFromJar(resourceUrl);
                    default -> System.err.println("Unsupported font resource protocol: " + protocol + " for " + resourceUrl);
                }

            } catch (Exception exception) {
                System.err.println("Failed to load fonts from " + root + ": " + exception.getMessage());
            }
        }
    }

    /**
     * Loads fonts from an unpacked classpath directory.
     *
     * @param resourceUrl resource directory URL
     * @throws Exception if the directory cannot be read
     */
    private static void loadFontsFromFileDirectory(URL resourceUrl) throws Exception {
        Path directory = Paths.get(resourceUrl.toURI());
        loadFontsFromPath(directory);
    }

    /**
     * Loads fonts from a packaged JAR.
     *
     * @param resourceUrl JAR resource URL
     * @throws Exception if the JAR cannot be accessed
     */
    private static void loadFontsFromJar(URL resourceUrl) throws Exception {
        String resourceSpec = resourceUrl.toString();
        int separatorIndex = resourceSpec.indexOf("!/");

        if (separatorIndex < 0) {
            System.err.println("Invalid JAR resource URL: " + resourceUrl);
            return;
        }

        URI jarUri = URI.create(resourceSpec.substring(0, separatorIndex));

        String entryPath = resourceSpec.substring(separatorIndex + 1);

        FileSystem fileSystem;
        boolean closeFileSystem = false;

        try {
            try {
                fileSystem = FileSystems.newFileSystem(jarUri, Map.of());

                closeFileSystem = true;

            } catch (FileSystemAlreadyExistsException exception) {
                fileSystem = FileSystems.getFileSystem(jarUri);
            }

            Path directory = fileSystem.getPath("/" + entryPath);

            loadFontsFromPath(directory);

        } finally {
            /*
             * Only close a file system created by this method. Never close a shared, already-existing JAR file system.
             */
            if (closeFileSystem) {
                try {
                    FileSystem openedFileSystem = FileSystems.getFileSystem(jarUri);

                    if (openedFileSystem.isOpen()) {
                        openedFileSystem.close();
                    }

                } catch (Exception exception) {
                    System.err.println("Could not close the font JAR file system: " + exception.getMessage());
                }
            }
        }
    }

    /**
     * Loads all TTF files under the supplied directory.
     *
     * @param directory font directory
     * @throws IOException if the path cannot be traversed
     */
    private static void loadFontsFromPath(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            System.err.println("Font directory does not exist: " + directory);
            return;
        }

        try (Stream<Path> paths = Files.walk(directory)) {
            paths.filter(Files::isRegularFile).filter(LatexView::isTrueTypeFont).forEach(LatexView::loadFont);
        }
    }

    /**
     * Tests whether the path represents a TTF file.
     *
     * @param path file path
     * @return true for TTF files
     */
    private static boolean isTrueTypeFont(Path path) {
        String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return fileName.endsWith(".ttf");
    }

    /**
     * Loads one font into JavaFX.
     *
     * @param fontPath font path
     */
    private static void loadFont(Path fontPath) {
        try (InputStream inputStream = Files.newInputStream(fontPath)) {

            Font loadedFont = Font.loadFont(inputStream, -1);

            if (loadedFont == null) {
                System.err.println("JavaFX could not load font: " + fontPath);
            }

        } catch (Exception exception) {
            System.err.println("Error loading font " + fontPath + ": " + exception.getMessage());
        }
    }

    /**
     * CSS metadata supported by LatexView.
     */
    private static final class StyleableProperties {
        private static final CssMetaData<LatexView, Paint> TEXT_FILL = new CssMetaData<>("-fx-text-fill", PaintConverter.getInstance(), DEFAULT_TEXT_FILL) {
            @Override
            public boolean isSettable(LatexView node) {
                return node.textFill == null || !node.textFill.isBound();
            }

            @Override
            public StyleableProperty<Paint> getStyleableProperty(LatexView node) {
                return node.textFillProperty();
            }
        };
        /**
         * CSS metadata for -fx-font-size.
         */
        private static final CssMetaData<LatexView, Number> SIZE = new CssMetaData<>("-fx-font-size", SizeConverter.getInstance(), DEFAULT_SIZE) {
            @Override
            public boolean isSettable(LatexView node) {
                return node.size == null || !node.size.isBound();
            }

            @Override
            public StyleableProperty<Number> getStyleableProperty(LatexView node) {
                return node.sizeProperty();
            }
        };

        /**
         * Canvas metadata plus LatexView metadata.
         */
        private static final List<CssMetaData<? extends Styleable, ?>> STYLEABLES;


        static {
            List<CssMetaData<? extends Styleable, ?>> styleables = new ArrayList<>(Canvas.getClassCssMetaData());

            styleables.add(SIZE);
            styleables.add(TEXT_FILL);

            STYLEABLES = Collections.unmodifiableList(styleables);
        }

        private StyleableProperties() {
        }
    }

    /**
     * Returns the CSS metadata supported by this class.
     *
     * @return CSS metadata
     */
    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return StyleableProperties.STYLEABLES;
    }

    /**
     * Returns the CSS metadata supported by this instance.
     *
     * @return CSS metadata
     */
    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return getClassCssMetaData();
    }
}