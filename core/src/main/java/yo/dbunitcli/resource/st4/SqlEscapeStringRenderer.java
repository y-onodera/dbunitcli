package yo.dbunitcli.resource.st4;

import org.stringtemplate.v4.StringRenderer;
import yo.dbunitcli.Strings;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public class SqlEscapeStringRenderer extends StringRenderer {

    @Override
    public String toString(final Object o, final String formatString, final Locale locale) {
        if (formatString == null) {
            return o.toString();
        } else if (formatString.equals("camelToSnake")) {
            return Strings.camelToSnake(o.toString(), Character::toLowerCase);
        } else if (formatString.equals("camelToUpperSnake")) {
            return Strings.camelToSnake(o.toString(), Character::toUpperCase);
        } else if (formatString.equals("snakeToCamel")) {
            return Strings.snakeToCamel(o.toString(), Character::toLowerCase);
        } else if (formatString.equals("snakeToUpperCamel")) {
            return Strings.snakeToCamel(o.toString(), Character::toUpperCase);
        } else if (formatString.equals("camelToKebab")) {
            return Strings.camelToKebab(o.toString(), Character::toLowerCase);
        } else if (formatString.equals("camelToUpperKebab")) {
            return Strings.camelToKebab(o.toString(), Character::toUpperCase);
        } else if (formatString.equals("kebabToCamel")) {
            return Strings.kebabToCamel(o.toString(), Character::toLowerCase);
        } else if (formatString.equals("kebabToUpperCamel")) {
            return Strings.kebabToCamel(o.toString(), Character::toUpperCase);
        } else if (formatString.equals("escapeSql")) {
            return this.toClob(o.toString(), LITERAL_MAX_BYTES);
        } else if (formatString.equals("escapeSqlNoSplit")) {
            // 文字列リテラルに長さの上限がないDB向け
            return this.toClob(o.toString(), Integer.MAX_VALUE);
        } else if (formatString.equals("hex") && o instanceof final Byte b) {
            return String.format("%02X", b);
        } else if (formatString.equals("binaryOverLimit")) {
            // OracleのHEXTORAWは2000バイトまでで、超える値は1文のSQLで作れない
            throw new UnsupportedValueException("binary value over 2000 bytes is not supported in Oracle sql literal");
        } else if (formatString.equals("jexlExp")) {
            return "${" + o.toString() + "}";
        } else if (formatString.equals("ST4Exp")) {
            return "$" + o.toString() + "$";
        }
        return super.toString(o, formatString, locale);
    }

    private static final int LITERAL_MAX_BYTES = 4000;

    private String toClob(final String value, final int maxBytes) {
        final int length = SqlEscapeStringRenderer.escape(value).getBytes(StandardCharsets.UTF_8).length;
        if (value.contains("\r\n")) {
            return this.joinLines(value.split("\r\n"), " || CHR(13) || CHR(10) || ", length, maxBytes);
        } else if (value.contains("\n")) {
            return this.joinLines(value.split("\n"), " || CHR(10) || ", length, maxBytes);
        }
        return this.quoted(value, length, maxBytes);
    }

    private String joinLines(final String[] lines, final String separator, final int length, final int maxBytes) {
        return Arrays.stream(lines)
                .map(it -> this.quoted(it, length, maxBytes))
                .collect(Collectors.joining(separator));
    }

    /**
     * Oracleの文字列リテラルは4000バイトまでのため、超える場合はTO_CLOBで分割して連結する。
     * 分割はエスケープ前の文字列で行い、''の組やサロゲートペアを分けない
     */
    private String quoted(final String value, final int length, final int maxBytes) {
        if (length < maxBytes) {
            return "'" + SqlEscapeStringRenderer.escape(value) + "'";
        }
        final List<String> chunks = new ArrayList<>();
        final StringBuilder chunk = new StringBuilder();
        int chunkBytes = 0;
        for (int i = 0; i < value.length(); ) {
            final int codePoint = value.codePointAt(i);
            final String escaped = codePoint == '\'' ? "''" : new String(Character.toChars(codePoint));
            final int bytes = escaped.getBytes(StandardCharsets.UTF_8).length;
            if (chunkBytes + bytes > maxBytes) {
                chunks.add(chunk.toString());
                chunk.setLength(0);
                chunkBytes = 0;
            }
            chunk.append(escaped);
            chunkBytes += bytes;
            i += Character.charCount(codePoint);
        }
        if (!chunk.isEmpty() || chunks.isEmpty()) {
            chunks.add(chunk.toString());
        }
        return chunks.stream()
                .map(it -> "TO_CLOB('" + it + "')")
                .collect(Collectors.joining(" || "));
    }

    private static String escape(final String value) {
        return value.replace("'", "''");
    }

    /**
     * SQLのリテラルにできない値
     */
    public static final class UnsupportedValueException extends IllegalArgumentException {
        public UnsupportedValueException(final String message) {
            super(message);
        }
    }
}
