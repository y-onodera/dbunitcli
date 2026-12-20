package yo.dbunitcli.application.option;

import yo.dbunitcli.application.Option;
import yo.dbunitcli.dataset.ComparableDataSetParam;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

public interface ComparableDataSetParamOption extends Option {

    static ComparableDataSetParamOption join(final ComparableDataSetParamOption... leaf) {
        return new CompositeOption(leaf);
    }

    ComparableDataSetParam.Builder populate(ComparableDataSetParam.Builder builder);

    record CompositeOption(ComparableDataSetParamOption[] leaf) implements ComparableDataSetParamOption {

        @Override
        public ComparableDataSetParamOption[] leaf() {
            return Arrays.copyOf(this.leaf, this.leaf.length);
        }

        @Override
        public ComparableDataSetParam.Builder populate(ComparableDataSetParam.Builder builder) {
            for (final ComparableDataSetParamOption delegate : this.leaf) {
                builder = delegate.populate(builder);
            }
            return builder;
        }

        @Override
        public List<Violation> validate() {
            return ScopedValue.where(Option.CHECKED, new HashSet<>()).call(
                    () -> Arrays.stream(this.leaf).flatMap(it -> it.validate().stream()).toList());
        }

        @Override
        public ParametersBuilder toParametersBuilder() {
            ParametersBuilder result = null;
            for (final ComparableDataSetParamOption delegate : this.leaf) {
                if (result == null) {
                    result = delegate.toParametersBuilder();
                } else {
                    result.putAll(delegate.toParameters());
                }
            }
            return result;
        }

    }
}
