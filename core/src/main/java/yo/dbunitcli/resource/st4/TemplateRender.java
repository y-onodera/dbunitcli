package yo.dbunitcli.resource.st4;

import org.stringtemplate.v4.ST;
import org.stringtemplate.v4.STGroup;
import org.stringtemplate.v4.STErrorListener;
import org.stringtemplate.v4.STGroupFile;
import org.stringtemplate.v4.misc.ErrorManager;
import org.stringtemplate.v4.misc.ErrorType;
import org.stringtemplate.v4.misc.STMessage;
import yo.dbunitcli.common.Parameter;
import yo.dbunitcli.resource.FileResources;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.Date;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

public record TemplateRender(File templateGroup, String templateParameterAttribute, char templateVarStart,
                             char templateVarStop, String encoding) {

    /**
     * ST4は描画中の例外をエラー出力に書いて描画を続けるため、出力できない値の例外は呼び出し元へ投げ直す。
     * 構文エラーはエラー出力に原因を書いたあとメッセージなしのSTExceptionになるため、原因をメッセージにして投げる
     */
    private static final STErrorListener ERROR_LISTENER = new STErrorListener() {
        @Override
        public void compileTimeError(final STMessage msg) {
            throw new TemplateSyntaxException(msg.toString());
        }

        @Override
        public void runTimeError(final STMessage msg) {
            // 例外そのものは渡されず、例外を文字列にしたものがargに入る
            final String detail = String.valueOf(msg.arg);
            if (msg.error == ErrorType.INTERNAL_ERROR && detail.contains(SqlEscapeStringRenderer.UnsupportedValueException.class.getName())) {
                throw new SqlEscapeStringRenderer.UnsupportedValueException(msg.toString().lines().findFirst().orElse(detail));
            }
            ErrorManager.DEFAULT_ERROR_LISTENER.runTimeError(msg);
        }

        @Override
        public void IOError(final STMessage msg) {
            ErrorManager.DEFAULT_ERROR_LISTENER.IOError(msg);
        }

        @Override
        public void internalError(final STMessage msg) {
            ErrorManager.DEFAULT_ERROR_LISTENER.internalError(msg);
        }
    };


    private static final Pattern TEMPLATE_VAR_DELIMITER_PATTERN = Pattern.compile(
            "(-(?:[\\w.]*\\.)?(?:templateVarStart|templateVarStop)=)(.)");

    public TemplateRender() {
        this(new Builder());
    }

    public TemplateRender(final Builder builder) {
        this(builder.getTemplateGroup(), builder.getTemplateParameterAttribute(), builder.getTemplateVarStart(),
             builder.getTemplateVarStop(), builder.getEncoding());
    }

    public static Builder builder() {
        return new Builder();
    }

    private static String escapeTemplateVarDelimiterValues(final String template) {
        if (!template.contains("templateVarStart") && !template.contains("templateVarStop")) {
            return template;
        }
        return TEMPLATE_VAR_DELIMITER_PATTERN.matcher(template).replaceAll("$1\\\\$2");
    }

    public String render(final File aFile, final Parameter parameter) {
        try {
            return this.render(FileResources.read(aFile, this.encoding()), parameter);
        } catch (final TemplateSyntaxException ex) {
            throw ex.in(aFile);
        }
    }

    public String render(final String target, final Parameter parameter) {
        if (!parameter.isEmpty()) {
            return this.createST(target, parameter).render();
        }
        return target;
    }

    /**
     * target中の各パラメータの変数（getAttributeName）を値の文字列に置き換える。
     * 値の文字列化はtargetに変数が含まれる場合だけ行う（行の一覧など大きな値を毎回文字列化しない）
     */
    public String replaceParameter(final String target, final Parameter parameter) {
        String result = target;
        for (final Map.Entry<String, Object> entry : parameter.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            final String attributeName = this.getAttributeName(entry.getKey());
            if (result.contains(attributeName)) {
                result = result.replace(attributeName, entry.getValue().toString());
            }
        }
        return result;
    }

    public ST createST(final String result) {
        return new ST(this.createSTGroup(), result);
    }

    public ST createST(final String target, final Parameter parameter) {
        final String template = escapeTemplateVarDelimiterValues(this.replaceParameter(target, parameter));
        final ST st = this.createST(template);
        if (Optional.ofNullable(this.templateParameterAttribute()).orElse("").isEmpty()) {
            parameter.forEach(st::add);
        } else {
            st.add(this.templateParameterAttribute(), parameter.toMap());
        }
        return st;
    }

    public STGroup createSTGroup() {
        return this.createSTGroup(this.templateGroup());
    }

    public STGroup createSTGroup(final File groupFile) {
        if (groupFile == null) {
            return this.createSTGroup("");
        }
        return this.createSTGroup(groupFile.getAbsolutePath());
    }

    public STGroup createSTGroup(final String fileName) {
        final STGroup stGroup;
        if (Optional.ofNullable(fileName).orElse("").isEmpty()) {
            stGroup = new STGroup(this.templateVarStart(), this.templateVarStop());
        } else {
            stGroup = new STGroupFile(fileName, this.encoding(), this.templateVarStart(), this.templateVarStop());
        }
        final SqlEscapeStringRenderer renderer = new SqlEscapeStringRenderer();
        stGroup.registerRenderer(String.class, renderer);
        // 日時もescapeSqlで引用符付きのリテラルにする
        stGroup.registerRenderer(Date.class, renderer);
        // バイナリ（byte[]）は1バイトずつ描画されるため、16進のリテラルにできるよう登録する
        stGroup.registerRenderer(Byte.class, renderer);
        stGroup.setListener(ERROR_LISTENER);
        return stGroup;
    }

    /**
     * テンプレートをコンパイルする（stgは先に読み込む）。戻り値はwrite(ST, ...)で複数スレッドから使い回せる
     */
    public ST compile(final STGroup stGroup, final String templateString) {
        final STGroup group = stGroup == null ? this.createSTGroup() : stGroup;
        group.load();
        return new ST(group, templateString);
    }

    /**
     * compileしたテンプレートを複製して出力する。ST(ST)はCompiledSTも複製するため、
     * addで引数が定義されるのは複製側だけで、templateは変更しない（複数スレッドから同時に使える）
     */
    public void write(final ST template, final Parameter param, final File resultFile, final String outputEncoding)
            throws IOException {
        final ST result = new ST(template);
        param.forEach(result::add);
        result.write(resultFile, ERROR_LISTENER, outputEncoding);
    }

    public String getAttributeName(final String name) {
        String token = name;
        if (!Optional.ofNullable(this.templateParameterAttribute()).orElse("").isEmpty()) {
            token = this.templateParameterAttribute() + name;
        }
        token = this.templateVarStart() + token + this.templateVarStop();
        return token;
    }

    /**
     * テンプレート式としての参照（既定では"$param.name$"）。getAttributeName(name)はreplaceParameter()の置換トークン
     * （"$paramname$"）で、テンプレートとして評価される場所（.paramの-resultPath等）では使えない
     */
    public String getAttributeExpression(final String name) {
        String token = name;
        if (!Optional.ofNullable(this.templateParameterAttribute()).orElse("").isEmpty()) {
            token = this.templateParameterAttribute() + "." + name;
        }
        return this.templateVarStart() + token + this.templateVarStop();
    }

    public String getAttributeName(final String name, final String format) {
        String token = name;
        if (!Optional.ofNullable(this.templateParameterAttribute()).orElse("").isEmpty()) {
            token = this.templateParameterAttribute() + "." + name;
        }
        return this.templateVarStart() + token + "; format=\"" + format + "\"" + this.templateVarStop();
    }

    /**
     * テンプレートの構文エラー。文字列から作ったテンプレートの位置（行:列）にはファイル名が付かないため、in()で補う
     */
    public static class TemplateSyntaxException extends RuntimeException {

        public TemplateSyntaxException(final String message) {
            super(message);
        }

        public TemplateSyntaxException in(final File templateFile) {
            return new TemplateSyntaxException("template syntax error in " + templateFile.getPath() + ": " + this.getMessage());
        }
    }

    public static class Builder {

        private File templateGroup;

        private String templateParameterAttribute = "param";

        private char templateVarStart = '$';

        private char templateVarStop = '$';

        private String encoding = Charset.defaultCharset().displayName();

        public File getTemplateGroup() {
            return this.templateGroup;
        }

        public Builder setTemplateGroup(final File templateGroup) {
            this.templateGroup = templateGroup;
            return this;
        }

        public String getTemplateParameterAttribute() {
            return this.templateParameterAttribute;
        }

        public Builder setTemplateParameterAttribute(final String templateParameterAttribute) {
            this.templateParameterAttribute = templateParameterAttribute;
            return this;
        }

        public char getTemplateVarStart() {
            return this.templateVarStart;
        }

        public Builder setTemplateVarStart(final char templateVarStart) {
            this.templateVarStart = templateVarStart;
            return this;
        }

        public char getTemplateVarStop() {
            return this.templateVarStop;
        }

        public Builder setTemplateVarStop(final char templateVarStop) {
            this.templateVarStop = templateVarStop;
            return this;
        }

        public String getEncoding() {
            return this.encoding;
        }

        public Builder setEncoding(final String encoding) {
            this.encoding = encoding;
            return this;
        }

        public TemplateRender build() {
            return new TemplateRender(this);
        }

    }
}
