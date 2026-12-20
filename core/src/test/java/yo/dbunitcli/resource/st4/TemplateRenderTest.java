package yo.dbunitcli.resource.st4;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import yo.dbunitcli.common.Parameter;

import java.io.File;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;

public class TemplateRenderTest {

    @Test
    public void replaceParameter_replaces_attribute_with_value() {
        final Parameter parameter = Parameter.none().add("tableName", "T1");
        Assertions.assertEquals("out/T1.txt", TemplateRender.builder().setTemplateParameterAttribute("").build().replaceParameter("out/$tableName$.txt", parameter));
    }

    @Test
    public void replaceParameter_does_not_stringify_unused_value() {
        // 行の一覧など大きな値は、変数がtargetに無ければ文字列化しない
        final Object unused = new Object() {
            @Override
            public String toString() {
                throw new AssertionError("toString called");
            }
        };
        final Parameter parameter = Parameter.none().add("tableName", "T1").add("rows", unused);
        Assertions.assertEquals("out/T1.txt", TemplateRender.builder().setTemplateParameterAttribute("").build().replaceParameter("out/$tableName$.txt", parameter));
    }

    @ParameterizedTest
    @ValueSource(strings = {"UTF-8", "MS932"})
    public void createSTGroup_reads_templateGroup_with_encoding(final String encoding, @TempDir final Path tempDir) throws Exception {
        final File stg = tempDir.resolve("group.stg").toFile();
        Files.writeString(stg.toPath(), "greet() ::= <<こんにちは>>\n", Charset.forName(encoding));
        final TemplateRender render = TemplateRender.builder().setEncoding(encoding).build();
        Assertions.assertEquals("こんにちは", render.createSTGroup(stg).getInstanceOf("greet").render());
    }

    @Test
    public void render_escapeSql_quotes_timestamp() {
        final Parameter parameter = Parameter.none().add("created", java.sql.Timestamp.valueOf("2022-01-01 12:24:00"));
        Assertions.assertEquals("'2022-01-01 12:24:00.0'", TemplateRender.builder().setTemplateParameterAttribute("").build()
                                                                      .render("$created; format=\"escapeSql\"$", parameter));
    }

    @Test
    public void render_hex_bytes() {
        final Parameter parameter = Parameter.none().add("bl", new byte[]{0x00, (byte) 0xFF, 0x10});
        Assertions.assertEquals("X'00FF10'", TemplateRender.builder().setTemplateParameterAttribute("").build()
                                                           .render("X'$bl; format=\"hex\", separator=\"\"$'", parameter));
    }

    @Test
    public void render_escapeSqlNoSplit_keeps_long_literal() {
        final String value = "あ".repeat(1500);
        final Parameter parameter = Parameter.none().add("c", value);
        final TemplateRender render = TemplateRender.builder().setTemplateParameterAttribute("").build();
        Assertions.assertEquals("'" + value + "'", render.render("$c; format=\"escapeSqlNoSplit\"$", parameter));
        Assertions.assertTrue(render.render("$c; format=\"escapeSql\"$", parameter).startsWith("TO_CLOB('"));
    }

    @Test
    public void sqlTemplate_oracle_binary_up_to_2000_bytes_is_hextoraw() {
        final byte[] value = new byte[2000];
        value[0] = (byte) 0xFF;
        final String result = this.renderOracleBinary(value);
        Assertions.assertTrue(result.startsWith("HEXTORAW('FF00"), result);
        Assertions.assertEquals("HEXTORAW('')".length() + 4000, result.length());
    }

    @Test
    public void sqlTemplate_oracle_binary_over_2000_bytes_is_error() {
        final IllegalArgumentException ex = Assertions.assertThrows(SqlEscapeStringRenderer.UnsupportedValueException.class
                , () -> this.renderOracleBinary(new byte[2001]));
        Assertions.assertTrue(ex.getMessage().contains("2000"), ex.getMessage());
    }

    private String renderOracleBinary(final byte[] value) {
        final TemplateRender render = TemplateRender.builder().setTemplateParameterAttribute("").build();
        final org.stringtemplate.v4.ST st = render.compile(render.createSTGroup("sql/sqlTemplate.stg"), "$binaryValue(bl)$");
        st.add("bl", value);
        st.add("inputParam", java.util.Map.of("dbType", "oracle"));
        return st.render();
    }
}
