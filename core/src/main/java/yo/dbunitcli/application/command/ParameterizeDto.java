package yo.dbunitcli.application.command;

import picocli.CommandLine;
import yo.dbunitcli.application.CommandDto;
import yo.dbunitcli.application.ParameterUnit;
import yo.dbunitcli.application.dto.DataSetLoadDto;
import yo.dbunitcli.application.dto.TemplateRenderDto;

import java.util.HashMap;
import java.util.Map;

public class ParameterizeDto extends CommandDto {
    @CommandLine.Option(names = "-ignoreFail", description = "when cmd fails (unexpected diff, invalid option or error), then continue other cmd")
    private String ignoreFail;
    @CommandLine.Option(names = "-parallel", description = "number of cmd to run in parallel. execution order is not guaranteed when 2 or more (default: 1 = sequential)")
    private String parallel;
    @CommandLine.Option(names = "-cmd", description = "data driven target cmd")
    private String cmd;
    @CommandLine.Option(names = "-cmdParam", description = "columnName parameterFile for cmd. dynamically set fileName from param dataset")
    private String cmdParam;
    @CommandLine.Option(names = {"-arg", "-A"})
    private Map<String, String> arg = new HashMap<>();
    @CommandLine.Option(names = "-parameterize", defaultValue = "true", description = "whether cmdParam is template or not. if true, then cmdParam populate by param")
    private String parameterize;
    @CommandLine.Option(names = "-unit", description = "pass parameter to template. row or table or dataset")
    private ParameterUnit unit;
    @CommandLine.Option(names = "-template", description = "default template file. case when cmdParam exists,this option is ignore.")
    private String template;

    private DataSetLoadDto paramData = new DataSetLoadDto();

    private TemplateRenderDto templateOption = new TemplateRenderDto();

    public String getIgnoreFail() {
        return this.ignoreFail;
    }

    public void setIgnoreFail(final String ignoreFail) {
        this.ignoreFail = ignoreFail;
    }

    public String getParallel() {
        return this.parallel;
    }

    public void setParallel(final String parallel) {
        this.parallel = parallel;
    }

    public String getCmd() {
        return this.cmd;
    }

    public void setCmd(final String cmd) {
        this.cmd = cmd;
    }

    public String getCmdParam() {
        return this.cmdParam;
    }

    public void setCmdParam(final String cmdParam) {
        this.cmdParam = cmdParam;
    }

    public String getParameterize() {
        return this.parameterize;
    }

    public void setParameterize(final String parameterize) {
        this.parameterize = parameterize;
    }

    public String getTemplate() {
        return this.template;
    }

    public void setTemplate(final String template) {
        this.template = template;
    }

    public Map<String, String> getArg() {
        return this.arg;
    }

    public void setArg(final Map<String, String> arg) {
        this.arg = arg;
    }

    public TemplateRenderDto getTemplateOption() {
        return this.templateOption;
    }

    public void setTemplateOption(final TemplateRenderDto templateOption) {
        this.templateOption = templateOption;
    }

    public DataSetLoadDto getParamData() {
        return this.paramData;
    }

    public void setParamData(final DataSetLoadDto paramData) {
        this.paramData = paramData;
    }

    public ParameterUnit getUnit() {
        return this.unit;
    }

    public void setUnit(final ParameterUnit unit) {
        this.unit = unit;
    }
}
