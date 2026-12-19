package yo.dbunitcli.application.option;

import yo.dbunitcli.application.Option;
import yo.dbunitcli.dataset.ComparableDataSetParam;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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

        /**
         * 同じキーを持つ部品が複数あるとき、パラメータは前の部品のものを使う（{@link ParametersBuilder#putAll}）のに合わせ、
         * 後ろの部品ではそのキーの値だけを見る検証を行わない
         */
        @Override
        public List<Violation> validate() {
            final List<Violation> result = new ArrayList<>();
            final Set<String> previousKeys = new HashSet<>();
            for (final ComparableDataSetParamOption delegate : this.leaf) {
                final Set<String> keys = delegate.toParameters().options().keySet();
                final Set<String> checked = keys.stream().filter(previousKeys::contains).collect(Collectors.toSet());
                result.addAll(ScopedValue.where(Option.CHECKED_KEYS, checked).call(delegate::validate));
                previousKeys.addAll(keys);
            }
            return result;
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
