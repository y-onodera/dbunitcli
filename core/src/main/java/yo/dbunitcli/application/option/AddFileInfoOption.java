package yo.dbunitcli.application.option;

import yo.dbunitcli.Strings;
import yo.dbunitcli.application.dto.DataSetLoadDto;
import yo.dbunitcli.dataset.ComparableDataSetParam;

import java.util.List;

public record AddFileInfoOption(
        String prefix
        , String addFileInfo
) implements ComparableDataSetParamOption {

    public AddFileInfoOption(final String prefix, final DataSetLoadDto dto) {
        this(prefix, Strings.isNotEmpty(dto.getAddFileInfo()) ? dto.getAddFileInfo() : "false");
    }

    @Override
    public String getPrefix() {
        return this.prefix;
    }

    @Override
    public ParametersBuilder toParametersBuilder() {
        return new ParametersBuilder(this.getPrefix())
                .putFlag("-addFileInfo", this.addFileInfo);
    }

    @Override
    public ComparableDataSetParam.Builder populate(final ComparableDataSetParam.Builder builder) {
        return builder.setAddFileInfo(Boolean.parseBoolean(this.addFileInfo));
    }

    @Override
    public List<Violation> validate() {
        return this.validateBoolean("-addFileInfo", this.addFileInfo);
    }

}