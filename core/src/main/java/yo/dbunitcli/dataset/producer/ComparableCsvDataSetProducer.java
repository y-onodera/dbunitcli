package yo.dbunitcli.dataset.producer;

import org.dbunit.dataset.common.handlers.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import yo.dbunitcli.common.Source;
import yo.dbunitcli.common.TableMetaDataWithSource;
import yo.dbunitcli.dataset.*;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.CharacterIterator;
import java.text.StringCharacterIterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public record ComparableCsvDataSetProducer(ComparableDataSetParam param) implements ComparableDataSetProducer {
    private static final Logger LOGGER = LoggerFactory.getLogger(ComparableCsvDataSetProducer.class);
    private static final Pattern BACKSLASH = Pattern.compile("(?!<\\\\)\\\\(?![\\\\\"])");
    private static final Set<Charset> UNICODE = Set.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16
            , StandardCharsets.UTF_16LE, StandardCharsets.UTF_16BE);

    @Override
    public boolean isParallelizableSource() {
        return true;
    }

    @Override
    public ComparableTableMappingTask createTableMappingTask(final Source source) {
        return new CsvTableExecutor(source, this.param);
    }

    private static class CsvTableExecutor implements ComparableTableMappingTask {
        private final Source source;
        private final ComparableDataSetParam param;
        private Pipeline pipeline;

        CsvTableExecutor(final Source source, final ComparableDataSetParam param) {
            this.source = source;
            this.param = param;
            this.resetThePipeline();
        }

        @Override
        public Source source() {
            return this.source;
        }

        @Override
        public ComparableDataSetParam param() {
            return this.param;
        }

        @Override
        public void run(final ComparableTableMappingContext context) {
            ComparableCsvDataSetProducer.LOGGER.info("produce - start filePath={}", this.source.filePath());
            try (final PushbackInputStream in = new PushbackInputStream(new FileInputStream(this.source.filePath()), 3)) {
                final Reader reader = new BufferedReader(new InputStreamReader(in, this.charset(in)));
                final LineNumberReader lineNumberReader = new LineNumberReader(reader);

                this.skipToStartRow(lineNumberReader);
                String[] headerName = this.param.headerNames();
                if (headerName == null) {
                    headerName = this.parseFirstLine(lineNumberReader, this.source.filePath());
                }
                final TableMetaDataWithSource metaData = this.source.createMetaData(headerName);
                final ComparableTableMapper mapper = context.createMapper(metaData);
                mapper.startTable();
                if (this.param.loadData() && mapper.hasOutput()) {
                    int rows = 0;
                    List<Object> columns;
                    while ((columns = this.readRecord(lineNumberReader)) != null) {
                        mapper.addRow(metaData.toRow(columns.toArray()));
                        rows++;
                    }
                    ComparableCsvDataSetProducer.LOGGER.info("produce - rows={}", rows);
                }
                mapper.endTable();
            } catch (final IOException e) {
                throw new AssertionError(e);
            }
            ComparableCsvDataSetProducer.LOGGER.info("produce - end   filePath={}", this.source.filePath());
        }

        @Override
        public ComparableTableMappingTask with(final ComparableDataSetParam.Builder builder) {
            return new CsvTableExecutor(this.source, builder.build());
        }

        private String[] parseFirstLine(final LineNumberReader lineNumberReader, final String source) {
            try {
                final String firstLine = lineNumberReader.readLine();
                if (firstLine == null) {
                    throw new AssertionError("The first line of " + source + " is null");
                } else {
                    return this.parse(firstLine).stream().map(Object::toString).toArray(String[]::new);
                }
            } catch (final IOException e) {
                throw new AssertionError(e);
            }
        }

        private List<Object> parse(final String csv) throws PipelineException, IllegalInputCharacterException {
            this.pipeline.resetProducts();
            final CharacterIterator iterator = new StringCharacterIterator(this.param.ignoreQuoted() ? csv : this.trimAroundQuoted(csv));
            for (char c = iterator.first(); c != '\uffff'; c = iterator.next()) {
                this.pipeline.handle(c);
            }
            this.pipeline.noMoreInput();
            this.pipeline.thePieceIsDone();
            return this.pipeline.getProducts();
        }

        private List<Object> readRecord(final LineNumberReader lineNumberReader) {
            try {
                String anotherLine = lineNumberReader.readLine();
                if (anotherLine == null) {
                    return null;
                }
                final StringBuilder buffer = new StringBuilder(this.escapeBackslash(anotherLine));
                List<Object> columns = null;
                while (columns == null) {
                    try {
                        columns = this.parse(buffer.toString());
                    } catch (final IllegalStateException e) {
                        // 引用符が閉じていないため、次の行も同じ値の続きとして読む
                        this.resetThePipeline();
                        anotherLine = lineNumberReader.readLine();
                        if (anotherLine == null) {
                            throw new AssertionError("Unterminated quoted value on line " + lineNumberReader.getLineNumber() + ". Offending line: " + buffer);
                        }
                        buffer.append("\n").append(this.escapeBackslash(anotherLine));
                    }
                }
                return columns;
            } catch (final IOException e) {
                throw new AssertionError(e);
            }
        }

        private String escapeBackslash(final String line) {
            return ComparableCsvDataSetProducer.BACKSLASH.matcher(line).replaceAll("\\\\\\\\");
        }

        // UTF-8・UTF-16系の指定のときは、先頭のBOMで文字コードを決めてBOMを読み飛ばす
        private Charset charset(final PushbackInputStream in) throws IOException {
            final Charset specified = Charset.forName(this.param.encoding());
            if (!ComparableCsvDataSetProducer.UNICODE.contains(specified)) {
                return specified;
            }
            final byte[] head = new byte[3];
            final int read = in.readNBytes(head, 0, 3);
            if (read == 3 && (head[0] & 0xFF) == 0xEF && (head[1] & 0xFF) == 0xBB && (head[2] & 0xFF) == 0xBF) {
                return StandardCharsets.UTF_8;
            }
            if (read >= 2 && (head[0] & 0xFF) == 0xFE && (head[1] & 0xFF) == 0xFF) {
                in.unread(head, 2, read - 2);
                return StandardCharsets.UTF_16BE;
            }
            if (read >= 2 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xFE) {
                in.unread(head, 2, read - 2);
                return StandardCharsets.UTF_16LE;
            }
            in.unread(head, 0, read);
            return specified;
        }

        // 値の空白は保持するが、引用符で囲んだ値の外側にある空白は値に含めない
        private String trimAroundQuoted(final String csv) {
            if (csv.indexOf('"') < 0) {
                return csv;
            }
            final char delimiter = this.param.delimiter();
            final StringBuilder result = new StringBuilder(csv.length());
            boolean inQuote = false;
            boolean pieceStart = true;
            boolean afterQuoted = false;
            int i = 0;
            while (i < csv.length()) {
                final char c = csv.charAt(i);
                if (inQuote) {
                    result.append(c);
                    if (c == '\\' && i + 1 < csv.length()) {
                        result.append(csv.charAt(++i));
                    } else if (c == '"') {
                        inQuote = false;
                        afterQuoted = true;
                    }
                    i++;
                    continue;
                }
                if (c != delimiter && Character.isWhitespace(c) && (pieceStart || afterQuoted)) {
                    int end = i;
                    while (end < csv.length() && csv.charAt(end) != delimiter && Character.isWhitespace(csv.charAt(end))) {
                        end++;
                    }
                    final boolean quoteFollows = end < csv.length() && csv.charAt(end) == '"';
                    final boolean pieceEnds = end == csv.length() || csv.charAt(end) == delimiter;
                    if ((pieceStart && quoteFollows) || (afterQuoted && pieceEnds)) {
                        i = end;
                        continue;
                    }
                }
                result.append(c);
                if (c == delimiter) {
                    pieceStart = true;
                    afterQuoted = false;
                } else {
                    if (c == '"' && pieceStart) {
                        inQuote = true;
                    }
                    pieceStart = false;
                    afterQuoted = false;
                }
                i++;
            }
            return result.toString();
        }

        private void skipToStartRow(final LineNumberReader reader) throws IOException {
            for (int i = 1; i < this.param.startRow(); i++) {
                final String line = reader.readLine();
                if (line == null) {
                    throw new IllegalStateException(
                            String.format("File has fewer lines than startRow. Required: %d, Actual: %d",
                                    this.param.startRow(), i));
                }
            }
        }

        private void resetThePipeline() {
            this.pipeline = new Pipeline() {
                @Override
                public void putFront(final PipelineComponent component) {
                    if (component instanceof WhitespacesHandler) {
                        super.putFront(IgnoreDelimiterWhitespacesHandler.GET(CsvTableExecutor.this.param.delimiter(), component));
                    } else if (component instanceof EnforceHandler) {
                        super.putFront(LightEnforceHandler.ENFORCE((EnforceHandler) component));
                    } else {
                        super.putFront(component);
                    }
                }
            };
            this.pipeline.getPipelineConfig().setSeparatorChar(this.param.delimiter());
            this.pipeline.putFront(SeparatorHandler.ENDPIECE());
            this.pipeline.putFront(EscapeHandler.ACCEPT());
            this.pipeline.putFront(IsAlnumHandler.QUOTE());
            if (!this.param.ignoreQuoted()) {
                this.pipeline.putFront(QuoteHandler.QUOTE());
            }
            this.pipeline.putFront(EscapeHandler.ESCAPE());
            this.pipeline.putFront(WhitespacesHandler.ACCEPT());
            this.pipeline.putFront(TransparentHandler.IGNORE());
        }
    }

    private static class IgnoreDelimiterWhitespacesHandler extends AbstractPipelineComponent {

        static Field HANDLE;

        static {
            try {
                IgnoreDelimiterWhitespacesHandler.HANDLE = AbstractPipelineComponent.class.getDeclaredField("helper");
            } catch (final NoSuchFieldException e) {
                throw new RuntimeException(e);
            }
            IgnoreDelimiterWhitespacesHandler.HANDLE.setAccessible(true);
        }

        private final char delimiter;

        public static PipelineComponent IGNORE(final char delimiter) {
            ComparableCsvDataSetProducer.LOGGER.debug("IGNORE() - start");
            return AbstractPipelineComponent.createPipelineComponent(new IgnoreDelimiterWhitespacesHandler(delimiter), new Ignore());
        }

        public static PipelineComponent ACCEPT(final char delimiter) {
            ComparableCsvDataSetProducer.LOGGER.debug("ACCEPT() - start");
            return AbstractPipelineComponent.createPipelineComponent(new IgnoreDelimiterWhitespacesHandler(delimiter), new Accept());
        }

        public static PipelineComponent GET(final char delimiter, final PipelineComponent component) {
            try {

                final Helper helper = (Helper) IgnoreDelimiterWhitespacesHandler.HANDLE.get(component);
                if (helper instanceof ACCEPT) {
                    return IgnoreDelimiterWhitespacesHandler.ACCEPT(delimiter);
                }
                return IgnoreDelimiterWhitespacesHandler.IGNORE(delimiter);
            } catch (final IllegalAccessException e) {
                throw new RuntimeException(e);
            }
        }

        IgnoreDelimiterWhitespacesHandler(final char delimiter) {
            this.delimiter = delimiter;
        }

        @Override
        public boolean canHandle(final char c) throws IllegalInputCharacterException {
            if (ComparableCsvDataSetProducer.LOGGER.isDebugEnabled()) {
                ComparableCsvDataSetProducer.LOGGER.debug("canHandle(c={}) - start", c);
            }
            return c != this.delimiter && Character.isWhitespace(c);
        }

        static class Ignore extends IGNORE {

        }

        static class Accept extends ACCEPT {

        }
    }

    private static class LightEnforceHandler extends AbstractPipelineComponent {
        static Field HANDLE;

        static {
            try {
                LightEnforceHandler.HANDLE = EnforceHandler.class.getDeclaredField("enforcedComponents");
            } catch (final NoSuchFieldException e) {
                throw new RuntimeException(e);
            }
            LightEnforceHandler.HANDLE.setAccessible(true);
        }

        private PipelineComponent[] enforcedComponents;
        private PipelineComponent theHandlerComponent;

        public static PipelineComponent ENFORCE(final EnforceHandler components) {
            final LightEnforceHandler handler = new LightEnforceHandler(components);
            return AbstractPipelineComponent.createPipelineComponent(handler, new ENFORCE(handler));
        }

        private LightEnforceHandler(final EnforceHandler components) {
            try {
                this.setEnforcedComponents((PipelineComponent[]) LightEnforceHandler.HANDLE.get(components));
            } catch (final IllegalAccessException e) {
                throw new RuntimeException(e);
            }
        }

        @Override
        public boolean canHandle(final char c) {
            for (int i = 0; i < this.getEnforcedComponents().length; i++) {
                if (this.getEnforcedComponents()[i].canHandle(c)) {
                    this.setTheHandlerComponent(this.getEnforcedComponents()[i]);
                    return true;
                }
            }
            this.getPipeline().removeFront();
            return false;
        }

        @Override
        public void setPipeline(final Pipeline pipeline) {
            for (int i = 0; i < this.getEnforcedComponents().length; i++) {
                this.getEnforcedComponents()[i].setPipeline(pipeline);
            }
            super.setPipeline(pipeline);
        }

        protected PipelineComponent[] getEnforcedComponents() {
            return this.enforcedComponents;
        }

        protected void setEnforcedComponents(final PipelineComponent[] enforcedComponents) {
            this.enforcedComponents = enforcedComponents;
        }

        PipelineComponent getTheHandlerComponent() {
            return this.theHandlerComponent;
        }

        void setTheHandlerComponent(final PipelineComponent theHandlerComponent) {
            this.theHandlerComponent = theHandlerComponent;
        }

        static private class ENFORCE extends ACCEPT {
            LightEnforceHandler handler;

            public ENFORCE(final LightEnforceHandler handler) {
                this.handler = handler;
            }

            @Override
            public void helpWith(final char c) {

                try {
                    this.handler.getTheHandlerComponent().handle(c);
                    this.handler.getPipeline().removeFront();
                } catch (final PipelineException e) {
                    throw new RuntimeException(e.getMessage());
                }
                // ignore the char
            }
        }
    }
}
